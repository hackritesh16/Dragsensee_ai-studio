package com.example.overlay

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.util.DisplayMetrics
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import com.example.MainActivity
import com.example.R
import com.example.data.repository.TrackingSampleRepository
import com.example.overlay.vision.HeuristicVisionPipeline
import com.example.overlay.vision.VisionFrameDetector
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.UUID
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Foreground MediaProjection + Visual Overlay service for Free Fire Training Ground analysis.
 *
 * Compliance & Architecture:
 * - Calls ServiceCompat.startForeground(..., FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION) BEFORE getMediaProjection.
 * - Registers MediaProjection.Callback BEFORE createVirtualDisplay.
 * - Visual guide overlay uses FLAG_NOT_TOUCHABLE | FLAG_NOT_FOCUSABLE so game touches are never blocked.
 * - Replaceable [VisionFrameDetector] analyzes genuine MediaProjection RGBA frames.
 * - Persists local tracking samples to Room via [TrackingSampleRepository] on Dispatchers.IO.
 * - Supports 1-tap Manual Target Correction anchor placement when automatic detection misses,
 *   immediately restoring full pass-through mode after the tap.
 * - Zero touch injection, zero auto-aim, zero game modification.
 */
class ScreenAnalysisService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler = Handler(Looper.getMainLooper())

    private lateinit var sampleRepository: TrackingSampleRepository
    private val visionDetector: VisionFrameDetector = HeuristicVisionPipeline()

    private var windowManager: WindowManager? = null
    private var visualOverlayView: VisualOverlayCanvasView? = null
    private var floatingPillView: View? = null
    private var floatingPillParams: WindowManager.LayoutParams? = null
    private var targetPickerOverlayView: View? = null

    private var statusDotView: View? = null
    private var statusTitleView: TextView? = null
    private var statusDetailView: TextView? = null
    private var manualFixButtonView: TextView? = null
    private var toggleButtonView: TextView? = null

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var captureThread: HandlerThread? = null
    private var captureHandler: Handler? = null

    @Volatile
    private var currentConfig: OverlayCalibrationConfig = OverlayCalibrationConfig()
    @Volatile
    private var currentManualCorrection: ManualTargetCorrection = ManualTargetCorrection()
    @Volatile
    private var recordingSamplesEnabled: Boolean = true
    @Volatile
    private var analysisEnabled: Boolean = true
    @Volatile
    private var lastFrameProcessElapsedMs: Long = 0L
    @Volatile
    private var lastSampleSavedElapsedMs: Long = 0L

    private var activeSessionId: String = UUID.randomUUID().toString()
    private var sessionSamplesRecorded: Int = 0
    private var analyzedFrameCount: Long = 0L
    private var smoothedFps: Float = 0f
    private var lastCaptureWidth: Int = 0
    private var lastCaptureHeight: Int = 0
    private var latestResult: FrameAnalysisResult = FrameAnalysisResult()

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            mainHandler.post {
                stopSessionAndSelf()
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        sampleRepository = TrackingSampleRepository.fromContext(applicationContext)
        currentConfig = OverlayCalibrationStore.ensureLoaded(applicationContext)

        serviceScope.launch {
            OverlayCalibrationStore.config.collect { updatedConfig ->
                currentConfig = updatedConfig
                visualOverlayView?.updateOverlayState(
                    newConfig = updatedConfig,
                    newResult = latestResult,
                    newManualCorrection = currentManualCorrection,
                    isAnalyzing = analysisEnabled
                )
            }
        }

        serviceScope.launch {
            OverlayRuntimeState.snapshot.collect { snap ->
                val changedManual = snap.manualCorrection != currentManualCorrection
                currentManualCorrection = snap.manualCorrection
                recordingSamplesEnabled = snap.recordingSamples
                if (changedManual) {
                    visualOverlayView?.updateOverlayState(
                        newConfig = currentConfig,
                        newResult = latestResult,
                        newManualCorrection = currentManualCorrection,
                        isAnalyzing = analysisEnabled
                    )
                    updateFloatingPillUi()
                }
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopSessionAndSelf()
                return START_NOT_STICKY
            }
            ACTION_TOGGLE_PAUSE -> {
                toggleAnalysisPaused()
                return START_NOT_STICKY
            }
            ACTION_START -> {
                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
                val resultData = IntentCompat.getParcelableExtra(intent, EXTRA_RESULT_DATA, Intent::class.java)
                if (resultCode != Activity.RESULT_OK || resultData == null) {
                    OverlayRuntimeState.resetToIdle("Screen capture permission was not granted.")
                    stopSelf()
                    return START_NOT_STICKY
                }
                startProjectionSession(resultCode, resultData)
                return START_NOT_STICKY
            }
            else -> {
                stopSelf()
                return START_NOT_STICKY
            }
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (mediaProjection != null) {
            mainHandler.post {
                recreateVirtualDisplay()
                clampFloatingPillToScreen()
            }
        }
    }

    private fun startProjectionSession(resultCode: Int, resultData: Intent) {
        if (!Settings.canDrawOverlays(this)) {
            OverlayRuntimeState.resetToIdle("Display-over-other-apps permission is required.")
            stopSelf()
            return
        }

        // Step 1 (Android 14-16 Mandatory): Enter foreground with MEDIA_PROJECTION type BEFORE getMediaProjection.
        try {
            ensureNotificationChannel()
            val notification = buildForegroundNotification(isPaused = false)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceCompat.startForeground(
                    this,
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (e: Exception) {
            OverlayRuntimeState.resetToIdle("Unable to start foreground service: ${e.localizedMessage ?: "unknown error"}")
            stopSelf()
            return
        }

        releaseCaptureOnly()

        // Step 2: Acquire MediaProjection and register Callback BEFORE createVirtualDisplay
        try {
            val projectionManager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            val projection = projectionManager.getMediaProjection(resultCode, resultData)
            if (projection == null) {
                OverlayRuntimeState.resetToIdle("MediaProjection could not be initialized.")
                stopSessionAndSelf(preserveError = true)
                return
            }

            val thread = HandlerThread("DragSenseFrameCapture").apply { start() }
            captureThread = thread
            captureHandler = Handler(thread.looper)

            projection.registerCallback(projectionCallback, captureHandler)
            mediaProjection = projection

            activeSessionId = UUID.randomUUID().toString()
            sessionSamplesRecorded = 0
            analysisEnabled = true
            analyzedFrameCount = 0L
            smoothedFps = 0f
            lastFrameProcessElapsedMs = 0L
            lastSampleSavedElapsedMs = 0L
            visionDetector.reset()

            attachVisualOverlayIfNeeded()
            attachFloatingControllerIfNeeded()
            recreateVirtualDisplay()

            OverlayRuntimeState.update { prev ->
                prev.copy(
                    status = OverlayServiceStatus.RUNNING,
                    analysisEnabled = true,
                    sessionSamplesRecorded = 0,
                    fps = 0f,
                    framesAnalyzed = 0L,
                    captureWidth = lastCaptureWidth,
                    captureHeight = lastCaptureHeight,
                    lastFrameResult = FrameAnalysisResult(
                        engineName = visionDetector.engineName,
                        statusNote = "Capture active • waiting for frames"
                    ),
                    errorMessage = null
                )
            }
            updateFloatingPillUi()
        } catch (e: Exception) {
            OverlayRuntimeState.resetToIdle("Screen capture error: ${e.localizedMessage ?: "failed to start"}")
            stopSessionAndSelf(preserveError = true)
        }
    }

    private fun recreateVirtualDisplay() {
        val projection = mediaProjection ?: return
        val handler = captureHandler ?: return

        virtualDisplay?.release()
        virtualDisplay = null
        imageReader?.close()
        imageReader = null
        visionDetector.reset()

        val (screenW, screenH, densityDpi) = resolveDisplayDimensions()
        val longEdge = max(screenW, screenH).coerceAtLeast(1)
        val scale = if (longEdge > MAX_CAPTURE_LONG_EDGE) {
            MAX_CAPTURE_LONG_EDGE.toFloat() / longEdge.toFloat()
        } else {
            1f
        }
        val captureW = max(160, ((screenW * scale).roundToInt() and 0xFFFE))
        val captureH = max(160, ((screenH * scale).roundToInt() and 0xFFFE))
        lastCaptureWidth = captureW
        lastCaptureHeight = captureH

        val reader = ImageReader.newInstance(captureW, captureH, PixelFormat.RGBA_8888, 2)
        reader.setOnImageAvailableListener({ r ->
            val image = try {
                r.acquireLatestImage()
            } catch (_: IllegalStateException) {
                null
            } ?: return@setOnImageAvailableListener

            try {
                if (!analysisEnabled) return@setOnImageAvailableListener

                val nowElapsed = SystemClock.elapsedRealtime()
                val elapsedDelta = nowElapsed - lastFrameProcessElapsedMs
                if (lastFrameProcessElapsedMs != 0L && elapsedDelta < MIN_FRAME_INTERVAL_MS) {
                    return@setOnImageAvailableListener
                }
                if (lastFrameProcessElapsedMs != 0L && elapsedDelta > 0L) {
                    val instantFps = 1000f / elapsedDelta.toFloat()
                    smoothedFps = if (smoothedFps == 0f) instantFps else (smoothedFps * 0.72f + instantFps * 0.28f)
                }
                lastFrameProcessElapsedMs = nowElapsed

                val configSnapshot = currentConfig
                val manualSnapshot = currentManualCorrection

                val result = visionDetector.analyzeFrame(
                    image = image,
                    config = configSnapshot,
                    manualCorrection = manualSnapshot,
                    timestampMs = System.currentTimeMillis()
                )
                analyzedFrameCount++
                latestResult = result

                // Persist real tracking samples locally in Room (throttled for low battery/IO cost)
                if (recordingSamplesEnabled &&
                    (result.enemyDetected || result.crosshairDetected) &&
                    (nowElapsed - lastSampleSavedElapsedMs >= SAMPLE_LOG_INTERVAL_MS)
                ) {
                    lastSampleSavedElapsedMs = nowElapsed
                    sessionSamplesRecorded++
                    val sessionIdCopy = activeSessionId
                    val sensCopy = configSnapshot.generalSensitivity
                    ioScope.launch {
                        try {
                            sampleRepository.recordSample(
                                sessionId = sessionIdCopy,
                                generalSensitivity = sensCopy,
                                result = result
                            )
                        } catch (_: Exception) {
                        }
                    }
                }

                val recordedNow = sessionSamplesRecorded
                OverlayRuntimeState.update { prev ->
                    prev.copy(
                        status = OverlayServiceStatus.RUNNING,
                        analysisEnabled = true,
                        sessionSamplesRecorded = recordedNow,
                        fps = smoothedFps,
                        framesAnalyzed = analyzedFrameCount,
                        captureWidth = captureW,
                        captureHeight = captureH,
                        lastFrameResult = result,
                        errorMessage = null
                    )
                }

                mainHandler.post {
                    visualOverlayView?.updateOverlayState(
                        newConfig = currentConfig,
                        newResult = result,
                        newManualCorrection = currentManualCorrection,
                        isAnalyzing = analysisEnabled
                    )
                    updateFloatingPillUi()
                }
            } finally {
                image.close()
            }
        }, handler)

        imageReader = reader
        virtualDisplay = projection.createVirtualDisplay(
            "DragSenseOverlayCapture",
            captureW,
            captureH,
            densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            reader.surface,
            null,
            handler
        )
    }

    private fun toggleAnalysisPaused() {
        if (mediaProjection == null) return
        analysisEnabled = !analysisEnabled
        if (!analysisEnabled) {
            smoothedFps = 0f
            lastFrameProcessElapsedMs = 0L
        } else {
            visionDetector.reset()
        }

        val status = if (analysisEnabled) OverlayServiceStatus.RUNNING else OverlayServiceStatus.PAUSED
        OverlayRuntimeState.update { prev ->
            prev.copy(
                status = status,
                analysisEnabled = analysisEnabled,
                fps = if (analysisEnabled) prev.fps else 0f,
                lastFrameResult = if (analysisEnabled) {
                    prev.lastFrameResult.copy(statusNote = "Resumed real-time tracking")
                } else {
                    prev.lastFrameResult.copy(statusNote = "Analysis paused • overlay visible")
                }
            )
        }

        visualOverlayView?.updateOverlayState(
            newConfig = currentConfig,
            newResult = latestResult,
            newManualCorrection = currentManualCorrection,
            isAnalyzing = analysisEnabled
        )
        updateFloatingPillUi()

        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIFICATION_ID, buildForegroundNotification(isPaused = !analysisEnabled))
    }

    /**
     * One-tap translucent Manual Target Correction picker over the screen.
     * Immediately removes itself after a single tap (or Cancel) so normal game touch controls stay unblocked.
     */
    private fun showManualTargetPicker() {
        val wm = windowManager ?: return
        if (targetPickerOverlayView != null) {
            dismissManualTargetPicker()
            return
        }

        val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val pickerRoot = FrameLayout(this).apply {
            setBackgroundColor(Color.argb(64, 5, 10, 20))
        }

        val banner = TextView(this).apply {
            text = "TAP ENEMY BOT TO SET MANUAL ANCHOR  •  TAP HERE TO CANCEL"
            setTextColor(Color.parseColor("#050A14"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            paint.isFakeBoldText = true
            gravity = Gravity.CENTER
            setPadding(dpInt(14f), dpInt(10f), dpInt(14f), dpInt(10f))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(18f)
                setColor(COLOR_AMBER)
            }
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP or Gravity.CENTER_HORIZONTAL
            ).apply {
                topMargin = dpInt(36f)
            }
            setOnClickListener { dismissManualTargetPicker() }
        }
        pickerRoot.addView(banner)

        pickerRoot.setOnTouchListener { _, event ->
            if (event.actionMasked == MotionEvent.ACTION_DOWN) {
                val (screenW, screenH, _) = resolveDisplayDimensions()
                val normX = (event.rawX / screenW.toFloat()).coerceIn(0.08f, 0.92f)
                val normY = (event.rawY / screenH.toFloat()).coerceIn(0.10f, 0.90f)
                OverlayRuntimeState.updateManualCorrection { prev ->
                    prev.copy(
                        enabled = true,
                        anchorX = normX,
                        anchorY = normY
                    )
                }
                dismissManualTargetPicker()
                true
            } else {
                false
            }
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }

        wm.addView(pickerRoot, params)
        targetPickerOverlayView = pickerRoot
    }

    private fun dismissManualTargetPicker() {
        val wm = windowManager ?: return
        targetPickerOverlayView?.let { view ->
            try {
                wm.removeView(view)
            } catch (_: Exception) {
            }
        }
        targetPickerOverlayView = null
    }

    private fun attachVisualOverlayIfNeeded() {
        val wm = windowManager ?: return
        if (visualOverlayView != null) return

        val overlayView = VisualOverlayCanvasView(this).apply {
            updateOverlayState(currentConfig, latestResult, currentManualCorrection, analysisEnabled)
        }

        val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        // CRITICAL: FLAG_NOT_TOUCHABLE | FLAG_NOT_FOCUSABLE guarantees zero interference with Free Fire touches
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }

        wm.addView(overlayView, params)
        visualOverlayView = overlayView
    }

    private fun attachFloatingControllerIfNeeded() {
        val wm = windowManager ?: return
        if (floatingPillView != null) return

        val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dpInt(14f)
            y = dpInt(56f)
        }

        val pill = buildFloatingPillView(params, wm)
        wm.addView(pill, params)
        floatingPillView = pill
        floatingPillParams = params
        updateFloatingPillUi()
    }

    private fun buildFloatingPillView(
        params: WindowManager.LayoutParams,
        wm: WindowManager
    ): View {
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dpInt(10f), dpInt(7f), dpInt(8f), dpInt(7f))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(24f)
                setColor(Color.argb(230, 9, 17, 33))
                setStroke(dpInt(1.2f), Color.argb(180, 0, 229, 255))
            }
            elevation = dp(8f)
        }

        val dot = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(dpInt(9f), dpInt(9f)).apply {
                marginEnd = dpInt(7f)
            }
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(COLOR_MINT)
            }
        }
        statusDotView = dot
        container.addView(dot)

        val textColumn = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginEnd = dpInt(8f)
            }
        }

        val titleTv = TextView(this).apply {
            text = "LIVE"
            setTextColor(Color.parseColor("#F1F7FF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            paint.isFakeBoldText = true
        }
        statusTitleView = titleTv

        val detailTv = TextView(this).apply {
            text = "CH -- • EN --"
            setTextColor(Color.parseColor("#A7B8D4"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.2f)
        }
        statusDetailView = detailTv

        textColumn.addView(titleTv)
        textColumn.addView(detailTv)
        container.addView(textColumn)

        // Manual target correction 1-tap button (tap to pick anchor; long-press or tap when active to clear)
        val fixBtn = TextView(this).apply {
            text = "FIX"
            setTextColor(COLOR_AMBER)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            paint.isFakeBoldText = true
            gravity = Gravity.CENTER
            minHeight = dpInt(34f)
            setPadding(dpInt(8f), dpInt(6f), dpInt(8f), dpInt(6f))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(13f)
                setColor(Color.argb(46, 255, 183, 3))
                setStroke(dpInt(1f), Color.argb(175, 255, 183, 3))
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginEnd = dpInt(6f)
            }
            contentDescription = "Manual target correction anchor"
            setOnClickListener {
                if (currentManualCorrection.enabled) {
                    OverlayRuntimeState.clearManualCorrection()
                } else {
                    showManualTargetPicker()
                }
            }
        }
        manualFixButtonView = fixBtn
        container.addView(fixBtn)

        val toggleBtn = TextView(this).apply {
            text = "PAUSE"
            setTextColor(Color.parseColor("#050A14"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            paint.isFakeBoldText = true
            gravity = Gravity.CENTER
            minHeight = dpInt(34f)
            setPadding(dpInt(9f), dpInt(6f), dpInt(9f), dpInt(6f))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(13f)
                setColor(COLOR_CYAN)
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginEnd = dpInt(6f)
            }
            contentDescription = "Start or pause live frame analysis"
            setOnClickListener { toggleAnalysisPaused() }
        }
        toggleButtonView = toggleBtn
        container.addView(toggleBtn)

        val stopBtn = TextView(this).apply {
            text = "STOP"
            setTextColor(Color.parseColor("#FF4D6D"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            paint.isFakeBoldText = true
            gravity = Gravity.CENTER
            minHeight = dpInt(34f)
            setPadding(dpInt(9f), dpInt(6f), dpInt(9f), dpInt(6f))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(13f)
                setColor(Color.argb(55, 255, 77, 109))
                setStroke(dpInt(1f), Color.argb(170, 255, 77, 109))
            }
            contentDescription = "Stop screen analysis and hide overlay"
            setOnClickListener { stopSessionAndSelf() }
        }
        container.addView(stopBtn)

        // Draggable status pill
        var startRawX = 0f
        var startRawY = 0f
        var startParamX = 0
        var startParamY = 0
        var isDragging = false

        val dragListener = View.OnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startRawX = event.rawX
                    startRawY = event.rawY
                    startParamX = params.x
                    startParamY = params.y
                    isDragging = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - startRawX).roundToInt()
                    val dy = (event.rawY - startRawY).roundToInt()
                    if (abs(dx) > 4 || abs(dy) > 4) {
                        isDragging = true
                        params.x = startParamX + dx
                        params.y = startParamY + dy
                        try {
                            wm.updateViewLayout(container, params)
                        } catch (_: Exception) {
                        }
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (!isDragging) {
                        container.performClick()
                    }
                    true
                }
                else -> false
            }
        }
        container.setOnTouchListener(dragListener)
        textColumn.setOnTouchListener(dragListener)

        return container
    }

    private fun updateFloatingPillUi() {
        val dot = statusDotView ?: return
        val titleTv = statusTitleView ?: return
        val detailTv = statusDetailView ?: return
        val fixBtn = manualFixButtonView ?: return
        val toggleBtn = toggleButtonView ?: return

        val dotDrawable = dot.background as? GradientDrawable
        val fixBg = fixBtn.background as? GradientDrawable

        if (currentManualCorrection.enabled) {
            fixBtn.text = "CLR"
            fixBtn.setTextColor(Color.parseColor("#050A14"))
            fixBg?.setColor(COLOR_AMBER)
        } else {
            fixBtn.text = "FIX"
            fixBtn.setTextColor(COLOR_AMBER)
            fixBg?.setColor(Color.argb(46, 255, 183, 3))
        }

        if (analysisEnabled) {
            dotDrawable?.setColor(COLOR_MINT)
            val fpsText = if (smoothedFps > 0.5f) "${smoothedFps.roundToInt()} FPS" else "LIVE"
            val confPct = (latestResult.trackingConfidence * 100f).roundToInt()
            titleTv.text = if (confPct > 0) "$fpsText • $confPct%" else "TRACKING • $fpsText"

            val chFlag = if (latestResult.crosshairDetected) "CH" else "CH--"
            val enFlag = if (latestResult.enemyDetected) {
                "EN ${latestResult.rangeClass.shortCode}/${latestResult.movementDirection.shortCode}"
            } else {
                "EN--"
            }
            detailTv.text = "$chFlag • $enFlag • ${sessionSamplesRecorded}s"
            toggleBtn.text = "PAUSE"
            (toggleBtn.background as? GradientDrawable)?.setColor(COLOR_CYAN)
        } else {
            dotDrawable?.setColor(COLOR_AMBER)
            titleTv.text = "PAUSED"
            detailTv.text = "Overlay active • ${sessionSamplesRecorded} samples"
            toggleBtn.text = "START"
            (toggleBtn.background as? GradientDrawable)?.setColor(COLOR_MINT)
        }
    }

    private fun clampFloatingPillToScreen() {
        val wm = windowManager ?: return
        val pill = floatingPillView ?: return
        val params = floatingPillParams ?: return
        val (screenW, screenH, _) = resolveDisplayDimensions()
        params.x = params.x.coerceIn(0, max(0, screenW - dpInt(210f)))
        params.y = params.y.coerceIn(dpInt(16f), max(dpInt(16f), screenH - dpInt(80f)))
        try {
            wm.updateViewLayout(pill, params)
        } catch (_: Exception) {
        }
    }

    private fun resolveDisplayDimensions(): Triple<Int, Int, Int> {
        val wm = windowManager
        val densityDpi = resources.displayMetrics.densityDpi
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && wm != null) {
            val bounds = wm.currentWindowMetrics.bounds
            Triple(bounds.width().coerceAtLeast(320), bounds.height().coerceAtLeast(320), densityDpi)
        } else {
            val metrics = DisplayMetrics()
            @Suppress("DEPRECATION")
            wm?.defaultDisplay?.getRealMetrics(metrics)
            Triple(
                metrics.widthPixels.coerceAtLeast(320),
                metrics.heightPixels.coerceAtLeast(320),
                metrics.densityDpi.takeIf { it > 0 } ?: densityDpi
            )
        }
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val existing = manager.getNotificationChannel(NOTIFICATION_CHANNEL_ID)
            if (existing == null) {
                val channel = NotificationChannel(
                    NOTIFICATION_CHANNEL_ID,
                    getString(R.string.overlay_notification_channel_name),
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = getString(R.string.overlay_notification_channel_desc)
                    setShowBadge(false)
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    private fun buildForegroundNotification(isPaused: Boolean): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPendingIntent = PendingIntent.getActivity(
            this,
            1001,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val toggleIntent = Intent(this, ScreenAnalysisService::class.java).apply {
            action = ACTION_TOGGLE_PAUSE
        }
        val togglePendingIntent = PendingIntent.getService(
            this,
            1002,
            toggleIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, ScreenAnalysisService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPendingIntent = PendingIntent.getService(
            this,
            1003,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, NOTIFICATION_CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(getString(R.string.overlay_notification_title))
            .setContentText(
                if (isPaused) "Visual overlay active • Tracking paused"
                else getString(R.string.overlay_notification_text)
            )
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(openPendingIntent)
            .addAction(0, if (isPaused) "Start" else "Pause", togglePendingIntent)
            .addAction(0, "Stop", stopPendingIntent)
            .build()
    }

    private fun releaseCaptureOnly() {
        try {
            virtualDisplay?.release()
        } catch (_: Exception) {
        }
        virtualDisplay = null

        try {
            imageReader?.setOnImageAvailableListener(null, null)
            imageReader?.close()
        } catch (_: Exception) {
        }
        imageReader = null

        try {
            mediaProjection?.unregisterCallback(projectionCallback)
            mediaProjection?.stop()
        } catch (_: Exception) {
        }
        mediaProjection = null

        captureThread?.quitSafely()
        captureThread = null
        captureHandler = null
        visionDetector.reset()
    }

    private fun removeOverlays() {
        dismissManualTargetPicker()
        val wm = windowManager ?: return
        visualOverlayView?.let { view ->
            try {
                wm.removeView(view)
            } catch (_: Exception) {
            }
        }
        visualOverlayView = null

        floatingPillView?.let { view ->
            try {
                wm.removeView(view)
            } catch (_: Exception) {
            }
        }
        floatingPillView = null
        floatingPillParams = null
        statusDotView = null
        statusTitleView = null
        statusDetailView = null
        manualFixButtonView = null
        toggleButtonView = null
    }

    private fun stopSessionAndSelf(preserveError: Boolean = false) {
        releaseCaptureOnly()
        removeOverlays()
        if (!preserveError) {
            OverlayRuntimeState.resetToIdle()
        }
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        releaseCaptureOnly()
        removeOverlays()
        serviceScope.cancel()
        ioScope.cancel()
        if (OverlayRuntimeState.snapshot.value.status != OverlayServiceStatus.ERROR) {
            OverlayRuntimeState.resetToIdle()
        }
        super.onDestroy()
    }

    private fun dp(value: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, resources.displayMetrics)

    private fun dpInt(value: Float): Int = dp(value).roundToInt()

    companion object {
        private const val NOTIFICATION_CHANNEL_ID = "dragsense_overlay_capture_channel"
        private const val NOTIFICATION_ID = 4201
        private const val MAX_CAPTURE_LONG_EDGE = 720
        private const val MIN_FRAME_INTERVAL_MS = 85L   // ~11-12 FPS smooth lightweight cap
        private const val SAMPLE_LOG_INTERVAL_MS = 240L // ~4 local Room samples/sec when tracking

        const val ACTION_START = "com.example.overlay.action.START"
        const val ACTION_TOGGLE_PAUSE = "com.example.overlay.action.TOGGLE_PAUSE"
        const val ACTION_STOP = "com.example.overlay.action.STOP"

        private const val EXTRA_RESULT_CODE = "extra_result_code"
        private const val EXTRA_RESULT_DATA = "extra_result_data"

        private const val COLOR_CYAN = 0xFF00E5FF.toInt()
        private const val COLOR_MINT = 0xFF2EE59D.toInt()
        private const val COLOR_AMBER = 0xFFFFB703.toInt()

        fun startCapture(context: Context, resultCode: Int, data: Intent) {
            val intent = Intent(context, ScreenAnalysisService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_RESULT_CODE, resultCode)
                putExtra(EXTRA_RESULT_DATA, data)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun togglePause(context: Context) {
            val intent = Intent(context, ScreenAnalysisService::class.java).apply {
                action = ACTION_TOGGLE_PAUSE
            }
            context.startService(intent)
        }

        fun stopCapture(context: Context) {
            val intent = Intent(context, ScreenAnalysisService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }
    }
}
