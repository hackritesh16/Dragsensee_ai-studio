package com.example.data.repository

import android.content.Context
import com.example.data.local.TrackingDatabase
import com.example.data.local.TrackingSampleDao
import com.example.data.local.TrackingSampleEntity
import com.example.overlay.FrameAnalysisResult
import kotlinx.coroutines.flow.Flow

/**
 * Local-only Repository abstracting Room storage for real-time enemy/crosshair tracking samples.
 */
class TrackingSampleRepository(
    private val dao: TrackingSampleDao
) {
    val recentSamples: Flow<List<TrackingSampleEntity>> = dao.observeRecentSamples(limit = 30)
    val totalSampleCount: Flow<Int> = dao.observeTotalCount()
    val alignedPairCount: Flow<Int> = dao.observeAlignedPairCount()

    private var insertsSincePrune = 0

    suspend fun recordSample(
        sessionId: String,
        generalSensitivity: Int,
        result: FrameAnalysisResult
    ) {
        val entity = TrackingSampleEntity(
            sessionId = sessionId,
            timestampMs = result.timestampMs,
            generalSensitivity = generalSensitivity,
            crosshairDetected = result.crosshairDetected,
            crosshairX = result.detectedCrosshairX,
            crosshairY = result.detectedCrosshairY,
            crosshairConfidence = result.crosshairConfidence,
            crosshairDeltaX = result.crosshairDeltaX,
            crosshairDeltaY = result.crosshairDeltaY,
            enemyDetected = result.enemyDetected,
            enemyCenterX = result.detectedEnemyX,
            enemyCenterY = result.detectedEnemyY,
            enemyWidthNorm = result.detectedEnemyWidthNorm,
            enemyHeightNorm = result.detectedEnemyHeightNorm,
            enemyConfidence = result.enemyConfidence,
            headX = result.detectedHeadX,
            headY = result.detectedHeadY,
            alignmentErrorX = result.alignmentErrorX,
            alignmentErrorY = result.alignmentErrorY,
            alignmentDistanceNorm = result.alignmentDistanceNorm,
            movementDirection = result.movementDirection.name,
            rangeClass = result.rangeClass.name,
            visibleMovementScore = result.visibleMovementScore,
            trackingConfidence = result.trackingConfidence,
            detectionSource = result.detectionSource.name
        )
        dao.insert(entity)
        insertsSincePrune++
        if (insertsSincePrune >= 100) {
            insertsSincePrune = 0
            dao.pruneOldSamples(maxKeep = 2000)
        }
    }

    suspend fun clearAllSamples() {
        dao.clearAll()
    }

    companion object {
        fun fromContext(context: Context): TrackingSampleRepository {
            val db = TrackingDatabase.getInstance(context)
            return TrackingSampleRepository(db.trackingSampleDao())
        }
    }
}
