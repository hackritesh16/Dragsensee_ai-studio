package com.example.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.model.CrosshairStyle
import com.example.core.model.DragAttemptRecord
import com.example.core.model.DragSamplePoint
import com.example.core.model.DrillMode
import com.example.core.model.HitZone
import com.example.core.model.TargetRange
import com.example.core.model.TrainingSession
import com.example.core.model.UserSettings
import com.example.ui.components.AuroraGlassCard
import com.example.ui.components.AuroraGlowButton
import com.example.ui.components.TagPill
import com.example.ui.theme.AuroraCyan
import com.example.ui.theme.AuroraIndigo
import com.example.ui.theme.AuroraTeal
import com.example.ui.theme.DeepSpaceSurface
import com.example.ui.theme.GlassSurface
import com.example.ui.theme.HeadshotCrimson
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.MissSlate
import com.example.ui.theme.NeckAmber
import com.example.ui.theme.OptimalMint
import com.example.ui.theme.VoidObsidian
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

private data class TargetSpawnState(
    val anchorXFraction: Float,
    val anchorYFraction: Float,
    val range: TargetRange,
    val strafeAmplitudeFraction: Float,
    val strafeSpeedRadPerSec: Float,
    val spawnTimeMs: Long
)

private data class ShotFeedbackBanner(
    val hitZone: HitZone,
    val damageText: String,
    val overshootText: String,
    val impactPos: Offset,
    val createdAtMs: Long
)

