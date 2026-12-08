package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.core.firebase.OperationType
import com.example.core.firebase.handleFirestoreError
import com.example.core.model.AggregateAnalytics
import com.example.core.model.CalibrationProfile
import com.example.core.model.TrainingSession
import com.example.core.model.UserSettings
import com.example.data.remote.FirestoreCalibrationDto
import com.example.data.remote.FirestoreSessionDto
import com.example.data.remote.FirestoreSettingsDto
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlin.math.abs
import kotlin.math.roundToInt

class FirestoreDragSenseRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    // Convenience constructor resolving the provisioned named database ID from resources.
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(expectedUserId: String? = null): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
        if (expectedUserId != null && uid != expectedUserId) {
            throw IllegalStateException("Signed-in user changed; refusing cross-user operation.")
        }
        return uid
    }

    fun observeSessions(userId: String): Flow<List<TrainingSession>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$userId/sessions"
        emitAll(
            db.collection("users")
                .document(userId)
                .collection("sessions")
                .orderBy("clientTimestampMs", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        FirestoreSessionDto::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).map { it.toDomain() }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeCalibrations(userId: String): Flow<List<CalibrationProfile>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$userId/calibrations"
        emitAll(
            db.collection("users")
                .document(userId)
                .collection("calibrations")
                .orderBy("clientTimestampMs", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        FirestoreCalibrationDto::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).map { it.toDomain() }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeSettings(userId: String): Flow<UserSettings> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$userId/settings/$SETTINGS_DOC_ID"
        emitAll(
            db.collection("users")
                .document(userId)
                .collection("settings")
                .document(SETTINGS_DOC_ID)
                .snapshots()
                .map { snapshot ->
                    if (!snapshot.exists()) {
                        UserSettings()
                    } else {
                        snapshot.toObject(
                            FirestoreSettingsDto::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )?.toDomain() ?: UserSettings()
                    }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun saveTrainingSession(userId: String, session: TrainingSession): Result<String> {
        var docPath = "users/$userId/sessions"
        return try {
            val uid = requireUserId(userId)
            val docRef = db.collection("users").document(uid).collection("sessions").document()
            docPath = docRef.path

            val boundedAttempts = session.attempts.take(24).map { attempt ->
                mapOf(
                    "index" to attempt.index,
                    "hitZone" to attempt.hitZone.name,
                    "reactionTimeMs" to attempt.reactionTimeMs.coerceIn(0L, 15000L),
                    "upwardDistancePx" to attempt.upwardDistancePx.toDouble(),
                    "peakVelocityPxPerSec" to attempt.peakVelocityPxPerSec.toDouble(),
                    "angleDeviationDeg" to attempt.angleDeviationDeg.toDouble(),
                    "overshootRatio" to attempt.overshootRatio.toDouble().coerceIn(-5.0, 5.0),
                    "range" to attempt.range.name,
                    "path" to attempt.path.take(28).map { pt ->
                        mapOf(
                            "normX" to pt.normX.toDouble(),
                            "normY" to pt.normY.toDouble(),
                            "timeOffsetMs" to pt.timeOffsetMs
                        )
                    }
                )
            }

            val payload = mapOf<String, Any>(
                "userId" to uid,
                "drillMode" to session.drillMode.name,
                "generalSensitivityUsed" to session.generalSensitivityUsed.coerceIn(0, 200),
                "totalShots" to session.totalShots.coerceIn(1, 50),
                "headshots" to session.headshots.coerceIn(0, 50),
                "neckHits" to session.neckHits.coerceIn(0, 50),
                "bodyHits" to session.bodyHits.coerceIn(0, 50),
                "misses" to session.misses.coerceIn(0, 50),
                "avgReactionMs" to session.avgReactionMs.coerceIn(0, 15000),
                "avgDragVelocity" to session.avgDragVelocity.toDouble().coerceIn(0.0, 50000.0),
                "avgAngleDeviationDeg" to session.avgAngleDeviationDeg.toDouble().coerceIn(0.0, 90.0),
                "avgOvershootRatio" to session.avgOvershootRatio.toDouble().coerceIn(-5.0, 5.0),
                "consistencyScore" to session.consistencyScore.coerceIn(0, 100),
                "durationSeconds" to session.durationSeconds.coerceIn(0, 3600),
                "clientTimestampMs" to session.timestampMs.coerceAtLeast(0L),
                "attempts" to boundedAttempts,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteTrainingSession(userId: String, sessionId: String): Result<Unit> {
        val docPath = "users/$userId/sessions/$sessionId"
        return try {
            val uid = requireUserId(userId)
            require(sessionId.isNotBlank()) { "Session ID must not be blank" }
            db.collection("users").document(uid)
                .collection("sessions").document(sessionId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveCalibration(
        userId: String,
        profile: CalibrationProfile,
        applyNow: Boolean,
        currentSettings: UserSettings
    ): Result<String> {
        var docPath = "users/$userId/calibrations"
        return try {
            val uid = requireUserId(userId)
            val colRef = db.collection("users").document(uid).collection("calibrations")
            val docRef = colRef.document()
            docPath = docRef.path

            val safeTitle = profile.diagnosisTitle.trim().ifBlank { "Calibration Profile" }.take(80)
            val safeSummary = profile.diagnosisSummary.trim().ifBlank { "Sensitivity matrix calibrated." }.take(400)

            val payload = mapOf<String, Any>(
                "userId" to uid,
                "startingGeneralSens" to profile.startingGeneralSens.coerceIn(0, 200),
                "recommendedGeneralSens" to profile.recommendedGeneralSens.coerceIn(0, 200),
                "recommendedRedDot" to profile.recommendedRedDot.coerceIn(0, 200),
                "recommendedScope2x" to profile.recommendedScope2x.coerceIn(0, 200),
                "recommendedScope4x" to profile.recommendedScope4x.coerceIn(0, 200),
                "recommendedSniper" to profile.recommendedSniper.coerceIn(0, 200),
                "avgOvershootRatio" to profile.avgOvershootRatio.toDouble().coerceIn(-5.0, 5.0),
                "consistencyScore" to profile.consistencyScore.coerceIn(0, 100),
                "diagnosisTitle" to safeTitle,
                "diagnosisSummary" to safeSummary,
                "applied" to applyNow,
                "clientTimestampMs" to profile.timestampMs.coerceAtLeast(0L),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()

            if (applyNow) {
                markOnlyApplied(uid, docRef.id)
                saveSettings(
                    uid,
                    currentSettings.copy(
                        generalSensitivity = profile.recommendedGeneralSens.coerceIn(0, 200),
                        redDotSensitivity = profile.recommendedRedDot.coerceIn(0, 200),
                        scope2xSensitivity = profile.recommendedScope2x.coerceIn(0, 200),
                        scope4xSensitivity = profile.recommendedScope4x.coerceIn(0, 200),
                        sniperSensitivity = profile.recommendedSniper.coerceIn(0, 200)
                    )
                )
            }
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun applyCalibrationProfile(
        userId: String,
        profile: CalibrationProfile,
        currentSettings: UserSettings
    ): Result<Unit> {
        val docPath = "users/$userId/calibrations/${profile.id}"
        return try {
            val uid = requireUserId(userId)
            if (profile.id.isNotBlank()) {
                markOnlyApplied(uid, profile.id)
            }
            saveSettings(
                uid,
                currentSettings.copy(
                    generalSensitivity = profile.recommendedGeneralSens.coerceIn(0, 200),
                    redDotSensitivity = profile.recommendedRedDot.coerceIn(0, 200),
                    scope2xSensitivity = profile.recommendedScope2x.coerceIn(0, 200),
                    scope4xSensitivity = profile.recommendedScope4x.coerceIn(0, 200),
                    sniperSensitivity = profile.recommendedSniper.coerceIn(0, 200)
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    private suspend fun markOnlyApplied(uid: String, activeDocId: String) {
        val snapshot = db.collection("users").document(uid).collection("calibrations").get().await()
        val batch = db.batch()
        var hasUpdates = false
        for (doc in snapshot.documents) {
            val shouldBeApplied = doc.id == activeDocId
            val currentApplied = doc.getBoolean("applied") ?: false
            if (currentApplied != shouldBeApplied) {
                batch.update(
                    doc.reference,
                    mapOf(
                        "applied" to shouldBeApplied,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                hasUpdates = true
            }
        }
        if (hasUpdates) {
            batch.commit().await()
        }
    }

    suspend fun deleteCalibration(userId: String, calibrationId: String): Result<Unit> {
        val docPath = "users/$userId/calibrations/$calibrationId"
        return try {
            val uid = requireUserId(userId)
            require(calibrationId.isNotBlank()) { "Calibration ID must not be blank" }
            db.collection("users").document(uid)
                .collection("calibrations").document(calibrationId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveSettings(userId: String, settings: UserSettings): Result<Unit> {
        val docPath = "users/$userId/settings/$SETTINGS_DOC_ID"
        return try {
            val uid = requireUserId(userId)
            val docRef = db.collection("users").document(uid)
                .collection("settings").document(SETTINGS_DOC_ID)

            val mutableFields = mapOf<String, Any>(
                "generalSensitivity" to settings.generalSensitivity.coerceIn(0, 200),
                "redDotSensitivity" to settings.redDotSensitivity.coerceIn(0, 200),
                "scope2xSensitivity" to settings.scope2xSensitivity.coerceIn(0, 200),
                "scope4xSensitivity" to settings.scope4xSensitivity.coerceIn(0, 200),
                "sniperSensitivity" to settings.sniperSensitivity.coerceIn(0, 200),
                "fireButtonSizePercent" to settings.fireButtonSizePercent.coerceIn(36, 80),
                "crosshairStyle" to settings.crosshairStyle.name,
                "targetSpeedMultiplier" to settings.targetSpeedMultiplier.toDouble().coerceIn(0.5, 2.0),
                "hapticsEnabled" to settings.hapticsEnabled,
                "autoLandscapeTraining" to settings.autoLandscapeTraining,
                "leftHandedFireButton" to settings.leftHandedFireButton,
                "showDragTrailOverlay" to settings.showDragTrailOverlay,
                "updatedAt" to FieldValue.serverTimestamp()
            )

            // Check existence so updates preserve immutable createdAt & userId while initial creates populate full schema.
            val existing = docRef.get().await()
            if (existing.exists()) {
                docRef.update(mutableFields).await()
            } else {
                val createPayload = mutableFields + mapOf(
                    "userId" to uid,
                    "createdAt" to FieldValue.serverTimestamp()
                )
                docRef.set(createPayload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun clearAllUserHistory(userId: String): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId(userId)
            val sessionsSnap = db.collection("users").document(uid).collection("sessions").get().await()
            val calsSnap = db.collection("users").document(uid).collection("calibrations").get().await()
            val batch = db.batch()
            sessionsSnap.documents.forEach { batch.delete(it.reference) }
            calsSnap.documents.forEach { batch.delete(it.reference) }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    fun computeAggregateAnalytics(sessionList: List<TrainingSession>): AggregateAnalytics {
        if (sessionList.isEmpty()) return AggregateAnalytics()
        val totalShots = sessionList.sumOf { it.totalShots }.coerceAtLeast(1)
        val totalHeads = sessionList.sumOf { it.headshots }
        val overallHs = ((totalHeads.toFloat() / totalShots) * 100f).roundToInt()
        val bestHs = sessionList.maxOf { it.headshotRatePercent }
        val avgReaction = sessionList.map { it.avgReactionMs }.average().roundToInt()
        val avgConsistency = sessionList.map { it.consistencyScore }.average().roundToInt()
        val avgOvershoot = sessionList.map { it.avgOvershootRatio }.average().toFloat()
        val avgAngle = sessionList.map { it.avgAngleDeviationDeg }.average().toFloat()
        val trend = sessionList.take(10).reversed().map { it.headshotRatePercent }

        return AggregateAnalytics(
            totalSessions = sessionList.size,
            overallHeadshotRate = overallHs,
            bestHeadshotRate = bestHs,
            avgReactionMs = avgReaction,
            avgConsistencyScore = avgConsistency,
            avgOvershootRatio = avgOvershoot,
            avgAngleDeviationDeg = avgAngle,
            currentStreakSessions = sessionList.size.coerceAtMost(99),
            headshotTrend = trend
        )
    }

    fun computeCalibrationFromSwipes(
        startingGeneralSens: Int,
        overshootRatios: List<Float>,
        angleDeviations: List<Float>
    ): CalibrationProfile {
        if (overshootRatios.isEmpty()) {
            return CalibrationProfile(
                startingGeneralSens = startingGeneralSens,
                recommendedGeneralSens = startingGeneralSens,
                recommendedRedDot = (startingGeneralSens * 0.91f).roundToInt().coerceIn(40, 200),
                recommendedScope2x = (startingGeneralSens * 0.81f).roundToInt().coerceIn(35, 200),
                recommendedScope4x = (startingGeneralSens * 0.66f).roundToInt().coerceIn(30, 190),
                recommendedSniper = (startingGeneralSens * 0.46f).roundToInt().coerceIn(20, 160),
                avgOvershootRatio = 0f,
                consistencyScore = 80,
                diagnosisTitle = "Baseline Recorded",
                diagnosisSummary = "Perform calibration swipes to measure natural thumb gain."
            )
        }

        val avgOvershoot = overshootRatios.average().toFloat()
        val meanAbsError = overshootRatios.map { abs(it) }.average().toFloat()
        val avgAngle = angleDeviations.ifEmpty { listOf(0f) }.average().toFloat()

        val adjustmentFactor = (1f - (avgOvershoot * 0.55f)).coerceIn(0.68f, 1.38f)
        val recommendedGeneral = (startingGeneralSens * adjustmentFactor).roundToInt().coerceIn(55, 200)
        val recommendedRedDot = (recommendedGeneral * 0.92f).roundToInt().coerceIn(45, 200)
        val recommended2x = (recommendedGeneral * 0.82f).roundToInt().coerceIn(40, 200)
        val recommended4x = (recommendedGeneral * 0.68f).roundToInt().coerceIn(30, 195)
        val recommendedSniper = (recommendedGeneral * 0.47f).roundToInt().coerceIn(20, 160)

        val variance = overshootRatios.map { (it - avgOvershoot) * (it - avgOvershoot) }.average().toFloat()
        val consistency = (100f - (variance * 180f) - (avgAngle * 0.9f) - (meanAbsError * 35f))
            .roundToInt()
            .coerceIn(28, 99)

        val (title, summary) = when {
            avgOvershoot > 0.14f -> "Overshooting Headbox" to
                "Your drag consistently flies past the target crown. Lowering General from $startingGeneralSens to $recommendedGeneral stabilizes head lock."
            avgOvershoot < -0.14f -> "Undershooting Chest-Lock" to
                "Your natural thumb lift stalls around the collar. Boosting General from $startingGeneralSens to $recommendedGeneral helps snap onto the head."
            else -> "Dialed-In Head Lock" to
                "Your swipe speed matches headbox height well. Fine-tuning to $recommendedGeneral sharpens mid-to-long range micro-adjustments."
        }

        return CalibrationProfile(
            startingGeneralSens = startingGeneralSens,
            recommendedGeneralSens = recommendedGeneral,
            recommendedRedDot = recommendedRedDot,
            recommendedScope2x = recommended2x,
            recommendedScope4x = recommended4x,
            recommendedSniper = recommendedSniper,
            avgOvershootRatio = avgOvershoot,
            consistencyScore = consistency,
            diagnosisTitle = title,
            diagnosisSummary = summary
        )
    }

    companion object {
        const val SETTINGS_DOC_ID = "profile"
    }
}
