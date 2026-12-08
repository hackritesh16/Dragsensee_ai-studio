package com.example.overlay

enum class EditableZoneType(val label: String) {
    FIRE_BUTTON("Fire Button"),
    CROSSHAIR("Crosshair"),
    ENEMY("Enemy & Head")
}

enum class EnemyMovementDirection(val label: String, val shortCode: String) {
    LEFT("Left", "L"),
    RIGHT("Right", "R"),
    STATIONARY("Stationary", "HOLD"),
    UNKNOWN("None", "--")
}

enum class TargetRangeClass(val label: String, val shortCode: String) {
    SHORT("Short", "S"),
    MID("Mid", "M"),
    LONG("Long", "L"),
    UNKNOWN("Unknown", "--")
}

enum class DetectionSource(val label: String) {
    AUTO("Auto"),
    MANUAL_ASSISTED("Manual-Assisted"),
    NONE("None")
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

/**
 * Optional player-supplied manual target anchor used when automatic detection struggles
 * due to cluttered backgrounds or low contrast. Never fabricates an enemy detection.
 */
data class ManualTargetCorrection(
    val enabled: Boolean = false,
    val anchorX: Float = 0.50f,
    val anchorY: Float = 0.48f,
    val searchWidthFraction: Float = 0.14f,
    val searchHeightFraction: Float = 0.34f,
    val updatedAtMs: Long = 0L
)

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
        widthFraction = 0.22f,
        heightFraction = 0.44f,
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
 * Fields stay false / null / UNKNOWN whenever no real visual feature passes threshold—never fabricated.
 */
data class FrameAnalysisResult(
    val timestampMs: Long = 0L,
    val engineName: String = "On-Device Vision v2",
    val processingTimeMs: Float = 0f,
    val detectionSource: DetectionSource = DetectionSource.NONE,

    // Crosshair tracking telemetry
    val crosshairDetected: Boolean = false,
    val detectedCrosshairX: Float? = null,
    val detectedCrosshairY: Float? = null,
    val crosshairContrastScore: Float = 0f,
    val crosshairConfidence: Float = 0f,
    val crosshairDeltaX: Float = 0f,
    val crosshairDeltaY: Float = 0f,
    val crosshairMoveNorm: Float = 0f,

    // Enemy vertical body box & estimated head telemetry
    val enemyDetected: Boolean = false,
    val detectedEnemyLeft: Float? = null,
    val detectedEnemyTop: Float? = null,
    val detectedEnemyRight: Float? = null,
    val detectedEnemyBottom: Float? = null,
    val detectedEnemyX: Float? = null,
    val detectedEnemyY: Float? = null,
    val detectedEnemyWidthNorm: Float? = null,
    val detectedEnemyHeightNorm: Float? = null,
    val detectedHeadX: Float? = null,
    val detectedHeadY: Float? = null,
    val detectedHeadRadiusNorm: Float? = null,
    val enemyConfidence: Float = 0f,
    val movementDirection: EnemyMovementDirection = EnemyMovementDirection.UNKNOWN,
    val enemyVelocityXNormPerSec: Float = 0f,
    val rangeClass: TargetRangeClass = TargetRangeClass.UNKNOWN,

    // Relative crosshair-to-head alignment & overall confidence
    val alignmentErrorX: Float? = null,          // headX - crosshairX (+ = head right of crosshair)
    val alignmentErrorY: Float? = null,          // crosshairY - headY (+ = head above crosshair)
    val alignmentDistanceNorm: Float? = null,
    val headDeltaYNormalized: Float? = null,     // Alias of alignmentErrorY for compatibility
    val trackingConfidence: Float = 0f,

    // Frame-level visible screen motion (never claimed as finger drag speed)
    val visibleMovementScore: Float = 0f,
    val enemyMotionScore: Float = 0f,
    val fireZoneVisualDelta: Float = 0f,
    val manualAnchorActive: Boolean = false,
    val statusNote: String = "Waiting for screen frames"
)

data class LiveOverlayRuntimeSnapshot(
    val status: OverlayServiceStatus = OverlayServiceStatus.IDLE,
    val analysisEnabled: Boolean = false,
    val recordingSamples: Boolean = true,
    val sessionSamplesRecorded: Int = 0,
    val fps: Float = 0f,
    val framesAnalyzed: Long = 0L,
    val captureWidth: Int = 0,
    val captureHeight: Int = 0,
    val manualCorrection: ManualTargetCorrection = ManualTargetCorrection(),
    val lastFrameResult: FrameAnalysisResult = FrameAnalysisResult(),
    val errorMessage: String? = null
)
