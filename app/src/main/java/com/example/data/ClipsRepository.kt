package com.example.data

import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.model.RecordedClip
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class ClipsRepository(private val context: Context) {

    companion object {
        const val RECORDINGS_FOLDER_NAME = "GameRecorder"
        val RELATIVE_MOVIES_PATH: String = "${Environment.DIRECTORY_MOVIES}/$RECORDINGS_FOLDER_NAME"
    }

    suspend fun loadClips(): List<RecordedClip> = withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            loadFromMediaStore()
        } else {
            loadFromLegacyDirectory()
        }
    }

    private fun loadFromMediaStore(): List<RecordedClip> {
        val clips = mutableListOf<RecordedClip>()
        val projection = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.DURATION,
            MediaStore.Video.Media.SIZE,
            MediaStore.Video.Media.DATE_ADDED,
            MediaStore.Video.Media.WIDTH,
            MediaStore.Video.Media.HEIGHT
        )
        val selection = "${MediaStore.Video.Media.RELATIVE_PATH} LIKE ? AND ${MediaStore.Video.Media.IS_PENDING} = 0"
        val selectionArgs = arrayOf("%$RECORDINGS_FOLDER_NAME%")
        val sortOrder = "${MediaStore.Video.Media.DATE_ADDED} DESC"

        runCatching {
            context.contentResolver.query(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                sortOrder
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
                val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_ADDED)
                val widthCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.WIDTH)
                val heightCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.HEIGHT)

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val uri = ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id)
                    val displayName = cursor.getString(nameCol) ?: "GameClip_$id.mp4"
                    val size = cursor.getLong(sizeCol)
                    if (size <= 0L) continue
                    clips.add(
                        RecordedClip(
                            id = id,
                            uri = uri,
                            displayName = displayName,
                            durationMs = cursor.getLong(durationCol),
                            sizeBytes = size,
                            dateAddedSec = cursor.getLong(dateCol),
                            width = cursor.getInt(widthCol),
                            height = cursor.getInt(heightCol)
                        )
                    )
                }
            }
        }
        return clips
    }

    private fun loadFromLegacyDirectory(): List<RecordedClip> {
        val dir = legacyOutputDir(context)
        val files = dir.listFiles { file -> file.isFile && file.extension.equals("mp4", ignoreCase = true) }
            ?.sortedByDescending { it.lastModified() }
            ?: return emptyList()

        return files.mapNotNull { file ->
            if (file.length() <= 0L) return@mapNotNull null
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            var durationMs = 0L
            var width = 0
            var height = 0
            val retriever = MediaMetadataRetriever()
            runCatching {
                retriever.setDataSource(file.absolutePath)
                durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
                height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            }
            runCatching { retriever.release() }

            RecordedClip(
                id = file.absolutePath.hashCode().toLong(),
                uri = uri,
                displayName = file.name,
                durationMs = durationMs,
                sizeBytes = file.length(),
                dateAddedSec = file.lastModified() / 1000L,
                width = width,
                height = height,
                filePath = file.absolutePath
            )
        }
    }

    suspend fun deleteClip(clip: RecordedClip): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                context.contentResolver.delete(clip.uri, null, null) > 0
            } else {
                clip.filePath?.let { File(it).delete() } ?: false
            }
        }.getOrDefault(false)
    }

    suspend fun loadThumbnail(uri: Uri): Bitmap? = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            retriever.getFrameAtTime(500_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: retriever.getFrameAtTime(0L)
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    fun legacyOutputDir(ctx: Context): File {
        val base = ctx.getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: ctx.filesDir
        return File(base, RECORDINGS_FOLDER_NAME).apply { mkdirs() }
    }
}
