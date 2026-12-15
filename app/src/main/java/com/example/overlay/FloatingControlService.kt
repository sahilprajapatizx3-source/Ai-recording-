package com.example.overlay

import android.annotation.SuppressLint
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import com.example.MainActivity
import com.example.boost.DeviceOptimizerEngine
import com.example.model.CrosshairStyle
import com.example.model.LiveRecordingState
import com.example.model.RecordingPhase
import com.example.recorder.RecordingStateHolder
import com.example.recorder.ScreenRecordService
import com.example.recorder.formatElapsedTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Draggable Red + Black Floating Recording Controls + Pro Aim Crosshair HUD overlay.
 * Supports Start, Pause, Resume, Stop, Start Over, live temp badge, one-tap Boost, and non-touchable aim reticle.
 */
class FloatingControlService : Service() {

    companion object {
        const val ACTION_SHOW = "com.example.overlay.ACTION_SHOW"
        const val ACTION_HIDE = "com.example.overlay.ACTION_HIDE"
        const val ACTION_SHOW_CROSSHAIR = "com.example.overlay.ACTION_SHOW_CROSSHAIR"
        const val ACTION_HIDE_CROSSHAIR = "com.example.overlay.ACTION_HIDE_CROSSHAIR"
        const val EXTRA_AUTO_TRIGGER_START = "extra_auto_trigger_start"

        fun show(context: Context) {
            if (!Settings.canDrawOverlays(context)) return
            context.startService(
                Intent(context, FloatingControlService::class.java).apply { action = ACTION_SHOW }
            )
        }

        fun hide(context: Context) {
            context.startService(
                Intent(context, FloatingControlService::class.java).apply { action = ACTION_HIDE }
            )
        }

        fun showCrosshair(context: Context) {
            if (!Settings.canDrawOverlays(context)) return
            context.startService(
                Intent(context, FloatingControlService::class.java).apply { action = ACTION_SHOW_CROSSHAIR }
            )
        }

        fun hideCrosshair(context: Context) {
            context.startService(
                Intent(context, FloatingControlService::class.java).apply { action = ACTION_HIDE_CROSSHAIR }
            )
        }
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var windowManager: WindowManager
    private lateinit var optimizerEngine: DeviceOptimizerEngine

    private var rootContainer: LinearLayout? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var crosshairView: CrosshairReticleView? = null

    private var orbLabel: TextView? = null
    private var orbSubLabel: TextView? = null
    private var expandedPanel: LinearLayout? = null
    private var startBtn: TextView? = null
    private var pauseResumeBtn: TextView? = null
    private var stopBtn: TextView? = null
    private var startOverBtn: TextView? = null
    private var boostBtn: TextView? = null

    private var isExpanded = false
    private var latestState = LiveRecordingState()
    private var observing = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        optimizerEngine = DeviceOptimizerEngine(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_HIDE -> {
                removeControlBubble()
                stopSelfIfNothingVisible()
            }
            ACTION_SHOW_CROSSHAIR -> {
                if (Settings.canDrawOverlays(this)) {
                    attachCrosshair()
                    startObservingIfNeeded()
                }
            }
            ACTION_HIDE_CROSSHAIR -> {
                removeCrosshair()
                stopSelfIfNothingVisible()
            }
            else -> {
                if (!Settings.canDrawOverlays(this)) {
                    RecordingStateHolder.setOverlayVisible(false)
                    stopSelfIfNothingVisible()
                    return START_NOT_STICKY
                }
                if (rootContainer == null) {
                    attachOverlay()
                }
                startObservingIfNeeded()
            }
        }
        return START_STICKY
    }

