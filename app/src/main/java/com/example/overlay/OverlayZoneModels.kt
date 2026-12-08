package com.example.overlay

enum class EditableZoneType(val label: String) {
    FIRE_BUTTON("Fire Button"),
    CROSSHAIR("Crosshair"),
    ENEMY("Enemy & Head")
}

data class CircleZone(
    val centerX: Float,
    val centerY: Float,
    val radiusFraction: Float // Relative to min(screenWidth, screenHeight)
)

data class EnemyDetectionZone(
    val centerX: Float,
    val centerY: Float,
    val widthFraction: Float,
    val heightFraction: Float,
    val headOffsetYFraction: Float, // Relative to enemy box height (-0.48 = top edge, 0 = center)
    val headRadiusFraction: Float   // Relative to min(screenWidth, screenHeight)
) {
    val headCenterY: Float
        get() = (centerY + heightFraction * headOffsetYFraction).coerceIn(0.05f, 0.95f)
}

data class OverlayCalibrationConfig(
    val generalSensitivity: Int = 145,
    val fireButtonZone: CircleZone = CircleZone(
        centerX = 0.86f,
        centerY = 0.76f,
        radiusFraction = 0.095f
    ),
    val crosshairZone: CircleZone = CircleZone(
        centerX = 0.50f,
        centerY = 0.50f,
        radiusFraction = 0.075f
    ),
    val enemyZone: EnemyDetectionZone = EnemyDetectionZone(
        centerX = 0.50f,
        centerY = 0.48f,
        widthFraction = 0.18f,
        heightFraction = 0.42f,
        headOffsetYFraction = -0.34f,
        headRadiusFraction = 0.044f
    ),
    val overlayOpacity: Float = 0.74f,
    val strokeWidthDp: Float = 2.0f,
    val showGuideLines: Boolean = true,
    val showFireZone: Boolean = true,
    val showCrosshairZone: Boolean = true,
    val showEnemyZone: Boolean = true,
    val lastSavedTimestampMs: Long = 0L
)

enum class OverlayServiceStatus(val label: String) {
    IDLE("Idle"),
    RUNNING("Analyzing"),
    PAUSED("Paused"),
    ERROR("Error")
}

/**
 * Real pixel-level analysis snapshot computed exclusively from captured MediaProjection frames.
 * Fields stay false / null whenever no real visual feature passes threshold—never fabricated.
 */
data class FrameAnalysisResult(
    val timestampMs: Long = 0L,
    val crosshairDetected: Boolean = false,
    val detectedCrosshairX: Float? = null,
    val detectedCrosshairY: Float? = null,
    val crosshairContrastScore: Float = 0f,
    val enemyDetected: Boolean = false,
    val detectedEnemyX: Float? = null,
    val detectedEnemyY: Float? = null,
    val detectedHeadX: Float? = null,
    val detectedHeadY: Float? = null,
    val visibleMovementScore: Float = 0f,
    val enemyMotionScore: Float = 0f,
    val fireZoneVisualDelta: Float = 0f,
    val headDeltaYNormalized: Float? = null,
    val statusNote: String = "Waiting for screen frames"
)

data class LiveOverlayRuntimeSnapshot(
    val status: OverlayServiceStatus = OverlayServiceStatus.IDLE,
    val analysisEnabled: Boolean = false,
    val fps: Float = 0f,
    val framesAnalyzed: Long = 0L,
    val captureWidth: Int = 0,
    val captureHeight: Int = 0,
    val lastFrameResult: FrameAnalysisResult = FrameAnalysisResult(),
    val errorMessage: String? = null
)