@Composable
fun TrainingScreen(
    drillMode: DrillMode,
    settings: UserSettings,
    onSelectDrillMode: (DrillMode) -> Unit,
    onSessionCompleted: (TrainingSession) -> Unit,
    onOpenDragAnalysis: () -> Unit,
    onExit: () -> Unit
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current

    var forceLandscape by remember(settings.autoLandscapeTraining) {
        mutableStateOf(settings.autoLandscapeTraining)
    }

    // Lock to landscape for Free Fire-style training mode, restore cleanly when leaving.
    DisposableEffect(activity, forceLandscape) {
        if (activity != null && forceLandscape) {
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else if (activity != null) {
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
        onDispose {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    // Session state
    var sessionStartMs by remember(drillMode) { mutableLongStateOf(System.currentTimeMillis()) }
    var currentShotIndex by remember(drillMode) { mutableIntStateOf(0) }
    var completedSession by remember(drillMode) { mutableStateOf<TrainingSession?>(null) }
    val recordedAttempts = remember(drillMode) { mutableStateListOf<DragAttemptRecord>() }

    // Target and crosshair physics state
    var targetState by remember(drillMode) {
        mutableStateOf(generateTarget(drillMode, 0))
    }
    var strafeClockSec by remember { mutableFloatStateOf(0f) }
    var crosshairNormX by remember(drillMode) { mutableFloatStateOf(0.50f) }
    var crosshairNormY by remember(drillMode) { mutableFloatStateOf(0.56f) }
    var isDraggingFire by remember { mutableStateOf(false) }
    var feedbackBanner by remember { mutableStateOf<ShotFeedbackBanner?>(null) }

    // Active drag trail in fire-button local space & arena space
    val activeDragScreenPoints = remember { mutableStateListOf<Offset>() }
    val activeDragNormalized = remember { mutableStateListOf<DragSamplePoint>() }
    var dragStartTimestampMs by remember { mutableLongStateOf(0L) }
    var dragOriginOffset by remember { mutableStateOf(Offset.Zero) }
    var peakVelocityPxPerSec by remember { mutableFloatStateOf(0f) }
    var lastDragSampleTimeMs by remember { mutableLongStateOf(0L) }

    // Reset crosshair near chest anchor whenever a new target spawns
    LaunchedEffect(targetState) {
        crosshairNormX = (targetState.anchorXFraction + Random.nextFloat() * 0.04f - 0.02f).coerceIn(0.22f, 0.78f)
        crosshairNormY = (targetState.anchorYFraction + 0.12f).coerceIn(0.32f, 0.78f)
    }

    // 60fps animation tick for strafing targets and expiring impact badges
    LaunchedEffect(completedSession, drillMode, settings.targetSpeedMultiplier) {
        while (completedSession == null) {
            delay(16L)
            strafeClockSec += 0.016f * settings.targetSpeedMultiplier
            val currentFeedback = feedbackBanner
            if (currentFeedback != null && System.currentTimeMillis() - currentFeedback.createdAtMs > 950L) {
                feedbackBanner = null
            }
        }
    }

    fun restartDrill(newMode: DrillMode = drillMode) {
        if (newMode != drillMode) {
            onSelectDrillMode(newMode)
        }
        recordedAttempts.clear()
        currentShotIndex = 0
        completedSession = null
        sessionStartMs = System.currentTimeMillis()
        feedbackBanner = null
        activeDragScreenPoints.clear()
        activeDragNormalized.clear()
        targetState = generateTarget(newMode, 0)
    }

    val liveHeadshots = recordedAttempts.count { it.hitZone == HitZone.HEAD }
    val liveHsPercent = if (recordedAttempts.isEmpty()) 0
        else ((liveHeadshots.toFloat() / recordedAttempts.size) * 100f).roundToInt()

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF040812),
                        Color(0xFF071326),
                        Color(0xFF050A14)
                    )
                )
            )
    ) {
        val arenaWidthPx = with(density) { maxWidth.toPx().coerceAtLeast(1f) }
        val arenaHeightPx = with(density) { maxHeight.toPx().coerceAtLeast(1f) }

        val currentTargetXFraction = (
            targetState.anchorXFraction +
                sin(strafeClockSec * targetState.strafeSpeedRadPerSec) * targetState.strafeAmplitudeFraction
            ).coerceIn(0.18f, 0.82f)
        val currentTargetYFraction = targetState.anchorYFraction

        val headCenter = Offset(
            x = currentTargetXFraction * arenaWidthPx,
            y = currentTargetYFraction * arenaHeightPx
        )
        val headRadiusPx = (minOf(arenaWidthPx, arenaHeightPx) * 0.052f * targetState.range.headRadiusFactor)
            .coerceIn(22f, 44f)
        val neckCenter = Offset(headCenter.x, headCenter.y + headRadiusPx * 1.42f)
        val chestCenter = Offset(headCenter.x, headCenter.y + headRadiusPx * 3.15f)

        val crosshairPx = Offset(
            x = (crosshairNormX * arenaWidthPx).coerceIn(24f, arenaWidthPx - 24f),
            y = (crosshairNormY * arenaHeightPx).coerceIn(24f, arenaHeightPx - 24f)
        )

        // Sensitivity multiplier directly coupled to 0..200 General Sensitivity
        val sensitivityGain = (0.45f + (settings.generalSensitivity / 100f) * 0.95f)

        // Arena Canvas + Free Look Pan Layer
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(completedSession, sensitivityGain) {
                    if (completedSession != null) return@pointerInput
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        val dxNorm = (dragAmount.x / arenaWidthPx) * sensitivityGain * 0.85f
                        val dyNorm = (dragAmount.y / arenaHeightPx) * sensitivityGain * 0.85f
                        crosshairNormX = (crosshairNormX + dxNorm).coerceIn(0.08f, 0.92f)
                        crosshairNormY = (crosshairNormY + dyNorm).coerceIn(0.10f, 0.88f)
                    }
                }
        ) {
            // Subtle tactical perspective horizon & grid
            val horizonY = size.height * 0.62f
            drawLine(
                brush = Brush.horizontalGradient(
                    colors = listOf(Color.Transparent, AuroraCyan.copy(alpha = 0.28f), Color.Transparent)
                ),
                start = Offset(0f, horizonY),
                end = Offset(size.width, horizonY),
                strokeWidth = 1.5.dp.toPx()
            )
            for (i in 1..6) {
                val x = size.width * (i / 7f)
                drawLine(
                    color = AuroraCyan.copy(alpha = 0.06f),
                    start = Offset(x, size.height * 0.12f),
                    end = Offset(x, size.height * 0.88f),
                    strokeWidth = 1.dp.toPx()
                )
            }
            for (j in 1..4) {
                val y = size.height * (j / 5f)
                drawLine(
                    color = AuroraIndigo.copy(alpha = 0.07f),
                    start = Offset(size.width * 0.05f, y),
                    end = Offset(size.width * 0.95f, y),
                    strokeWidth = 1.dp.toPx()
                )
            }

            // Target ambient glow behind humanoid silhouette
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        AuroraCyan.copy(alpha = 0.16f),
                        Color.Transparent
                    ),
                    center = Offset(headCenter.x, headCenter.y + headRadiusPx * 1.8f),
                    radius = headRadiusPx * 5.2f
                ),
                radius = headRadiusPx * 5.2f,
                center = Offset(headCenter.x, headCenter.y + headRadiusPx * 1.8f)
            )

            // Torso / Chest silhouette
            val torsoWidth = headRadiusPx * 3.1f
            val torsoHeight = headRadiusPx * 3.6f
            drawRoundRect(
                color = GlassSurface.copy(alpha = 0.82f),
                topLeft = Offset(chestCenter.x - torsoWidth / 2f, neckCenter.y + headRadiusPx * 0.35f),
                size = Size(torsoWidth, torsoHeight),
                cornerRadius = CornerRadius(headRadiusPx * 0.8f, headRadiusPx * 0.8f)
            )
            drawRoundRect(
                color = AuroraCyan.copy(alpha = 0.42f),
                topLeft = Offset(chestCenter.x - torsoWidth / 2f, neckCenter.y + headRadiusPx * 0.35f),
                size = Size(torsoWidth, torsoHeight),
                cornerRadius = CornerRadius(headRadiusPx * 0.8f, headRadiusPx * 0.8f),
                style = Stroke(width = 1.5.dp.toPx())
            )

            // Neck collar marker
            drawCircle(
                color = NeckAmber.copy(alpha = 0.25f),
                radius = headRadiusPx * 0.62f,
                center = neckCenter
            )

            // Headshot zone sphere
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        HeadshotCrimson.copy(alpha = 0.48f),
                        AuroraCyan.copy(alpha = 0.18f)
                    ),
                    center = headCenter,
                    radius = headRadiusPx
                ),
                radius = headRadiusPx,
                center = headCenter
            )
            drawCircle(
                color = HeadshotCrimson.copy(alpha = 0.92f),
                radius = headRadiusPx,
                center = headCenter,
                style = Stroke(width = 2.dp.toPx())
            )
            // Center crown bullseye dot
            drawCircle(
                color = Color.White,
                radius = 3.dp.toPx(),
                center = headCenter
            )

            // Ideal upward guide vector for J-Curve or One-Tap coaching cue
            if (settings.showDragTrailOverlay && !isDraggingFire) {
                drawLine(
                    color = AuroraTeal.copy(alpha = 0.22f),
                    start = crosshairPx,
                    end = headCenter,
                    strokeWidth = 1.5.dp.toPx()
                )
            }

            // Live Drag Trail Overlay
            if (settings.showDragTrailOverlay && activeDragScreenPoints.size > 1) {
                val path = Path().apply {
                    moveTo(activeDragScreenPoints.first().x, activeDragScreenPoints.first().y)
                    for (idx in 1 until activeDragScreenPoints.size) {
                        lineTo(activeDragScreenPoints[idx].x, activeDragScreenPoints[idx].y)
                    }
                }
                drawPath(
                    path = path,
                    brush = Brush.linearGradient(
                        colors = listOf(AuroraIndigo, AuroraCyan, AuroraTeal)
                    ),
                    style = Stroke(
                        width = 4.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )
            }

            // Impact Feedback Shockwave
            feedbackBanner?.let { banner ->
                val ringColor = when (banner.hitZone) {
                    HitZone.HEAD -> HeadshotCrimson
                    HitZone.NECK -> NeckAmber
                    HitZone.BODY -> AuroraCyan
                    HitZone.MISS -> MissSlate
                }
                drawCircle(
                    color = ringColor.copy(alpha = 0.35f),
                    radius = headRadiusPx * 1.45f,
                    center = banner.impactPos,
                    style = Stroke(width = 3.dp.toPx())
                )
                drawCircle(
                    color = ringColor,
                    radius = 5.dp.toPx(),
                    center = banner.impactPos
                )
            }

            // Crosshair Reticle
            val lockedOnHead = hypot(
                (crosshairPx.x - headCenter.x).toDouble(),
                (crosshairPx.y - headCenter.y).toDouble()
            ) <= headRadiusPx * 1.25f
            val reticleColor = if (lockedOnHead) HeadshotCrimson else AuroraCyan

            when (settings.crosshairStyle) {
                CrosshairStyle.AURORA_DOT -> {
                    drawCircle(
                        color = reticleColor.copy(alpha = 0.25f),
                        radius = 16.dp.toPx(),
                        center = crosshairPx,
                        style = Stroke(width = 1.5.dp.toPx())
                    )
                    drawCircle(
                        color = reticleColor,
                        radius = 4.dp.toPx(),
                        center = crosshairPx
                    )
                }

                CrosshairStyle.PRECISION_CROSS -> {
                    val gap = 6.dp.toPx()
                    val arm = 16.dp.toPx()
                    val stroke = 2.dp.toPx()
                    drawLine(reticleColor, Offset(crosshairPx.x - arm, crosshairPx.y), Offset(crosshairPx.x - gap, crosshairPx.y), stroke, StrokeCap.Round)
                    drawLine(reticleColor, Offset(crosshairPx.x + gap, crosshairPx.y), Offset(crosshairPx.x + arm, crosshairPx.y), stroke, StrokeCap.Round)
                    drawLine(reticleColor, Offset(crosshairPx.x, crosshairPx.y - arm), Offset(crosshairPx.x, crosshairPx.y - gap), stroke, StrokeCap.Round)
                    drawLine(reticleColor, Offset(crosshairPx.x, crosshairPx.y + gap), Offset(crosshairPx.x, crosshairPx.y + arm), stroke, StrokeCap.Round)
                    drawCircle(Color.White, 2.dp.toPx(), crosshairPx)
                }

                CrosshairStyle.DYNAMIC_RING -> {
                    val ringRadius = if (isDraggingFire) 22.dp.toPx() else 14.dp.toPx()
                    drawCircle(
                        color = reticleColor,
                        radius = ringRadius,
                        center = crosshairPx,
                        style = Stroke(width = 2.dp.toPx())
                    )
                    drawCircle(
                        color = Color.White,
                        radius = 3.dp.toPx(),
                        center = crosshairPx
                    )
                }
            }
        }

        // Floating Damage & Overshoot Indicator
        feedbackBanner?.let { banner ->
            val badgeColor = when (banner.hitZone) {
                HitZone.HEAD -> HeadshotCrimson
                HitZone.NECK -> NeckAmber
                HitZone.BODY -> AuroraCyan
                HitZone.MISS -> InkSecondary
            }
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .safeDrawingPadding()
                    .padding(top = 62.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(VoidObsidian.copy(alpha = 0.84f))
                    .border(1.dp, badgeColor.copy(alpha = 0.65f), RoundedCornerShape(14.dp))
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = banner.damageText,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = badgeColor
                )
                Text(
                    text = banner.overshootText,
                    style = MaterialTheme.typography.labelSmall,
                    color = InkSecondary
                )
            }
        }

        // Top Compact Tactical HUD Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .safeDrawingPadding()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = GlassSurface.copy(alpha = 0.85f),
                    border = BorderStroke(1.dp, AuroraCyan.copy(alpha = 0.35f)),
                    modifier = Modifier.size(44.dp)
                ) {
                    IconButton(
                        onClick = onExit,
                        modifier = Modifier.testTag("training_exit_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                            tint = InkPrimary
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(GlassSurface.copy(alpha = 0.80f))
                        .border(1.dp, AuroraCyan.copy(alpha = 0.32f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = "${drillMode.displayName}  •  ${targetState.range.label}",
                        style = MaterialTheme.typography.labelLarge,
                        color = InkPrimary
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TagPill(
                    text = "SHOT ${minOf(currentShotIndex + 1, drillMode.targetCount)}/${drillMode.targetCount}",
                    color = AuroraCyan
                )
                TagPill(
                    text = "HS $liveHsPercent%",
                    color = if (liveHsPercent >= 60) OptimalMint else HeadshotCrimson
                )
                TagPill(
                    text = "GEN ${settings.generalSensitivity}",
                    color = AuroraTeal
                )
                Surface(
                    shape = CircleShape,
                    color = GlassSurface.copy(alpha = 0.85f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
                    modifier = Modifier.size(42.dp)
                ) {
                    IconButton(
                        onClick = { forceLandscape = !forceLandscape },
                        modifier = Modifier.testTag("training_rotate_toggle")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ScreenRotation,
                            contentDescription = "Toggle orientation lock",
                            tint = if (forceLandscape) AuroraCyan else InkSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        // Bottom Left Coach Hint Pill
        if (completedSession == null) {
            Box(
                modifier = Modifier
                    .align(if (settings.leftHandedFireButton) Alignment.BottomEnd else Alignment.BottomStart)
                    .safeDrawingPadding()
                    .padding(16.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(VoidObsidian.copy(alpha = 0.72f))
                    .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(14.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Text(
                    text = "Drag UP from Fire Button to snap onto the crimson headbox",
                    style = MaterialTheme.typography.labelSmall,
                    color = InkSecondary
                )
            }
        }

        // Authentic Free Fire Drag-to-Headshot Fire Button
        if (completedSession == null) {
            val fireButtonDiameter = (66f + (settings.fireButtonSizePercent - 36) * 0.85f).dp
            val fireAlignment = if (settings.leftHandedFireButton) Alignment.BottomStart else Alignment.BottomEnd

            Box(
                modifier = Modifier
                    .align(fireAlignment)
                    .safeDrawingPadding()
                    .padding(horizontal = 28.dp, vertical = 22.dp)
                    .size(fireButtonDiameter + 56.dp),
                contentAlignment = Alignment.Center
            ) {
                // Generous drag capture pad around the Fire Button
                Box(
                    modifier = Modifier
                        .size(fireButtonDiameter)
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                colors = if (isDraggingFire) {
                                    listOf(HeadshotCrimson.copy(alpha = 0.85f), AuroraCyan.copy(alpha = 0.45f))
                                } else {
                                    listOf(AuroraCyan.copy(alpha = 0.42f), GlassSurface.copy(alpha = 0.88f))
                                }
                            )
                        )
                        .border(
                            width = 2.dp,
                            color = if (isDraggingFire) HeadshotCrimson else AuroraCyan,
                            shape = CircleShape
                        )
                        .testTag("training_fire_button")
                        .pointerInput(targetState, sensitivityGain, currentShotIndex) {
                            detectDragGestures(
                                onDragStart = { startLocal ->
                                    isDraggingFire = true
                                    dragStartTimestampMs = System.currentTimeMillis()
                                    lastDragSampleTimeMs = dragStartTimestampMs
                                    dragOriginOffset = startLocal
                                    peakVelocityPxPerSec = 0f
                                    activeDragScreenPoints.clear()
                                    activeDragNormalized.clear()
                                    activeDragScreenPoints.add(crosshairPx)
                                    activeDragNormalized.add(DragSamplePoint(0.5f, 0.88f, 0L))
                                },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    val now = System.currentTimeMillis()
                                    val dtSec = ((now - lastDragSampleTimeMs).coerceAtLeast(8L)) / 1000f
                                    val stepDist = hypot(dragAmount.x.toDouble(), dragAmount.y.toDouble()).toFloat()
                                    val instantVel = stepDist / dtSec
                                    if (instantVel > peakVelocityPxPerSec) {
                                        peakVelocityPxPerSec = instantVel
                                    }
                                    lastDragSampleTimeMs = now

                                    // Apply Free Fire upward drag gain scaled by General Sensitivity
                                    val dxNorm = (dragAmount.x / arenaWidthPx) * sensitivityGain * 1.15f
                                    val dyNorm = (dragAmount.y / arenaHeightPx) * sensitivityGain * 1.45f
                                    crosshairNormX = (crosshairNormX + dxNorm).coerceIn(0.06f, 0.94f)
                                    crosshairNormY = (crosshairNormY + dyNorm).coerceIn(0.06f, 0.92f)

                                    val updatedScreen = Offset(
                                        x = crosshairNormX * arenaWidthPx,
                                        y = crosshairNormY * arenaHeightPx
                                    )
                                    activeDragScreenPoints.add(updatedScreen)

                                    val relX = (change.position.x - dragOriginOffset.x)
                                    val relY = (change.position.y - dragOriginOffset.y)
                                    val normSampleX = (0.5f + (relX / 260f)).coerceIn(0.05f, 0.95f)
                                    val normSampleY = (0.88f + (relY / 260f)).coerceIn(0.05f, 0.95f)
                                    activeDragNormalized.add(
                                        DragSamplePoint(
                                            normX = normSampleX,
                                            normY = normSampleY,
                                            timeOffsetMs = now - dragStartTimestampMs
                                        )
                                    )
                                },
                                onDragCancel = {
                                    isDraggingFire = false
                                    activeDragScreenPoints.clear()
                                },
                                onDragEnd = {
                                    isDraggingFire = false
                                    val finalPos = Offset(
                                        x = crosshairNormX * arenaWidthPx,
                                        y = crosshairNormY * arenaHeightPx
                                    )
                                    val now = System.currentTimeMillis()
                                    val reactionMs = (now - targetState.spawnTimeMs).coerceIn(90L, 4500L)

                                    // Compute hit zone relative to live target
                                    val distHead = hypot(
                                        (finalPos.x - headCenter.x).toDouble(),
                                        (finalPos.y - headCenter.y).toDouble()
                                    ).toFloat()
                                    val distNeck = hypot(
                                        (finalPos.x - neckCenter.x).toDouble(),
                                        (finalPos.y - neckCenter.y).toDouble()
                                    ).toFloat()
                                    val inBody = abs(finalPos.x - chestCenter.x) <= headRadiusPx * 1.65f &&
                                        finalPos.y >= neckCenter.y &&
                                        finalPos.y <= neckCenter.y + headRadiusPx * 4.0f

                                    val hitZone = when {
                                        distHead <= headRadiusPx * 1.28f -> HitZone.HEAD
                                        distNeck <= headRadiusPx * 1.15f -> HitZone.NECK
                                        inBody -> HitZone.BODY
                                        else -> HitZone.MISS
                                    }

                                    // Overshoot ratio: positive if crosshair went ABOVE headCenter.y, negative if below
                                    val verticalErrorPx = headCenter.y - finalPos.y
                                    val overshootRatio = (verticalErrorPx / (headRadiusPx * 3.2f)).coerceIn(-1.5f, 1.5f)

                                    // Compute upward drag distance & angle deviation from vertical
                                    val startPt = activeDragScreenPoints.firstOrNull() ?: finalPos
                                    val totalDx = finalPos.x - startPt.x
                                    val totalDy = startPt.y - finalPos.y // positive = upward
                                    val upwardDist = totalDy.coerceAtLeast(0f)
                                    val angleDeg = if (hypot(totalDx.toDouble(), totalDy.toDouble()) < 8.0) {
                                        0f
                                    } else {
                                        abs(Math.toDegrees(atan2(totalDx.toDouble(), totalDy.toDouble().coerceAtLeast(1.0)))).toFloat()
                                            .coerceIn(0f, 65f)
                                    }

                                    val record = DragAttemptRecord(
                                        index = currentShotIndex + 1,
                                        hitZone = hitZone,
                                        reactionTimeMs = reactionMs,
                                        upwardDistancePx = upwardDist,
                                        peakVelocityPxPerSec = peakVelocityPxPerSec.coerceAtLeast(250f),
                                        angleDeviationDeg = angleDeg,
                                        overshootRatio = overshootRatio,
                                        range = targetState.range,
                                        path = activeDragNormalized.toList()
                                    )
                                    recordedAttempts.add(record)

                                    if (settings.hapticsEnabled) {
                                        haptic.performHapticFeedback(
                                            if (hitZone == HitZone.HEAD) HapticFeedbackType.LongPress
                                            else HapticFeedbackType.TextHandleMove
                                        )
                                    }

                                    val damageLabel = when (hitZone) {
                                        HitZone.HEAD -> "248  HEADSHOT!"
                                        HitZone.NECK -> "112  NECK HIT"
                                        HitZone.BODY -> "44  BODY SHOT"
                                        HitZone.MISS -> "MISS"
                                    }
                                    val overshootLabel = when {
                                        overshootRatio > 0.20f -> "Overshot +${(overshootRatio * 100).roundToInt()}% above head"
                                        overshootRatio < -0.20f -> "Undershot ${(overshootRatio * 100).roundToInt()}% below head"
                                        else -> "Crisp head-level stop • ${reactionMs}ms"
                                    }
                                    feedbackBanner = ShotFeedbackBanner(
                                        hitZone = hitZone,
                                        damageText = damageLabel,
                                        overshootText = overshootLabel,
                                        impactPos = finalPos,
                                        createdAtMs = now
                                    )

                                    val nextShot = currentShotIndex + 1
                                    if (nextShot >= drillMode.targetCount) {
                                        val session = buildSessionSummary(
                                            drillMode = drillMode,
                                            generalSens = settings.generalSensitivity,
                                            attempts = recordedAttempts.toList(),
                                            durationSec = ((now - sessionStartMs) / 1000L).toInt().coerceAtLeast(1)
                                        )
                                        completedSession = session
                                        onSessionCompleted(session)
                                    } else {
                                        currentShotIndex = nextShot
                                        targetState = generateTarget(drillMode, nextShot)
                                    }
                                }
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GpsFixed,
                        contentDescription = stringResource(R.string.cd_fire_button),
                        tint = Color.White,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }
        }

        // Post-Session Completion Glass Modal
        AnimatedVisibility(
            visible = completedSession != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            completedSession?.let { session ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(VoidObsidian.copy(alpha = 0.80f))
                        .safeDrawingPadding()
                        .padding(20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    AuroraGlassCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 540.dp),
                        highlighted = true,
                        accentColor = AuroraCyan,
                        contentPadding = PaddingValues(22.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = "DRILL COMPLETE",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = AuroraTeal
                                    )
                                    Text(
                                        text = session.drillMode.displayName,
                                        style = MaterialTheme.typography.headlineMedium,
                                        color = InkPrimary
                                    )
                                }
                                TagPill(text = "SAVED OFFLINE", color = OptimalMint)
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                SummaryMetricBox(
                                    label = "HEADSHOTS",
                                    value = "${session.headshotRatePercent}%",
                                    accent = HeadshotCrimson,
                                    modifier = Modifier.weight(1f)
                                )
                                SummaryMetricBox(
                                    label = "CONSISTENCY",
                                    value = "${session.consistencyScore}/100",
                                    accent = AuroraCyan,
                                    modifier = Modifier.weight(1f)
                                )
                                SummaryMetricBox(
                                    label = "REACTION",
                                    value = "${session.avgReactionMs}ms",
                                    accent = AuroraTeal,
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            val driftNote = when {
                                session.avgOvershootRatio > 0.16f ->
                                    "Average drag overshot above the headbox. Consider lowering General Sensitivity by 4–8 points."
                                session.avgOvershootRatio < -0.16f ->
                                    "Average drag stopped slightly below the crown. Consider boosting General Sensitivity by 4–8 points."
                                else ->
                                    "Balanced vertical release! Your drag height aligns tightly with head level."
                            }
                            Text(
                                text = driftNote,
                                style = MaterialTheme.typography.bodyMedium,
                                color = InkSecondary
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                AuroraGlowButton(
                                    text = "Analyze Curves",
                                    icon = Icons.Rounded.Insights,
                                    onClick = onOpenDragAnalysis,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("training_summary_analyze_button")
                                )
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = GlassSurface,
                                    border = BorderStroke(1.dp, AuroraCyan.copy(alpha = 0.35f)),
                                    modifier = Modifier
                                        .height(52.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .clickable { restartDrill() }
                                        .testTag("training_summary_retry_button")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 16.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Refresh,
                                            contentDescription = null,
                                            tint = AuroraCyan
                                        )
                                        Text(
                                            text = "Retry",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = InkPrimary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryMetricBox(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(DeepSpaceSurface.copy(alpha = 0.85f))
            .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
            .padding(vertical = 10.dp, horizontal = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = InkMuted)
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = value,
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 18.sp,
            color = accent
        )
    }
}

private fun generateTarget(mode: DrillMode, shotIdx: Int): TargetSpawnState {
    val ranges = TargetRange.entries
    val range = when (mode) {
        DrillMode.FLICK_SNAP -> TargetRange.CLOSE
        DrillMode.ONE_TAP_DRAG -> ranges[shotIdx % ranges.size]
        DrillMode.MOVING_TRACK -> if (shotIdx % 2 == 0) TargetRange.MID else TargetRange.CLOSE
        DrillMode.J_CURVE_HEADSHOT -> TargetRange.MID
    }
    val xFrac = when (mode) {
        DrillMode.FLICK_SNAP -> Random.nextFloat() * 0.48f + 0.24f
        DrillMode.MOVING_TRACK -> 0.50f
        else -> Random.nextFloat() * 0.38f + 0.31f
    }
    val yFrac = when (range) {
        TargetRange.CLOSE -> Random.nextFloat() * 0.12f + 0.32f
        TargetRange.MID -> Random.nextFloat() * 0.12f + 0.34f
        TargetRange.LONG -> Random.nextFloat() * 0.10f + 0.36f
    }
    val strafeAmp = when (mode) {
        DrillMode.MOVING_TRACK -> 0.19f
        DrillMode.J_CURVE_HEADSHOT -> 0.08f
        else -> 0f
    }
    val strafeSpeed = when (mode) {
        DrillMode.MOVING_TRACK -> 2.1f
        DrillMode.J_CURVE_HEADSHOT -> 1.3f
        else -> 0f
    }
    return TargetSpawnState(
        anchorXFraction = xFrac,
        anchorYFraction = yFrac,
        range = range,
        strafeAmplitudeFraction = strafeAmp,
        strafeSpeedRadPerSec = strafeSpeed,
        spawnTimeMs = System.currentTimeMillis()
    )
}

private fun buildSessionSummary(
    drillMode: DrillMode,
    generalSens: Int,
    attempts: List<DragAttemptRecord>,
    durationSec: Int
): TrainingSession {
    val total = attempts.size.coerceAtLeast(1)
    val heads = attempts.count { it.hitZone == HitZone.HEAD }
    val necks = attempts.count { it.hitZone == HitZone.NECK }
    val bodies = attempts.count { it.hitZone == HitZone.BODY }
    val misses = attempts.count { it.hitZone == HitZone.MISS }

    val avgReaction = attempts.map { it.reactionTimeMs }.average().roundToInt()
    val avgVelocity = attempts.map { it.peakVelocityPxPerSec }.average().toFloat()
    val avgAngle = attempts.map { it.angleDeviationDeg }.average().toFloat()
    val avgOvershoot = attempts.map { it.overshootRatio }.average().toFloat()

    val hsScore = (heads.toFloat() / total) * 55f
    val overshootPenalty = (attempts.map { abs(it.overshootRatio) }.average().toFloat() * 28f).coerceAtMost(28f)
    val anglePenalty = (avgAngle * 0.45f).coerceAtMost(18f)
    val consistency = (45f + hsScore - overshootPenalty - anglePenalty).roundToInt().coerceIn(25, 100)

    return TrainingSession(
        timestampMs = System.currentTimeMillis(),
        drillMode = drillMode,
        generalSensitivityUsed = generalSens,
        totalShots = attempts.size,
        headshots = heads,
        neckHits = necks,
        bodyHits = bodies,
        misses = misses,
        avgReactionMs = avgReaction,
        avgDragVelocity = avgVelocity,
        avgAngleDeviationDeg = avgAngle,
        avgOvershootRatio = avgOvershoot,
        consistencyScore = consistency,
        durationSeconds = durationSec,
        attempts = attempts
    )
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
