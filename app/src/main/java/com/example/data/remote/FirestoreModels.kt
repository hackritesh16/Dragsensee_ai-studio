package com.example.data.remote

import androidx.annotation.Keep
import com.example.core.model.CalibrationProfile
import com.example.core.model.CrosshairStyle
import com.example.core.model.DragAttemptRecord
import com.example.core.model.DragSamplePoint
import com.example.core.model.DrillMode
import com.example.core.model.HitZone
import com.example.core.model.TargetRange
import com.example.core.model.TrainingSession
import com.example.core.model.UserSettings
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class FirestoreSettingsDto(
    @DocumentId val id: String = "",
    val userId: String = "",
    val generalSensitivity: Long = 145L,
    val redDotSensitivity: Long = 132L,
    val scope2xSensitivity: Long = 118L,
    val scope4xSensitivity: Long = 96L,
    val sniperSensitivity: Long = 68L,
    val fireButtonSizePercent: Long = 54L,
    val crosshairStyle: String = CrosshairStyle.AURORA_DOT.name,
    val targetSpeedMultiplier: Double = 1.0,
    val hapticsEnabled: Boolean = true,
    val autoLandscapeTraining: Boolean = true,
    val leftHandedFireButton: Boolean = false,
    val showDragTrailOverlay: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toDomain(): UserSettings {
        val style = CrosshairStyle.entries.firstOrNull { it.name == crosshairStyle }
            ?: CrosshairStyle.AURORA_DOT
        return UserSettings(
            generalSensitivity = generalSensitivity.toInt().coerceIn(0, 200),
            redDotSensitivity = redDotSensitivity.toInt().coerceIn(0, 200),
            scope2xSensitivity = scope2xSensitivity.toInt().coerceIn(0, 200),
            scope4xSensitivity = scope4xSensitivity.toInt().coerceIn(0, 200),
            sniperSensitivity = sniperSensitivity.toInt().coerceIn(0, 200),
            fireButtonSizePercent = fireButtonSizePercent.toInt().coerceIn(36, 80),
            crosshairStyle = style,
            targetSpeedMultiplier = targetSpeedMultiplier.toFloat().coerceIn(0.5f, 2.0f),
            hapticsEnabled = hapticsEnabled,
            autoLandscapeTraining = autoLandscapeTraining,
            leftHandedFireButton = leftHandedFireButton,
            showDragTrailOverlay = showDragTrailOverlay
        )
    }
}

