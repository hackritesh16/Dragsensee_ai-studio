package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Local tracking sample captured from genuine MediaProjection frame analysis.
 * Stored on-device in Room for future sensitivity calibration phases.
 */
@Entity(
    tableName = "tracking_samples",
    indices = [Index(value = ["timestampMs"])]
)
data class TrackingSampleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val sessionId: String,
    val timestampMs: Long,
    val generalSensitivity: Int,
    val crosshairDetected: Boolean,
    val crosshairX: Float?,
    val crosshairY: Float?,
    val crosshairConfidence: Float,
    val crosshairDeltaX: Float,
    val crosshairDeltaY: Float,
    val enemyDetected: Boolean,
    val enemyCenterX: Float?,
    val enemyCenterY: Float?,
    val enemyWidthNorm: Float?,
    val enemyHeightNorm: Float?,
    val enemyConfidence: Float,
    val headX: Float?,
    val headY: Float?,
    val alignmentErrorX: Float?,
    val alignmentErrorY: Float?,
    val alignmentDistanceNorm: Float?,
    val movementDirection: String,
    val rangeClass: String,
    val visibleMovementScore: Float,
    val trackingConfidence: Float,
    val detectionSource: String
)