    private fun overlayWindowType(): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun attachOverlay() {
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayWindowType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(12)
            y = dp(180)
        }
        layoutParams = params

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), dp(4), dp(4), dp(4))
            background = createPillDrawable(
                fillColor = Color.parseColor("#EE0B0B0E"),
                strokeColor = Color.parseColor("#E51A2E"),
                cornerRadiusDp = 32f
            )
            elevation = dp(10).toFloat()
        }

        val orbBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            minimumWidth = dp(54)
            minimumHeight = dp(54)
            setPadding(dp(8), dp(6), dp(8), dp(6))
            background = createPillDrawable(
                fillColor = Color.parseColor("#E51A2E"),
                strokeColor = Color.parseColor("#FF5C6C"),
                cornerRadiusDp = 28f
            )
        }

        val primaryText = TextView(this).apply {
            text = "NO1"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            gravity = Gravity.CENTER
        }
        val secondaryText = TextView(this).apply {
            text = "60•33°"
            setTextColor(Color.parseColor("#FFD6DA"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 8.5f)
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            gravity = Gravity.CENTER
        }
        orbBox.addView(primaryText)
        orbBox.addView(secondaryText)
        orbLabel = primaryText
        orbSubLabel = secondaryText

        var initialX = 0
        var initialY = 0
        var touchX = 0f
        var touchY = 0f
        var isDragging = false

        orbBox.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    touchX = event.rawX
                    touchY = event.rawY
                    isDragging = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - touchX).toInt()
                    val dy = (event.rawY - touchY).toInt()
                    if (abs(dx) > dp(5) || abs(dy) > dp(5)) {
                        isDragging = true
                    }
                    if (isDragging) {
                        params.x = initialX + dx
                        params.y = initialY + dy
                        runCatching { windowManager.updateViewLayout(container, params) }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!isDragging) {
                        toggleExpanded()
                    }
                    true
                }
                else -> false
            }
        }

        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(6), 0, dp(4), 0)
            visibility = View.GONE
        }

        val startButton = createHudButton(
            label = "START",
            bgHex = "#E51A2E",
            textHex = "#FFFFFF"
        ) {
            isExpanded = false
            expandedPanel?.visibility = View.GONE
            val launchIntent = Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(EXTRA_AUTO_TRIGGER_START, true)
            }
            startActivity(launchIntent)
        }

        val pauseResumeButton = createHudButton(
            label = "PAUSE",
            bgHex = "#22222B",
            textHex = "#F6F7F9"
        ) {
            when (latestState.phase) {
                is RecordingPhase.Recording -> ScreenRecordService.sendAction(this, ScreenRecordService.ACTION_PAUSE)
                is RecordingPhase.Paused -> ScreenRecordService.sendAction(this, ScreenRecordService.ACTION_RESUME)
                else -> Unit
            }
        }

        val stopButton = createHudButton(
            label = "STOP",
            bgHex = "#B31222",
            textHex = "#FFFFFF"
        ) {
            ScreenRecordService.sendAction(this, ScreenRecordService.ACTION_STOP)
            isExpanded = false
            expandedPanel?.visibility = View.GONE
        }

        val startOverButton = createHudButton(
            label = "RESTART",
            bgHex = "#2C1216",
            textHex = "#FF6B79"
        ) {
            ScreenRecordService.sendAction(this, ScreenRecordService.ACTION_START_OVER)
        }

        val boostButton = createHudButton(
            label = "BOOST",
            bgHex = "#10281A",
            textHex = "#2ED573"
        ) {
            triggerInGameBoost()
        }

        val closeButton = createHudButton(
            label = "✕",
            bgHex = "#1A1A22",
            textHex = "#9EA3B0",
            minWidthDp = 36
        ) {
            removeControlBubble()
            stopSelfIfNothingVisible()
        }

        startBtn = startButton
        pauseResumeBtn = pauseResumeButton
        stopBtn = stopButton
        startOverBtn = startOverButton
        boostBtn = boostButton
        expandedPanel = panel

        panel.addView(startButton)
        panel.addView(pauseResumeButton)
        panel.addView(stopButton)
        panel.addView(startOverButton)
        panel.addView(boostButton)
        panel.addView(closeButton)

        container.addView(orbBox)
        container.addView(panel)

        rootContainer = container
        runCatching {
            windowManager.addView(container, params)
            RecordingStateHolder.setOverlayVisible(true)
        }.onFailure {
            rootContainer = null
            RecordingStateHolder.setOverlayVisible(false)
        }
    }

    private fun attachCrosshair() {
        if (crosshairView != null) {
            crosshairView?.setReticleStyle(RecordingStateHolder.crosshairStyle.value)
            return
        }
        val sizePx = dp(48)
        val params = WindowManager.LayoutParams(
            sizePx,
            sizePx,
            overlayWindowType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.CENTER
        }
        val reticle = CrosshairReticleView(this).apply {
            setReticleStyle(RecordingStateHolder.crosshairStyle.value)
        }
        runCatching {
            windowManager.addView(reticle, params)
            crosshairView = reticle
            RecordingStateHolder.setCrosshairVisible(true)
        }.onFailure {
            crosshairView = null
            RecordingStateHolder.setCrosshairVisible(false)
        }
    }

    private fun triggerInGameBoost() {
        val btn = boostBtn ?: return
        btn.text = "…"
        serviceScope.launch {
            val report = optimizerEngine.cleanPhoneNow()
            RecordingStateHolder.updateThermal(
                tempCelsius = report.tempAfterCelsius,
                isThrottling = RecordingStateHolder.state.value.isThermalThrottlingActive
            )
            btn.text = "COOL!"
            delay(1_400L)
            btn.text = "BOOST"
        }
    }

    private fun startObservingIfNeeded() {
        if (observing) return
        observing = true
        serviceScope.launch {
            combine(
                RecordingStateHolder.state,
                RecordingStateHolder.overlayOpacity,
                RecordingStateHolder.crosshairStyle
            ) { state, opacity, style -> Triple(state, opacity, style) }
                .collect { (state, opacity, style) ->
                    latestState = state
                    rootContainer?.alpha = opacity
                    crosshairView?.setReticleStyle(style)
                    renderState(state)
                }
        }
    }

    private fun renderState(state: LiveRecordingState) {
        val tempInt = state.liveTempCelsius.roundToInt()
        when (val phase = state.phase) {
            is RecordingPhase.Idle -> {
                orbLabel?.text = "NO1"
                orbSubLabel?.text = "${state.activeFps}•${tempInt}°"
                startBtn?.visibility = View.VISIBLE
                pauseResumeBtn?.visibility = View.GONE
                stopBtn?.visibility = View.GONE
                startOverBtn?.visibility = View.GONE
            }
            is RecordingPhase.Countdown -> {
                orbLabel?.text = "${phase.secondsRemaining}s"
                orbSubLabel?.text = "READY"
                startBtn?.visibility = View.GONE
                pauseResumeBtn?.visibility = View.GONE
                stopBtn?.visibility = View.VISIBLE
                startOverBtn?.visibility = View.GONE
            }
            is RecordingPhase.Recording -> {
                orbLabel?.text = formatElapsedTime(state.elapsedMs)
                orbSubLabel?.text = if (state.isThermalThrottlingActive) {
                    "COOL ${tempInt}°"
                } else {
                    "● ${tempInt}°C"
                }
                startBtn?.visibility = View.GONE
                pauseResumeBtn?.visibility = View.VISIBLE
                pauseResumeBtn?.text = "PAUSE"
                stopBtn?.visibility = View.VISIBLE
                startOverBtn?.visibility = View.VISIBLE
            }
            is RecordingPhase.Paused -> {
                orbLabel?.text = formatElapsedTime(state.elapsedMs)
                orbSubLabel?.text = "❚❚ ${tempInt}°"
                startBtn?.visibility = View.GONE
                pauseResumeBtn?.visibility = View.VISIBLE
                pauseResumeBtn?.text = "RESUME"
                stopBtn?.visibility = View.VISIBLE
                startOverBtn?.visibility = View.VISIBLE
            }
            is RecordingPhase.Saving -> {
                orbLabel?.text = "SAVE"
                orbSubLabel?.text = "…"
                startBtn?.visibility = View.GONE
                pauseResumeBtn?.visibility = View.GONE
                stopBtn?.visibility = View.GONE
                startOverBtn?.visibility = View.GONE
            }
        }
    }

    private fun toggleExpanded() {
        isExpanded = !isExpanded
        expandedPanel?.visibility = if (isExpanded) View.VISIBLE else View.GONE
        val container = rootContainer ?: return
        val params = layoutParams ?: return
        runCatching { windowManager.updateViewLayout(container, params) }
    }

    private fun createHudButton(
        label: String,
        bgHex: String,
        textHex: String,
        minWidthDp: Int = 52,
        onClick: () -> Unit
    ): TextView {
        return TextView(this).apply {
            text = label
            setTextColor(Color.parseColor(textHex))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            gravity = Gravity.CENTER
            minWidth = dp(minWidthDp)
            minHeight = dp(38)
            setPadding(dp(9), dp(6), dp(9), dp(6))
            background = createPillDrawable(
                fillColor = Color.parseColor(bgHex),
                strokeColor = Color.parseColor("#33FFFFFF"),
                cornerRadiusDp = 20f
            )
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginEnd = dp(5)
            }
            setOnClickListener { onClick() }
        }
    }

    private fun createPillDrawable(fillColor: Int, strokeColor: Int, cornerRadiusDp: Float): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(fillColor)
            cornerRadius = dp(cornerRadiusDp.toInt()).toFloat()
            setStroke(dp(1), strokeColor)
        }
    }

    private fun dp(value: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics
        ).toInt()
    }

    private fun removeControlBubble() {
        rootContainer?.let { view ->
            runCatching { windowManager.removeView(view) }
        }
        rootContainer = null
        RecordingStateHolder.setOverlayVisible(false)
    }

    private fun removeCrosshair() {
        crosshairView?.let { view ->
            runCatching { windowManager.removeView(view) }
        }
        crosshairView = null
        RecordingStateHolder.setCrosshairVisible(false)
    }

    private fun stopSelfIfNothingVisible() {
        if (rootContainer == null && crosshairView == null) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        removeControlBubble()
        removeCrosshair()
        serviceScope.cancel()
        super.onDestroy()
    }

    private class CrosshairReticleView(context: Context) : View(context) {
        private var style: CrosshairStyle = CrosshairStyle.TACTICAL_CROSS

        private val outlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(185, 7, 7, 9)
            style = Paint.Style.STROKE
            strokeWidth = 5f
            strokeCap = Paint.Cap.ROUND
        }

        private val crimsonPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FF2A3D")
            style = Paint.Style.STROKE
            strokeWidth = 2.6f
            strokeCap = Paint.Cap.ROUND
        }

        private val dotFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FF2A3D")
            style = Paint.Style.FILL
        }

        fun setReticleStyle(newStyle: CrosshairStyle) {
            if (style != newStyle) {
                style = newStyle
                invalidate()
            }
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val cx = width / 2f
            val cy = height / 2f
            val r = (minOf(width, height) / 2f) * 0.72f

            when (style) {
                CrosshairStyle.CRIMSON_DOT -> {
                    canvas.drawCircle(cx, cy, 6.5f, outlinePaint)
                    canvas.drawCircle(cx, cy, 4.5f, dotFillPaint)
                }
                CrosshairStyle.TACTICAL_CROSS -> {
                    val gap = r * 0.28f
                    val arm = r * 0.85f
                    drawCrossLine(canvas, cx - arm, cy, cx - gap, cy)
                    drawCrossLine(canvas, cx + gap, cy, cx + arm, cy)
                    drawCrossLine(canvas, cx, cy - arm, cx, cy - gap)
                    drawCrossLine(canvas, cx, cy + gap, cx, cy + arm)
                    canvas.drawCircle(cx, cy, 3f, dotFillPaint)
                }
                CrosshairStyle.SCOPE_RING -> {
                    canvas.drawCircle(cx, cy, r * 0.68f, outlinePaint)
                    canvas.drawCircle(cx, cy, r * 0.68f, crimsonPaint)
                    val tick = r * 0.92f
                    val inner = r * 0.52f
                    drawCrossLine(canvas, cx - tick, cy, cx - inner, cy)
                    drawCrossLine(canvas, cx + inner, cy, cx + tick, cy)
                    drawCrossLine(canvas, cx, cy - tick, cx, cy - inner)
                    drawCrossLine(canvas, cx, cy + inner, cx, cy + tick)
                    canvas.drawCircle(cx, cy, 3.2f, dotFillPaint)
                }
            }
        }

        private fun drawCrossLine(canvas: Canvas, x1: Float, y1: Float, x2: Float, y2: Float) {
            canvas.drawLine(x1, y1, x2, y2, outlinePaint)
            canvas.drawLine(x1, y1, x2, y2, crimsonPaint)
        }
    }
}
