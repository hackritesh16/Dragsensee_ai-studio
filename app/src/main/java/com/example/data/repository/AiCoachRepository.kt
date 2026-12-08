package com.example.data.repository

import android.util.Log
import com.example.core.model.AggregateAnalytics
import com.example.core.model.AiCoachInsight
import com.example.core.model.TrainingSession
import com.example.core.model.UserSettings
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "AiCoachRepository"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

class AiCoachRepository {

    private val coachSchema = Schema.obj(
        properties = mapOf(
            "headline" to Schema.string(description = "Short punchy diagnosis headline, max 7 words"),
            "recommendedGeneralSens" to Schema.integer(description = "Recommended Free Fire General Sensitivity on a 0-200 scale"),
            "sensitivityDeltaLabel" to Schema.string(description = "Short change indicator like '+6 General' or '-8 General' or 'Hold Steady'"),
            "dragTechniqueScore" to Schema.integer(description = "Drag technique score from 0 to 100"),
            "primaryIssue" to Schema.string(description = "One specific drag mechanic bottleneck identified from telemetry"),
            "coachingSummary" to Schema.string(description = "Concise 2-3 sentence esports aim coaching explanation tailored to Free Fire drag headshots"),
            "actionableDrills" to Schema.array(
                items = Schema.string(),
                description = "Exactly 3 concrete, actionable muscle-memory drills or fire-button adjustments"
            )
        )
    )

    private val coachSystemInstruction = content {
        text(
            "You are DragSense AI, an elite Free Fire competitive aim coach specializing in " +
                "0-200 General Sensitivity tuning, one-tap upward drag curves, J-curve rotational drags, " +
                "and fire-button muscle memory. Analyze real touch telemetry concisely and accurately. " +
                "Never suggest cheating or external macro tools—focus purely on sensitivity, thumb drag speed, " +
                "fire button sizing, and muscle-memory drills."
        )
    }

    private fun buildConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = coachSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildConfig(ThinkingLevel.LOW),
            systemInstruction = coachSystemInstruction
        )
    }

    private val fallbackModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildConfig(ThinkingLevel.MINIMAL),
            systemInstruction = coachSystemInstruction
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(block: suspend (GenerativeModel) -> T): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient failure; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    suspend fun analyzeDragTelemetry(
        session: TrainingSession?,
        analytics: AggregateAnalytics,
        settings: UserSettings
    ): AiCoachInsight {
        val prompt = buildString {
            appendLine("Analyze this Free Fire-style aim training telemetry and return a JSON coaching breakdown:")
            appendLine("Current Settings:")
            appendLine("- General Sensitivity (0-200): ${settings.generalSensitivity}")
            appendLine("- Red Dot: ${settings.redDotSensitivity}, 2x: ${settings.scope2xSensitivity}, 4x: ${settings.scope4xSensitivity}")
            appendLine("- Fire Button Size: ${settings.fireButtonSizePercent}%")
            if (session != null) {
                appendLine("Focus Session (${session.drillMode.displayName}):")
                appendLine("- General Sens Used: ${session.generalSensitivityUsed}")
                appendLine("- Shots: ${session.totalShots}, Headshots: ${session.headshots} (${session.headshotRatePercent}%), Neck: ${session.neckHits}, Body: ${session.bodyHits}, Miss: ${session.misses}")
                appendLine("- Avg Reaction: ${session.avgReactionMs} ms")
                appendLine("- Avg Drag Peak Velocity: ${"%.0f".format(session.avgDragVelocity)} px/s")
                appendLine("- Avg Vertical Angle Deviation: ${"%.1f".format(session.avgAngleDeviationDeg)} deg")
                appendLine("- Avg Overshoot Ratio (+ overshot above head, - undershot below head): ${"%.2f".format(session.avgOvershootRatio)}")
                appendLine("- Consistency Score: ${session.consistencyScore}/100")
            } else {
                appendLine("No single session selected; evaluate overall player profile.")
            }
            appendLine("Lifetime Offline Stats (${analytics.totalSessions} sessions):")
            appendLine("- Overall HS Rate: ${analytics.overallHeadshotRate}%, Best HS Rate: ${analytics.bestHeadshotRate}%")
            appendLine("- Avg Reaction: ${analytics.avgReactionMs} ms, Consistency: ${analytics.avgConsistencyScore}/100")
            appendLine("- Lifetime Avg Overshoot: ${"%.2f".format(analytics.avgOvershootRatio)}, Angle Dev: ${"%.1f".format(analytics.avgAngleDeviationDeg)} deg")
        }

        val jsonString = runWithFallback { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString()
        }

        if (jsonString.isBlank()) {
            throw IllegalStateException("AI Coach returned an empty response.")
        }

        val json = JSONObject(jsonString)
        val drillsArray = json.optJSONArray("actionableDrills")
        val drills = buildList {
            if (drillsArray != null) {
                for (i in 0 until drillsArray.length()) {
                    val item = drillsArray.optString(i)
                    if (item.isNotBlank()) add(item)
                }
            }
        }

        return AiCoachInsight(
            headline = json.optString("headline", "Drag Profile Evaluated"),
            recommendedGeneralSens = json.optInt("recommendedGeneralSens", settings.generalSensitivity).coerceIn(40, 200),
            sensitivityDeltaLabel = json.optString("sensitivityDeltaLabel", "Fine-Tune"),
            dragTechniqueScore = json.optInt("dragTechniqueScore", session?.consistencyScore ?: 75).coerceIn(0, 100),
            primaryIssue = json.optString("primaryIssue", "Refine release timing at head level"),
            coachingSummary = json.optString("coachingSummary", ""),
            actionableDrills = drills.ifEmpty {
                listOf(
                    "Run 2 sets of One-Tap Drag focusing on crisp upward release.",
                    "Keep fire button size steady at ${settings.fireButtonSizePercent}% for consistent thumb anchor."
                )
            }
        )
    }
}
