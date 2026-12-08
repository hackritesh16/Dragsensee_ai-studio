package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.model.CalibrationProfile
import com.example.core.model.UserSettings
import com.example.ui.components.AuroraBackdrop
import com.example.ui.components.AuroraGlassCard
import com.example.ui.components.AuroraGlowButton
import com.example.ui.components.AuroraTopBar
import com.example.ui.components.SectionLabel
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
import com.example.ui.theme.NeckAmber
import com.example.ui.theme.OptimalMint
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.roundToInt

private const val REQUIRED_SWIPES = 6
private val TARGET_HEAD_Y_FRACTIONS = listOf(0.24f, 0.30f, 0.22f, 0.34f, 0.26f, 0.28f)
private val TARGET_RANGE_LABELS = listOf("Mid", "Close", "Long", "Close", "Mid", "Long")

@Composable
fun CalibrationScreen(
    settings: UserSettings,
    savedCalibrations: List<CalibrationProfile>,
    onComputeCalibration: (Int, List<Float>, List<Float>) -> CalibrationProfile,
    onSaveCalibration: (CalibrationProfile, Boolean) -> Unit,
    onApplySavedCalibration: (CalibrationProfile) -> Unit,
    onBack: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val swipeOvershoots = remember { mutableStateListOf<Float>() }
    val swipeAngles = remember { mutableStateListOf<Float>() }
    var currentStep by remember { mutableIntStateOf(0) }
    var crosshairYFrac by remember { mutableFloatStateOf(0.72f) }
    var crosshairXFrac by remember { mutableFloatStateOf(0.50f) }
    var lastSwipeMessage by remember { mutableStateOf("Drag UP from the cyan ring to lock onto the crimson head.") }
    var computedResult by remember { mutableStateOf<CalibrationProfile?>(null) }
    var appliedBanner by remember { mutableStateOf(false) }

    val activeTrail = remember { mutableStateListOf<Offset>() }
    val sensitivityGain = 0.45f + (settings.generalSensitivity / 100f) * 0.95f
    val targetHeadYFrac = TARGET_HEAD_Y_FRACTIONS[currentStep.coerceIn(0, TARGET_HEAD_Y_FRACTIONS.lastIndex)]
    val targetLabel = TARGET_RANGE_LABELS[currentStep.coerceIn(0, TARGET_RANGE_LABELS.lastIndex)]

    fun resetCalibration() {
        swipeOvershoots.clear()
        swipeAngles.clear()
        currentStep = 0
        crosshairYFrac = 0.72f
        crosshairXFrac = 0.50f
        activeTrail.clear()
        computedResult = null
        appliedBanner = false
        lastSwipeMessage = "Drag UP from the cyan ring to lock onto the crimson head."
    }

    AuroraBackdrop {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            AuroraTopBar(
                title = "Sensitivity Calibration",
                subtitle = "Free Fire 0–200 General Lab",
                onBack = onBack,
                trailingAction = {
                    TagPill(text = "GEN ${settings.generalSensitivity}", color = AuroraCyan)
                }
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 640.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Progress Header
                    AuroraGlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        accentColor = AuroraCyan,
                        contentPadding = PaddingValues(16.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (computedResult == null) {
                                        "Swipe ${minOf(currentStep + 1, REQUIRED_SWIPES)} of $REQUIRED_SWIPES  •  $targetLabel Range"
                                    } else {
                                        "Calibration Complete"
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    color = InkPrimary
                                )
                                TagPill(
                                    text = "${((swipeOvershoots.size.toFloat() / REQUIRED_SWIPES) * 100).roundToInt()}%",
                                    color = AuroraTeal
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                repeat(REQUIRED_SWIPES) { idx ->
                                    val done = idx < swipeOvershoots.size
                                    val active = idx == currentStep && computedResult == null
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(6.dp)
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(
                                                when {
                                                    done -> AuroraTeal
                                                    active -> AuroraCyan
                                                    else -> GlassSurface
                                                }
                                            )
                                    )
                                }
                            }

                            Text(
                                text = lastSwipeMessage,
                                style = MaterialTheme.typography.bodyMedium,
                                color = InkSecondary
                            )
                        }
                    }

                    // Interactive Swipe Calibration Pad
                    if (computedResult == null) {
                        AuroraGlassCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(330.dp)
                                .testTag("calibration_swipe_pad"),
                            highlighted = true,
                            accentColor = AuroraCyan,
                            contentPadding = PaddingValues(0.dp)
                        ) {
                            Canvas(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .pointerInput(currentStep, settings.generalSensitivity) {
                                        detectDragGestures(
                                            onDragStart = { start ->
                                                crosshairXFrac = 0.50f
                                                crosshairYFrac = 0.74f
                                                activeTrail.clear()
                                                activeTrail.add(start)
                                            },
                                            onDrag = { change, dragAmount ->
                                                change.consume()
                                                activeTrail.add(change.position)
                                                val dxFrac = (dragAmount.x / size.width.coerceAtLeast(1)) * sensitivityGain * 0.9f
                                                val dyFrac = (dragAmount.y / size.height.coerceAtLeast(1)) * sensitivityGain * 1.15f
                                                crosshairXFrac = (crosshairXFrac + dxFrac).coerceIn(0.10f, 0.90f)
                                                crosshairYFrac = (crosshairYFrac + dyFrac).coerceIn(0.05f, 0.92f)
                                            },
                                            onDragEnd = {
                                                // Evaluate overshoot relative to targetHeadYFrac
                                                val idealTravel = 0.74f - targetHeadYFrac
                                                val actualTravel = 0.74f - crosshairYFrac
                                                val overshoot = ((actualTravel - idealTravel) / idealTravel.coerceAtLeast(0.1f))
                                                    .coerceIn(-1.2f, 1.2f)

                                                val startPt = activeTrail.firstOrNull() ?: Offset.Zero
                                                val endPt = activeTrail.lastOrNull() ?: Offset.Zero
                                                val dx = endPt.x - startPt.x
                                                val dy = (startPt.y - endPt.y).coerceAtLeast(1f)
                                                val angleDeg = if (hypot(dx.toDouble(), dy.toDouble()) < 10.0) 0f
                                                else abs(Math.toDegrees(atan2(dx.toDouble(), dy.toDouble()))).toFloat().coerceIn(0f, 60f)

                                                swipeOvershoots.add(overshoot)
                                                swipeAngles.add(angleDeg)

                                                if (settings.hapticsEnabled) {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                }

                                                lastSwipeMessage = when {
                                                    overshoot > 0.14f ->
                                                        "Swipe #${swipeOvershoots.size}: Overshot +${(overshoot * 100).roundToInt()}% above head"
                                                    overshoot < -0.14f ->
                                                        "Swipe #${swipeOvershoots.size}: Undershot ${(overshoot * 100).roundToInt()}% below head"
                                                    else ->
                                                        "Swipe #${swipeOvershoots.size}: Clean head lock! (${angleDeg.roundToInt()}° drift)"
                                                }

                                                if (swipeOvershoots.size >= REQUIRED_SWIPES) {
                                                    computedResult = onComputeCalibration(
                                                        settings.generalSensitivity,
                                                        swipeOvershoots.toList(),
                                                        swipeAngles.toList()
                                                    )
                                                } else {
                                                    currentStep += 1
                                                    crosshairXFrac = 0.50f
                                                    crosshairYFrac = 0.74f
                                                }
                                            }
                                        )
                                    }
                            ) {
                                val headPos = Offset(size.width * 0.50f, size.height * targetHeadYFrac)
                                val startPos = Offset(size.width * 0.50f, size.height * 0.74f)
                                val chPos = Offset(size.width * crosshairXFrac, size.height * crosshairYFrac)
                                val headRadius = 24.dp.toPx()

                                // Vertical guide rail
                                drawLine(
                                    color = AuroraCyan.copy(alpha = 0.16f),
                                    start = Offset(size.width * 0.50f, size.height * 0.08f),
                                    end = Offset(size.width * 0.50f, size.height * 0.90f),
                                    strokeWidth = 1.5.dp.toPx()
                                )

                                // Target head horizontal band
                                drawLine(
                                    brush = Brush.horizontalGradient(
                                        listOf(Color.Transparent, HeadshotCrimson.copy(alpha = 0.45f), Color.Transparent)
                                    ),
                                    start = Offset(size.width * 0.12f, headPos.y),
                                    end = Offset(size.width * 0.88f, headPos.y),
                                    strokeWidth = 1.5.dp.toPx()
                                )

                                // Head Target
                                drawCircle(
                                    brush = Brush.radialGradient(
                                        listOf(HeadshotCrimson.copy(alpha = 0.45f), Color.Transparent),
                                        center = headPos,
                                        radius = headRadius * 2.2f
                                    ),
                                    radius = headRadius * 2.2f,
                                    center = headPos
                                )
                                drawCircle(
                                    color = HeadshotCrimson,
                                    radius = headRadius,
                                    center = headPos,
                                    style = Stroke(width = 2.5.dp.toPx())
                                )
                                drawCircle(Color.White, 3.dp.toPx(), headPos)

                                // Starting Chest Anchor
                                drawCircle(
                                    color = AuroraCyan.copy(alpha = 0.20f),
                                    radius = 30.dp.toPx(),
                                    center = startPos
                                )
                                drawCircle(
                                    color = AuroraCyan.copy(alpha = 0.65f),
                                    radius = 30.dp.toPx(),
                                    center = startPos,
                                    style = Stroke(width = 1.5.dp.toPx())
                                )

                                // Live Trail
                                if (activeTrail.size > 1) {
                                    val path = Path().apply {
                                        moveTo(activeTrail.first().x, activeTrail.first().y)
                                        for (i in 1 until activeTrail.size) {
                                            lineTo(activeTrail[i].x, activeTrail[i].y)
                                        }
                                    }
                                    drawPath(
                                        path = path,
                                        brush = Brush.linearGradient(listOf(AuroraIndigo, AuroraCyan, AuroraTeal)),
                                        style = Stroke(width = 3.5.dp.toPx(), cap = StrokeCap.Round)
                                    )
                                }

                                // Live Moving Crosshair
                                drawCircle(
                                    color = AuroraTeal,
                                    radius = 12.dp.toPx(),
                                    center = chPos,
                                    style = Stroke(width = 2.dp.toPx())
                                )
                                drawCircle(Color.White, 3.dp.toPx(), chPos)
                            }
                        }
                    }

                    // Calibration Result Matrix
                    AnimatedVisibility(visible = computedResult != null) {
                        computedResult?.let { result ->
                            AuroraGlassCard(
                                modifier = Modifier.fillMaxWidth(),
                                highlighted = true,
                                accentColor = AuroraTeal,
                                contentPadding = PaddingValues(20.dp)
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            SectionLabel(text = "Calibrated Matrix", accent = AuroraTeal)
                                            Text(
                                                text = result.diagnosisTitle,
                                                style = MaterialTheme.typography.headlineMedium,
                                                color = InkPrimary
                                            )
                                        }
                                        TagPill(
                                            text = "SCORE ${result.consistencyScore}/100",
                                            color = OptimalMint
                                        )
                                    }

                                    Text(
                                        text = result.diagnosisSummary,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = InkSecondary
                                    )

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        SensResultTile("GENERAL", result.recommendedGeneralSens, AuroraCyan, Modifier.weight(1f))
                                        SensResultTile("RED DOT", result.recommendedRedDot, AuroraTeal, Modifier.weight(1f))
                                        SensResultTile("2X", result.recommendedScope2x, AuroraIndigo, Modifier.weight(1f))
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        SensResultTile("4X SCOPE", result.recommendedScope4x, NeckAmber, Modifier.weight(1f))
                                        SensResultTile("SNIPER", result.recommendedSniper, Color(0xFF93C5FD), Modifier.weight(1f))
                                    }

                                    if (appliedBanner) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(OptimalMint.copy(alpha = 0.16f))
                                                .padding(12.dp)
                                        ) {
                                            Icon(Icons.Rounded.CheckCircle, null, tint = OptimalMint)
                                            Text(
                                                text = "Sensitivity profile saved offline & applied to Training Mode!",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = OptimalMint
                                            )
                                        }
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        AuroraGlowButton(
                                            text = if (appliedBanner) "Applied" else "Apply & Save",
                                            icon = Icons.Rounded.Tune,
                                            enabled = !appliedBanner,
                                            onClick = {
                                                onSaveCalibration(result, true)
                                                appliedBanner = true
                                            },
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("calibration_apply_button")
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(16.dp),
                                            color = GlassSurface,
                                            border = BorderStroke(1.dp, AuroraCyan.copy(alpha = 0.35f)),
                                            modifier = Modifier
                                                .height(52.dp)
                                                .clip(RoundedCornerShape(16.dp))
                                                .clickable { resetCalibration() }
                                                .testTag("calibration_retry_button")
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 16.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Icon(Icons.Rounded.Refresh, null, tint = AuroraCyan)
                                                Text(
                                                    text = "Retest",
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

                    // Saved Calibration Presets History
                    if (savedCalibrations.isNotEmpty()) {
                        SectionLabel(text = "Saved Calibration Profiles", accent = AuroraIndigo)
                        savedCalibrations.take(4).forEach { profile ->
                            AuroraGlassCard(
                                modifier = Modifier.fillMaxWidth(),
                                accentColor = if (profile.applied) OptimalMint else AuroraIndigo,
                                contentPadding = PaddingValues(14.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = "GEN ${profile.recommendedGeneralSens}",
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 18.sp,
                                                color = AuroraCyan
                                            )
                                            if (profile.applied) {
                                                TagPill(text = "ACTIVE", color = OptimalMint)
                                            }
                                        }
                                        Text(
                                            text = "RD ${profile.recommendedRedDot} • 2x ${profile.recommendedScope2x} • 4x ${profile.recommendedScope4x} • ${profile.diagnosisTitle}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = InkSecondary
                                        )
                                    }
                                    if (!profile.applied) {
                                        Surface(
                                            shape = CircleShape,
                                            color = AuroraCyan.copy(alpha = 0.16f),
                                            border = BorderStroke(1.dp, AuroraCyan.copy(alpha = 0.45f)),
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .clickable { onApplySavedCalibration(profile) }
                                                .padding(horizontal = 14.dp, vertical = 8.dp)
                                        ) {
                                            Text(
                                                text = "Apply",
                                                style = MaterialTheme.typography.labelLarge,
                                                color = AuroraCyan
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }
    }
}

@Composable
private fun SensResultTile(
    label: String,
    value: Int,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(DeepSpaceSurface.copy(alpha = 0.85f))
            .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
            .padding(vertical = 10.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = InkMuted)
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = "$value",
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 20.sp,
            color = accent
        )
    }
}
