package com.example.core.model

enum class DrillMode(
    val displayName: String,
    val subtitle: String,
    val targetCount: Int
) {
    ONE_TAP_DRAG(
        displayName = "One-Tap Drag",
        subtitle = "Snap upward from chest to head with clean J-curve release",
        targetCount = 12
    ),
    MOVING_TRACK(
        displayName = "Strafe Track",
        subtitle = "Lead strafing enemies and lock head level on the move",
        targetCount = 12
    ),
    FLICK_SNAP(
        displayName = "Close Flick",
        subtitle = "Rapid close-range reaction drags for shotgun & SMG duels",
        targetCount = 15
    ),
    J_CURVE_HEADSHOT(
        displayName = "J-Curve Mastery",
        subtitle = "Right-dip-up rotational drag for heavy recoil head locks",
        targetCount = 10
    )
}

enum class TargetRange(val label: String, val headRadiusFactor: Float) {
    CLOSE("Close", 1.15f),
    MID("Mid", 1.0f),
    LONG("Long", 0.82f)
}

enum class HitZone(val label: String) {
    HEAD("HEADSHOT"),
    NECK("NECK"),
    BODY("BODY"),
    MISS("MISS")
}

enum class CrosshairStyle(val label: String) {
    AURORA_DOT("Aurora Dot"),
    PRECISION_CROSS("Precision Cross"),
    DYNAMIC_RING("Dynamic Ring")
}

data class DragSamplePoint(
    val normX: Float,
    val normY: Float,
    val timeOffsetMs: Long
)

data class DragAttemptRecord(
    val index: Int,
    val hitZone: HitZone,
    val reactionTimeMs: Long,
    val upwardDistancePx: Float,
    val peakVelocityPxPerSec: Float,
    val angleDeviationDeg: Float,
    val overshootRatio: Float,
    val range: TargetRange,
    val path: List<DragSamplePoint>
)

data class TrainingSession(
    val id: String = "",
    val timestampMs: Long = System.currentTimeMillis(),
    val drillMode: DrillMode,
    val generalSensitivityUsed: Int,
    val totalShots: Int,
    val headshots: Int,
    val neckHits: Int,
    val bodyHits: Int,
    val misses: Int,
    val avgReactionMs: Int,
    val avgDragVelocity: Float,
    val avgAngleDeviationDeg: Float,
    val avgOvershootRatio: Float,
    val consistencyScore: Int,
    val durationSeconds: Int,
    val attempts: List<DragAttemptRecord> = emptyList()
) {
    val headshotRatePercent: Int
        get() = if (totalShots == 0) 0 else ((headshots.toFloat() / totalShots) * 100f).toInt()

    val accuracyPercent: Int
        get() = if (totalShots == 0) 0 else (((totalShots - misses).toFloat() / totalShots) * 100f).toInt()
}

data class CalibrationProfile(
    val id: String = "",
    val timestampMs: Long = System.currentTimeMillis(),
    val startingGeneralSens: Int,
    val recommendedGeneralSens: Int,
    val recommendedRedDot: Int,
    val recommendedScope2x: Int,
    val recommendedScope4x: Int,
    val recommendedSniper: Int,
    val avgOvershootRatio: Float,
    val consistencyScore: Int,
    val diagnosisTitle: String,
    val diagnosisSummary: String,
    val applied: Boolean = false
)

data class UserSettings(
    val generalSensitivity: Int = 145,
    val redDotSensitivity: Int = 132,
    val scope2xSensitivity: Int = 118,
    val scope4xSensitivity: Int = 96,
    val sniperSensitivity: Int = 68,
    val fireButtonSizePercent: Int = 54,
    val crosshairStyle: CrosshairStyle = CrosshairStyle.AURORA_DOT,
    val targetSpeedMultiplier: Float = 1.0f,
    val hapticsEnabled: Boolean = true,
    val autoLandscapeTraining: Boolean = true,
    val leftHandedFireButton: Boolean = false,
    val showDragTrailOverlay: Boolean = true
)

data class AggregateAnalytics(
    val totalSessions: Int = 0,
    val overallHeadshotRate: Int = 0,
    val bestHeadshotRate: Int = 0,
    val avgReactionMs: Int = 0,
    val avgConsistencyScore: Int = 0,
    val avgOvershootRatio: Float = 0f,
    val avgAngleDeviationDeg: Float = 0f,
    val currentStreakSessions: Int = 0,
    val headshotTrend: List<Int> = emptyList()
)

data class AiCoachInsight(
    val headline: String,
    val recommendedGeneralSens: Int,
    val sensitivityDeltaLabel: String,
    val dragTechniqueScore: Int,
    val primaryIssue: String,
    val coachingSummary: String,
    val actionableDrills: List<String>
)