@Keep
@IgnoreExtraProperties
data class FirestoreSessionDto(
    @DocumentId val id: String = "",
    val userId: String = "",
    val drillMode: String = DrillMode.ONE_TAP_DRAG.name,
    val generalSensitivityUsed: Long = 145L,
    val totalShots: Long = 0L,
    val headshots: Long = 0L,
    val neckHits: Long = 0L,
    val bodyHits: Long = 0L,
    val misses: Long = 0L,
    val avgReactionMs: Long = 0L,
    val avgDragVelocity: Double = 0.0,
    val avgAngleDeviationDeg: Double = 0.0,
    val avgOvershootRatio: Double = 0.0,
    val consistencyScore: Long = 0L,
    val durationSeconds: Long = 0L,
    val clientTimestampMs: Long = 0L,
    val attempts: List<Map<String, Any?>> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toDomain(): TrainingSession {
        val mode = DrillMode.entries.firstOrNull { it.name == drillMode } ?: DrillMode.ONE_TAP_DRAG
        val mappedAttempts = attempts.mapIndexed { idx, map ->
            val rawZone = map["hitZone"] as? String ?: HitZone.BODY.name
            val zone = HitZone.entries.firstOrNull { it.name == rawZone } ?: HitZone.BODY
            val rawRange = map["range"] as? String ?: TargetRange.MID.name
            val range = TargetRange.entries.firstOrNull { it.name == rawRange } ?: TargetRange.MID
            val rawPath = (map["path"] as? List<*>)?.mapNotNull { entry ->
                val pMap = entry as? Map<*, *> ?: return@mapNotNull null
                DragSamplePoint(
                    normX = (pMap["normX"] as? Number)?.toFloat() ?: 0.5f,
                    normY = (pMap["normY"] as? Number)?.toFloat() ?: 0.5f,
                    timeOffsetMs = (pMap["timeOffsetMs"] as? Number)?.toLong() ?: 0L
                )
            } ?: emptyList()

            DragAttemptRecord(
                index = (map["index"] as? Number)?.toInt() ?: (idx + 1),
                hitZone = zone,
                reactionTimeMs = (map["reactionTimeMs"] as? Number)?.toLong() ?: 280L,
                upwardDistancePx = (map["upwardDistancePx"] as? Number)?.toFloat() ?: 120f,
                peakVelocityPxPerSec = (map["peakVelocityPxPerSec"] as? Number)?.toFloat() ?: 900f,
                angleDeviationDeg = (map["angleDeviationDeg"] as? Number)?.toFloat() ?: 5f,
                overshootRatio = (map["overshootRatio"] as? Number)?.toFloat() ?: 0f,
                range = range,
                path = rawPath
            )
        }
        val tsMs = if (clientTimestampMs > 0L) clientTimestampMs
        else (createdAt?.toDate()?.time ?: System.currentTimeMillis())

        return TrainingSession(
            id = id,
            timestampMs = tsMs,
            drillMode = mode,
            generalSensitivityUsed = generalSensitivityUsed.toInt().coerceIn(0, 200),
            totalShots = totalShots.toInt().coerceAtLeast(0),
            headshots = headshots.toInt().coerceAtLeast(0),
            neckHits = neckHits.toInt().coerceAtLeast(0),
            bodyHits = bodyHits.toInt().coerceAtLeast(0),
            misses = misses.toInt().coerceAtLeast(0),
            avgReactionMs = avgReactionMs.toInt().coerceAtLeast(0),
            avgDragVelocity = avgDragVelocity.toFloat(),
            avgAngleDeviationDeg = avgAngleDeviationDeg.toFloat(),
            avgOvershootRatio = avgOvershootRatio.toFloat(),
            consistencyScore = consistencyScore.toInt().coerceIn(0, 100),
            durationSeconds = durationSeconds.toInt().coerceAtLeast(0),
            attempts = mappedAttempts
        )
    }
}

@Keep
@IgnoreExtraProperties
data class FirestoreCalibrationDto(
    @DocumentId val id: String = "",
    val userId: String = "",
    val startingGeneralSens: Long = 145L,
    val recommendedGeneralSens: Long = 145L,
    val recommendedRedDot: Long = 132L,
    val recommendedScope2x: Long = 118L,
    val recommendedScope4x: Long = 96L,
    val recommendedSniper: Long = 68L,
    val avgOvershootRatio: Double = 0.0,
    val consistencyScore: Long = 80L,
    val diagnosisTitle: String = "",
    val diagnosisSummary: String = "",
    val applied: Boolean = false,
    val clientTimestampMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toDomain(): CalibrationProfile {
        val tsMs = if (clientTimestampMs > 0L) clientTimestampMs
        else (createdAt?.toDate()?.time ?: System.currentTimeMillis())
        return CalibrationProfile(
            id = id,
            timestampMs = tsMs,
            startingGeneralSens = startingGeneralSens.toInt().coerceIn(0, 200),
            recommendedGeneralSens = recommendedGeneralSens.toInt().coerceIn(0, 200),
            recommendedRedDot = recommendedRedDot.toInt().coerceIn(0, 200),
            recommendedScope2x = recommendedScope2x.toInt().coerceIn(0, 200),
            recommendedScope4x = recommendedScope4x.toInt().coerceIn(0, 200),
            recommendedSniper = recommendedSniper.toInt().coerceIn(0, 200),
            avgOvershootRatio = avgOvershootRatio.toFloat(),
            consistencyScore = consistencyScore.toInt().coerceIn(0, 100),
            diagnosisTitle = diagnosisTitle.ifBlank { "Calibration Profile" },
            diagnosisSummary = diagnosisSummary,
            applied = applied
        )
    }
}
