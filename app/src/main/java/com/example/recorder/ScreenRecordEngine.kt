package com.example.recorder

import android.Manifest
import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.media.MediaRecorder
import android.media.projection.MediaProjection
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import android.util.DisplayMetrics
import android.util.Log
import android.view.Surface
import android.view.WindowManager
import androidx.core.content.ContextCompat
import com.example.data.ClipsRepository
import com.example.model.AudioSourceOption
import com.example.model.RecorderSettings
import com.example.model.ResolutionOption
import java.io.File
import java.nio.ByteBuffer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Hardware-accelerated H.264 + AAC Game Screen Recorder Engine.
 * Supports 60/120 FPS capture, Internal Game Audio (API 29+ AudioPlaybackCapture),
 * Game + Mic real-time PCM mixing, Mic-only, Muted, seamless Pause/Resume with
 * monotonic timestamp adjustment, and clean abort/delete for Start Over.
 */
class ScreenRecordEngine(
    private val context: Context,
    private val mediaProjection: MediaProjection,
    private val settings: RecorderSettings,
    private val onActualFpsResolved: (Int) -> Unit = {}
) {
    companion object {
        private const val TAG = "ScreenRecordEngine"
        private const val VIDEO_MIME = MediaFormat.MIMETYPE_VIDEO_AVC
        private const val AUDIO_MIME = MediaFormat.MIMETYPE_AUDIO_AAC
        private const val AUDIO_SAMPLE_RATE = 44100
        private const val AUDIO_CHANNEL_COUNT = 2
        private const val TIMEOUT_US = 10_000L
    }

    private data class OutputTarget(
        val displayName: String,
        val mediaStoreUri: Uri?,
        val fileDescriptor: ParcelFileDescriptor?,
        val legacyFile: File?
    )

    private var outputTarget: OutputTarget? = null
    private var videoEncoder: MediaCodec? = null
    private var audioEncoder: MediaCodec? = null
    private var inputSurface: Surface? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var muxer: MediaMuxer? = null

    private var internalAudioRecord: AudioRecord? = null
    private var micAudioRecord: AudioRecord? = null

    private val isRunning = AtomicBoolean(false)
    private val isPaused = AtomicBoolean(false)
    private val muxerLock = Any()

    @Volatile private var pauseStartedNs: Long = 0L
    @Volatile private var totalPausedUs: Long = 0L
    @Volatile private var videoTrackIndex = -1
    @Volatile private var audioTrackIndex = -1
    @Volatile private var muxerStarted = false
    @Volatile private var audioEnabled = false
    @Volatile private var isThermalBitrateReduced = false

    private var videoThread: Thread? = null
    private var audioThread: Thread? = null

    fun start(): String {
        val target = createOutputTarget()
        outputTarget = target

        val (width, height, dpi) = computeCaptureDimensions(settings.resolution)
        val configuredFps = setupVideoEncoderWithFallback(
            width = width,
            height = height,
            requestedFps = settings.frameRate.fps,
            bitrate = settings.videoBitrate.bitsPerSecond
        )
        onActualFpsResolved(configuredFps)

        muxer = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && target.fileDescriptor != null) {
            MediaMuxer(target.fileDescriptor.fileDescriptor, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        } else {
            MediaMuxer(requireNotNull(target.legacyFile).absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        }

        audioEnabled = setupAudioPipelineIfPermitted()

        virtualDisplay = mediaProjection.createVirtualDisplay(
            "No1RecorderDisplay",
            width,
            height,
            dpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            inputSurface,
            null,
            null
        )

        isRunning.set(true)
        isPaused.set(false)
        totalPausedUs = 0L
        isThermalBitrateReduced = false

        videoThread = Thread({ drainVideoLoop() }, "No1Rec-Video").apply { start() }
        if (audioEnabled) {
            audioThread = Thread({ pumpAndDrainAudioLoop() }, "No1Rec-Audio").apply { start() }
        }

        return target.displayName
    }

    /**
     * Real No-Heat Thermal Guard: dynamically adjusts the live H.264 encoder bitrate
     * via MediaCodec.setParameters() when battery temperature >= 40°C or system reports
     * MODERATE/SEVERE thermal status, reducing SoC/encoder heat without stopping capture.
     */
    fun applyDynamicThermalBitrate(tempCelsius: Float, systemThermalStatus: Int): Boolean {
        if (!settings.noHeatGuardEnabled || !isRunning.get()) return false
        val encoder = videoEncoder ?: return false

        val isWarmOrHot = tempCelsius >= 40.0f ||
            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                systemThermalStatus >= android.os.PowerManager.THERMAL_STATUS_MODERATE)

        val isCooledDown = tempCelsius <= 37.8f &&
            (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
                systemThermalStatus <= android.os.PowerManager.THERMAL_STATUS_LIGHT)

        if (isWarmOrHot && !isThermalBitrateReduced) {
            val cooledBitrate = (settings.videoBitrate.bitsPerSecond * 0.58f)
                .toInt()
                .coerceAtLeast(8_000_000)
            runCatching {
                val params = android.os.Bundle().apply {
                    putInt(MediaCodec.PARAMETER_KEY_VIDEO_BITRATE, cooledBitrate)
                }
                encoder.setParameters(params)
                isThermalBitrateReduced = true
            }
        } else if (isCooledDown && isThermalBitrateReduced) {
            runCatching {
                val params = android.os.Bundle().apply {
                    putInt(MediaCodec.PARAMETER_KEY_VIDEO_BITRATE, settings.videoBitrate.bitsPerSecond)
                }
                encoder.setParameters(params)
                isThermalBitrateReduced = false
            }
        }
        return isThermalBitrateReduced
    }

    fun pause() {
        if (isRunning.get() && isPaused.compareAndSet(false, true)) {
            pauseStartedNs = System.nanoTime()
        }
    }

    fun resume() {
        if (isRunning.get() && isPaused.compareAndSet(true, false)) {
            if (pauseStartedNs > 0L) {
                val deltaUs = (System.nanoTime() - pauseStartedNs) / 1_000L
                totalPausedUs += deltaUs.coerceAtLeast(0L)
                pauseStartedNs = 0L
            }
        }
    }

    /**
     * Finalizes the MP4 file cleanly and publishes it to MediaStore.
     */
    fun stopAndSave(): String? {
        val savedName = outputTarget?.displayName
        shutdownPipeline(discardOutput = false)
        return savedName
    }

    /**
     * Aborts recording and deletes the partial file/MediaStore entry (used by Start Over).
     */
    fun abortAndDiscard() {
        shutdownPipeline(discardOutput = true)
    }

    private fun shutdownPipeline(discardOutput: Boolean) {
        if (!isRunning.compareAndSet(true, false)) {
            if (discardOutput) deleteOutputTarget()
            return
        }
        isPaused.set(false)

        runCatching { videoEncoder?.signalEndOfInputStream() }
        runCatching { videoThread?.join(2500) }
        runCatching { audioThread?.join(2500) }

        runCatching { virtualDisplay?.release() }
        virtualDisplay = null

        runCatching { internalAudioRecord?.stop() }
        runCatching { internalAudioRecord?.release() }
        internalAudioRecord = null

        runCatching { micAudioRecord?.stop() }
        runCatching { micAudioRecord?.release() }
        micAudioRecord = null

        runCatching { videoEncoder?.stop() }
        runCatching { videoEncoder?.release() }
        videoEncoder = null

        runCatching { inputSurface?.release() }
        inputSurface = null

        runCatching { audioEncoder?.stop() }
        runCatching { audioEncoder?.release() }
        audioEncoder = null

        synchronized(muxerLock) {
            if (muxerStarted) {
                runCatching { muxer?.stop() }
            }
            runCatching { muxer?.release() }
            muxer = null
            muxerStarted = false
        }

        if (discardOutput) {
            deleteOutputTarget()
        } else {
            finalizeOutputTarget()
        }
    }

    private fun setupVideoEncoderWithFallback(
        width: Int,
        height: Int,
        requestedFps: Int,
        bitrate: Int
    ): Int {
        val fpsCandidates = if (requestedFps >= 120) listOf(120, 60, 30) else listOf(60, 30)
        var lastError: Throwable? = null

        for (fpsCandidate in fpsCandidates) {
            var codec: MediaCodec? = null
            try {
                codec = MediaCodec.createEncoderByType(VIDEO_MIME)
                val format = MediaFormat.createVideoFormat(VIDEO_MIME, width, height).apply {
                    setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                    setInteger(MediaFormat.KEY_BIT_RATE, bitrate)
                    setInteger(MediaFormat.KEY_FRAME_RATE, fpsCandidate)
                    setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                        setInteger(MediaFormat.KEY_OPERATING_RATE, fpsCandidate)
                    }
                    setInteger(MediaFormat.KEY_PRIORITY, 0) // Real-time gaming priority
                }
                codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                inputSurface = codec.createInputSurface()
                codec.start()
                videoEncoder = codec
                return fpsCandidate
            } catch (t: Throwable) {
                lastError = t
                Log.w(TAG, "Video encoder config failed at ${width}x$height @ ${fpsCandidate}fps, trying fallback", t)
                runCatching { codec?.release() }
                runCatching { inputSurface?.release() }
                inputSurface = null
            }
        }
        throw IllegalStateException("Unable to configure H.264 video encoder: ${lastError?.message}", lastError)
    }

    @SuppressLint("MissingPermission")
    private fun setupAudioPipelineIfPermitted(): Boolean {
        val source = settings.audioSource
        if (source == AudioSourceOption.MUTE) return false

        val hasAudioPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasAudioPerm) return false

        return try {
            val channelConfig = AudioFormat.CHANNEL_IN_STEREO
            val encoding = AudioFormat.ENCODING_PCM_16BIT
            val minBufSize = AudioRecord.getMinBufferSize(AUDIO_SAMPLE_RATE, channelConfig, encoding)
            if (minBufSize <= 0) return false
            val bufferSize = (minBufSize * 2).coerceAtLeast(8192)

            val audioFormat = AudioFormat.Builder()
                .setEncoding(encoding)
                .setSampleRate(AUDIO_SAMPLE_RATE)
                .setChannelMask(channelConfig)
                .build()

            var hasAnySource = false

            if (source.capturesInternalAudio && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val captureConfig = AudioPlaybackCaptureConfiguration.Builder(mediaProjection)
                    .addMatchingUsage(AudioAttributes.USAGE_GAME)
                    .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
                    .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
                    .build()

                val playbackRecord = AudioRecord.Builder()
                    .setAudioFormat(audioFormat)
                    .setBufferSizeInBytes(bufferSize)
                    .setAudioPlaybackCaptureConfig(captureConfig)
                    .build()

                if (playbackRecord.state == AudioRecord.STATE_INITIALIZED) {
                    internalAudioRecord = playbackRecord
                    hasAnySource = true
                } else {
                    playbackRecord.release()
                }
            }

            val needMic = source.capturesMicrophone ||
                (source.capturesInternalAudio && Build.VERSION.SDK_INT < Build.VERSION_CODES.Q)

            if (needMic) {
                val micRecord = AudioRecord.Builder()
                    .setAudioSource(MediaRecorder.AudioSource.MIC)
                    .setAudioFormat(audioFormat)
                    .setBufferSizeInBytes(bufferSize)
                    .build()
                if (micRecord.state == AudioRecord.STATE_INITIALIZED) {
                    micAudioRecord = micRecord
                    hasAnySource = true
                } else {
                    micRecord.release()
                }
            }

            if (!hasAnySource) return false

            val encoder = MediaCodec.createEncoderByType(AUDIO_MIME)
            val aacFormat = MediaFormat.createAudioFormat(AUDIO_MIME, AUDIO_SAMPLE_RATE, AUDIO_CHANNEL_COUNT).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, settings.audioBitrate.bitsPerSecond)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, bufferSize * 2)
            }
            encoder.configure(aacFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            encoder.start()
            audioEncoder = encoder

            internalAudioRecord?.startRecording()
            micAudioRecord?.startRecording()
            true
        } catch (t: Throwable) {
            Log.w(TAG, "Audio pipeline initialization failed; continuing with video-only capture", t)
            runCatching { internalAudioRecord?.release() }
            runCatching { micAudioRecord?.release() }
            runCatching { audioEncoder?.release() }
            internalAudioRecord = null
            micAudioRecord = null
            audioEncoder = null
            false
        }
    }

    private fun drainVideoLoop() {
        val encoder = videoEncoder ?: return
        val bufferInfo = MediaCodec.BufferInfo()
        var firstRawPtsUs = -1L
        var lastWrittenPtsUs = -1L

        while (true) {
            val outputIndex = try {
                encoder.dequeueOutputBuffer(bufferInfo, TIMEOUT_US)
            } catch (_: Throwable) {
                break
            }

            when {
                outputIndex == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                    if (!isRunning.get()) {
                        // Continue draining until EOS arrives
                        continue
                    }
                }
                outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    synchronized(muxerLock) {
                        if (videoTrackIndex == -1) {
                            videoTrackIndex = muxer?.addTrack(encoder.outputFormat) ?: -1
                            tryStartMuxerLocked()
                        }
                    }
                }
                outputIndex >= 0 -> {
                    val encodedData = encoder.getOutputBuffer(outputIndex)
                    val isConfig = (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0
                    val isEos = (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0

                    if (!isConfig && encodedData != null && bufferInfo.size > 0 && !isPaused.get()) {
                        if (firstRawPtsUs < 0L) {
                            firstRawPtsUs = bufferInfo.presentationTimeUs
                        }
                        var adjustedPtsUs = (bufferInfo.presentationTimeUs - firstRawPtsUs - totalPausedUs)
                            .coerceAtLeast(0L)
                        if (lastWrittenPtsUs >= 0L && adjustedPtsUs <= lastWrittenPtsUs) {
                            adjustedPtsUs = lastWrittenPtsUs + 1_000L
                        }
                        bufferInfo.presentationTimeUs = adjustedPtsUs

                        synchronized(muxerLock) {
                            if (muxerStarted && videoTrackIndex >= 0) {
                                encodedData.position(bufferInfo.offset)
                                encodedData.limit(bufferInfo.offset + bufferInfo.size)
                                runCatching {
                                    muxer?.writeSampleData(videoTrackIndex, encodedData, bufferInfo)
                                    lastWrittenPtsUs = adjustedPtsUs
                                }
                            }
                        }
                    }

                    encoder.releaseOutputBuffer(outputIndex, false)
                    if (isEos) break
                }
            }
        }
    }

    private fun pumpAndDrainAudioLoop() {
        val encoder = audioEncoder ?: return
        val internal = internalAudioRecord
        val mic = micAudioRecord
        val bufferInfo = MediaCodec.BufferInfo()

        val chunkShorts = 2048
        val internalBuf = ShortArray(chunkShorts)
        val micBuf = ShortArray(chunkShorts)
        val mixedBytes = ByteArray(chunkShorts * 2)

        var totalFramesEncoded = 0L
        var lastAudioPtsUs = -1L

        while (isRunning.get()) {
            var samplesRead = 0

            if (internal != null && mic != null) {
                val r1 = internal.read(internalBuf, 0, chunkShorts)
                val r2 = mic.read(micBuf, 0, chunkShorts)
                samplesRead = min(r1.coerceAtLeast(0), r2.coerceAtLeast(0))
                if (samplesRead > 0 && !isPaused.get()) {
                    for (i in 0 until samplesRead) {
                        val mixed = (internalBuf[i].toInt() + micBuf[i].toInt())
                            .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                        mixedBytes[i * 2] = (mixed and 0xFF).toByte()
                        mixedBytes[i * 2 + 1] = ((mixed shr 8) and 0xFF).toByte()
                    }
                }
            } else if (internal != null) {
                samplesRead = internal.read(internalBuf, 0, chunkShorts).coerceAtLeast(0)
                if (samplesRead > 0 && !isPaused.get()) {
                    shortsToLittleEndianBytes(internalBuf, samplesRead, mixedBytes)
                }
            } else if (mic != null) {
                samplesRead = mic.read(micBuf, 0, chunkShorts).coerceAtLeast(0)
                if (samplesRead > 0 && !isPaused.get()) {
                    shortsToLittleEndianBytes(micBuf, samplesRead, mixedBytes)
                }
            }

            if (samplesRead > 0 && !isPaused.get()) {
                val inputIndex = runCatching { encoder.dequeueInputBuffer(TIMEOUT_US) }.getOrDefault(-1)
                if (inputIndex >= 0) {
                    val inputBuffer: ByteBuffer? = encoder.getInputBuffer(inputIndex)
                    val byteCount = samplesRead * 2
                    if (inputBuffer != null) {
                        inputBuffer.clear()
                        val copyLen = min(byteCount, inputBuffer.remaining())
                        inputBuffer.put(mixedBytes, 0, copyLen)
                        val ptsUs = (totalFramesEncoded * 1_000_000L) / AUDIO_SAMPLE_RATE
                        totalFramesEncoded += (copyLen / (2 * AUDIO_CHANNEL_COUNT))
                        encoder.queueInputBuffer(inputIndex, 0, copyLen, ptsUs, 0)
                    }
                }
            }

            lastAudioPtsUs = drainAudioOutput(encoder, bufferInfo, lastAudioPtsUs)
        }

        // Send EOS to audio encoder and drain remaining packets
        val eosIdx = runCatching { encoder.dequeueInputBuffer(TIMEOUT_US) }.getOrDefault(-1)
        if (eosIdx >= 0) {
            val ptsUs = (totalFramesEncoded * 1_000_000L) / AUDIO_SAMPLE_RATE
            runCatching {
                encoder.queueInputBuffer(eosIdx, 0, 0, ptsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
            }
        }
        drainAudioOutput(encoder, bufferInfo, lastAudioPtsUs, drainUntilEos = true)
    }

    private fun drainAudioOutput(
        encoder: MediaCodec,
        bufferInfo: MediaCodec.BufferInfo,
        previousPtsUs: Long,
        drainUntilEos: Boolean = false
    ): Long {
        var lastPts = previousPtsUs
        var loops = 0
        while (loops < 32) {
            loops++
            val outputIndex = runCatching { encoder.dequeueOutputBuffer(bufferInfo, 0) }.getOrDefault(-1)
            when {
                outputIndex == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                    if (!drainUntilEos) break
                }
                outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    synchronized(muxerLock) {
                        if (audioTrackIndex == -1) {
                            audioTrackIndex = muxer?.addTrack(encoder.outputFormat) ?: -1
                            tryStartMuxerLocked()
                        }
                    }
                }
                outputIndex >= 0 -> {
                    val encodedData = encoder.getOutputBuffer(outputIndex)
                    val isConfig = (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0
                    val isEos = (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0

                    if (!isConfig && encodedData != null && bufferInfo.size > 0) {
                        if (lastPts >= 0L && bufferInfo.presentationTimeUs <= lastPts) {
                            bufferInfo.presentationTimeUs = lastPts + 1_000L
                        }
                        synchronized(muxerLock) {
                            if (muxerStarted && audioTrackIndex >= 0) {
                                encodedData.position(bufferInfo.offset)
                                encodedData.limit(bufferInfo.offset + bufferInfo.size)
                                runCatching {
                                    muxer?.writeSampleData(audioTrackIndex, encodedData, bufferInfo)
                                    lastPts = bufferInfo.presentationTimeUs
                                }
                            }
                        }
                    }
                    encoder.releaseOutputBuffer(outputIndex, false)
                    if (isEos) break
                }
                else -> break
            }
        }
        return lastPts
    }

    private fun tryStartMuxerLocked() {
        if (muxerStarted) return
        val videoReady = videoTrackIndex >= 0
        val audioReady = !audioEnabled || audioTrackIndex >= 0
        if (videoReady && audioReady) {
            muxer?.start()
            muxerStarted = true
        }
    }

    private fun shortsToLittleEndianBytes(src: ShortArray, count: Int, dst: ByteArray) {
        for (i in 0 until count) {
            val s = src[i].toInt()
            dst[i * 2] = (s and 0xFF).toByte()
            dst[i * 2 + 1] = ((s shr 8) and 0xFF).toByte()
        }
    }

    private fun computeCaptureDimensions(resolution: ResolutionOption): Triple<Int, Int, Int> {
        val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val rawWidth: Int
        val rawHeight: Int
        val dpi = context.resources.displayMetrics.densityDpi

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = wm.maximumWindowMetrics.bounds
            rawWidth = bounds.width()
            rawHeight = bounds.height()
        } else {
            @Suppress("DEPRECATION")
            val dm = DisplayMetrics().also { wm.defaultDisplay.getRealMetrics(it) }
            rawWidth = dm.widthPixels
            rawHeight = dm.heightPixels
        }

        val safeW = rawWidth.coerceAtLeast(720)
        val safeH = rawHeight.coerceAtLeast(720)
        val targetShortSide = resolution.shortSide

        val scale = if (targetShortSide > 0) {
            val currentShort = min(safeW, safeH)
            if (currentShort > targetShortSide) targetShortSide.toFloat() / currentShort.toFloat() else 1f
        } else {
            1f
        }

        val scaledW = alignTo16((safeW * scale).roundToInt()).coerceAtLeast(320)
        val scaledH = alignTo16((safeH * scale).roundToInt()).coerceAtLeast(320)
        return Triple(scaledW, scaledH, dpi)
    }

    private fun alignTo16(value: Int): Int = (value / 16) * 16

    private fun createOutputTarget(): OutputTarget {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val name = "GameRec_${stamp}_${settings.frameRate.fps}fps.mp4"

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, name)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, ClipsRepository.RELATIVE_MOVIES_PATH)
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            val uri = context.contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("Failed to create MediaStore recording entry")
            val pfd = context.contentResolver.openFileDescriptor(uri, "rw")
                ?: throw IllegalStateException("Failed to open output file descriptor")
            OutputTarget(displayName = name, mediaStoreUri = uri, fileDescriptor = pfd, legacyFile = null)
        } else {
            val dir = ClipsRepository(context).legacyOutputDir(context)
            val file = File(dir, name)
            OutputTarget(displayName = name, mediaStoreUri = null, fileDescriptor = null, legacyFile = file)
        }
    }

    private fun finalizeOutputTarget() {
        val target = outputTarget ?: return
        runCatching { target.fileDescriptor?.close() }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && target.mediaStoreUri != null) {
            val values = ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }
            runCatching { context.contentResolver.update(target.mediaStoreUri, values, null, null) }
        }
        outputTarget = null
    }

    private fun deleteOutputTarget() {
        val target = outputTarget ?: return
        runCatching { target.fileDescriptor?.close() }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && target.mediaStoreUri != null) {
            runCatching { context.contentResolver.delete(target.mediaStoreUri, null, null) }
        } else {
            runCatching { target.legacyFile?.delete() }
        }
        outputTarget = null
    }
}
