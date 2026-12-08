package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.model.AggregateAnalytics
import com.example.core.model.DragAttemptRecord
import com.example.core.model.HitZone
import com.example.core.model.TrainingSession
import com.example.core.model.UserSettings
import com.example.ui.components.AuroraBackdrop
import com.example.ui.components.AuroraGlassCard
import com.example.ui.components.AuroraGlowButton
import com.example.ui.components.AuroraTopBar
import com.example.ui.components.SectionLabel
import com.example.ui.components.TagPill
import com.example.ui.components.TelemetryStatChip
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
import com.example.viewmodel.AiCoachUiState
import kotlin.math.roundToInt

@Composable
fun DragAnalysisScreen(
    sessions: List<TrainingSession>,
    selectedSessionId: String?,
    analytics: AggregateAnalytics,
    settings: UserSettings,
    aiCoachState: AiCoachUiState,
    onSelectSession: (String) -> Unit,
    onRequestAiCoach: (TrainingSession?) -> Unit,
    onApplyRecommendedSens: (Int) -> Unit,
    onStartTraining: () -> Unit,
    onBack: () -> Unit
) {
    val activeSession = remember(sessions, selectedSessionId) {
        sessions.firstOrNull { it.id == selectedSessionId } ?: sessions.firstOrNull()
    }
    var spotlightAttemptIdx by remember(activeSession?.id) { mutableIntStateOf(-1) }

    AuroraBackdrop {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            AuroraTopBar(
                title = "Drag Analysis",
                subtitle = "Curve Telemetry & AI Coach",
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
                    if (activeSession == null) {
                        AuroraGlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            highlighted = true,
                            accentColor = AuroraCyan,
                            contentPadding = PaddingValues(24.dp)
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "No Drag Curves Recorded Yet",
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = InkPrimary
                                )
                                Text(
                                    text = "Complete a landscape training drill to inspect your real upward drag trajectories, angle drift, overshoot ratio, and AI Coach tuning.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = InkSecondary
                                )
                                AuroraGlowButton(
                                    text = "Start Landscape Training",
                                    icon = Icons.Rounded.PlayArrow,
                                    onClick = onStartTraining,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("analysis_empty_start_training")
                                )
                            }
                        }
                    } else {
                        // Session Selector Row
                        if (sessions.size > 1) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                sessions.take(8).forEachIndexed { idx, session ->
                                    val selected = session.id == activeSession.id
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(
                                                if (selected) AuroraCyan.copy(alpha = 0.20f)
                                                else GlassSurface.copy(alpha = 0.65f)
                                            )
                                            .border(
                                                1.dp,
                                                if (selected) AuroraCyan else Color.White.copy(alpha = 0.14f),
                                                RoundedCornerShape(12.dp)
                                            )
                                            .clickable { onSelectSession(session.id) }
                                            .padding(horizontal = 12.dp, vertical = 8.dp)
                                    ) {
                                        Text(
                                            text = "Run #${sessions.size - idx} • ${session.headshotRatePercent}% HS",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = if (selected) AuroraCyan else InkSecondary
                                        )
                                    }
                                }
                            }
                        }

                        // Curve Visualization Card
                        AuroraGlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            highlighted = true,
                            accentColor = AuroraCyan,
                            contentPadding = PaddingValues(16.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        SectionLabel(text = "Recorded Drag Trajectories")
                                        Text(
                                            text = "${activeSession.drillMode.displayName}  •  ${activeSession.totalShots} Drags",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = InkPrimary
                                        )
                                    }
                                    TagPill(
                                        text = "${activeSession.headshotRatePercent}% HS",
                                        color = if (activeSession.headshotRatePercent >= 60) OptimalMint else HeadshotCrimson
                                    )
                                }

                                DragCurveCanvas(
                                    attempts = activeSession.attempts,
                                    spotlightIndex = spotlightAttemptIdx,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(220.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(DeepSpaceSurface.copy(alpha = 0.90f))
                                        .border(1.dp, AuroraCyan.copy(alpha = 0.22f), RoundedCornerShape(16.dp))
                                )

                                // Shot Spotlight Selector Chips
                                if (activeSession.attempts.isNotEmpty()) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        ShotChip(
                                            label = "All",
                                            selected = spotlightAttemptIdx == -1,
                                            accent = AuroraCyan,
                                            onClick = { spotlightAttemptIdx = -1 }
                                        )
                                        activeSession.attempts.forEachIndexed { idx, attempt ->
                                            val color = when (attempt.hitZone) {
                                                HitZone.HEAD -> OptimalMint
                                                HitZone.NECK -> NeckAmber
                                                HitZone.BODY -> AuroraCyan
                                                HitZone.MISS -> MissSlate
                                            }
                                            ShotChip(
                                                label = "#${attempt.index}",
                                                selected = spotlightAttemptIdx == idx,
                                                accent = color,
                                                onClick = { spotlightAttemptIdx = idx }
                                            )
                                        }
                                    }
                                }

                                // Spotlight shot detail or overall hit-zone summary
                                val spotlight = activeSession.attempts.getOrNull(spotlightAttemptIdx)
                                if (spotlight != null) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(GlassSurface.copy(alpha = 0.65f))
                                            .padding(12.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "Shot #${spotlight.index} (${spotlight.hitZone.label})",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = AuroraCyan
                                        )
                                        Text(
                                            text = "${spotlight.reactionTimeMs}ms • ${spotlight.angleDeviationDeg.roundToInt()}° • ${(spotlight.overshootRatio * 100).roundToInt()}% drift",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = InkSecondary
                                        )
                                    }
                                }
                            }
                        }

                        // Core Offline Telemetry Grid
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            TelemetryStatChip(
                                label = "Angle Drift",
                                value = "${"%.1f".format(activeSession.avgAngleDeviationDeg)}°",
                                accent = AuroraCyan,
                                modifier = Modifier.weight(1f)
                            )
                            TelemetryStatChip(
                                label = "Overshoot",
                                value = "${if (activeSession.avgOvershootRatio >= 0) "+" else ""}${(activeSession.avgOvershootRatio * 100).roundToInt()}%",
                                accent = if (kotlin.math.abs(activeSession.avgOvershootRatio) <= 0.16f) OptimalMint else NeckAmber,
                                modifier = Modifier.weight(1f)
                            )
                            TelemetryStatChip(
                                label = "Velocity",
                                value = "${activeSession.avgDragVelocity.roundToInt()}",
                                accent = AuroraTeal,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        // Hit Zone Distribution Bar
                        AuroraGlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            accentColor = AuroraIndigo,
                            contentPadding = PaddingValues(16.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                SectionLabel(text = "Hit Zone Breakdown", accent = AuroraIndigo)
                                val total = activeSession.totalShots.coerceAtLeast(1).toFloat()
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(12.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(DeepSpaceSurface)
                                ) {
                                    if (activeSession.headshots > 0) {
                                        Box(
                                            modifier = Modifier
                                                .weight(activeSession.headshots / total)
                                                .fillMaxSize()
                                                .background(HeadshotCrimson)
                                        )
                                    }
                                    if (activeSession.neckHits > 0) {
                                        Box(
                                            modifier = Modifier
                                                .weight(activeSession.neckHits / total)
                                                .fillMaxSize()
                                                .background(NeckAmber)
                                        )
                                    }
                                    if (activeSession.bodyHits > 0) {
                                        Box(
                                            modifier = Modifier
                                                .weight(activeSession.bodyHits / total)
                                                .fillMaxSize()
                                                .background(AuroraCyan)
                                        )
                                    }
                                    if (activeSession.misses > 0) {
                                        Box(
                                            modifier = Modifier
                                                .weight(activeSession.misses / total)
                                                .fillMaxSize()
                                                .background(MissSlate)
                                        )
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("Head ${activeSession.headshots}", style = MaterialTheme.typography.labelSmall, color = HeadshotCrimson)
                                    Text("Neck ${activeSession.neckHits}", style = MaterialTheme.typography.labelSmall, color = NeckAmber)
                                    Text("Body ${activeSession.bodyHits}", style = MaterialTheme.typography.labelSmall, color = AuroraCyan)
                                    Text("Miss ${activeSession.misses}", style = MaterialTheme.typography.labelSmall, color = MissSlate)
                                }
                            }
                        }
                    }

                    // Firebase AI Logic Drag Coach Card
                    AuroraGlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        highlighted = true,
                        accentColor = AuroraTeal,
                        contentPadding = PaddingValues(18.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(AuroraTeal.copy(alpha = 0.16f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.AutoAwesome,
                                            contentDescription = null,
                                            tint = AuroraTeal
                                        )
                                    }
                                    Column {
                                        Text(
                                            text = "DragSense AI Coach",
                                            style = MaterialTheme.typography.titleLarge,
                                            color = InkPrimary
                                        )
                                        Text(
                                            text = "Personalized sensitivity & drag-curve review",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = InkSecondary
                                        )
                                    }
                                }
                            }

                            when (aiCoachState) {
                                is AiCoachUiState.Idle -> {
                                    AuroraGlowButton(
                                        text = "Generate AI Drag Breakdown",
                                        icon = Icons.Rounded.AutoAwesome,
                                        accentColor = AuroraTeal,
                                        onClick = { onRequestAiCoach(activeSession) },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("analysis_run_ai_coach_button")
                                    )
                                }

                                is AiCoachUiState.Loading -> {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center
                                    ) {
                                        CircularProgressIndicator(
                                            color = AuroraTeal,
                                            strokeWidth = 2.5.dp,
                                            modifier = Modifier.size(22.dp)
                                        )
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Text(
                                            text = "Analyzing drag curves & sensitivity telemetry…",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = InkSecondary
                                        )
                                    }
                                }

                                is AiCoachUiState.Error -> {
                                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(Icons.Rounded.ErrorOutline, null, tint = HeadshotCrimson)
                                            Text(
                                                text = aiCoachState.message,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = HeadshotCrimson
                                            )
                                        }
                                        AuroraGlowButton(
                                            text = "Retry AI Coach",
                                            icon = Icons.Rounded.AutoAwesome,
                                            accentColor = AuroraTeal,
                                            onClick = { onRequestAiCoach(activeSession) },
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }

                                is AiCoachUiState.Success -> {
                                    val insight = aiCoachState.insight
                                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = insight.headline,
                                                style = MaterialTheme.typography.titleLarge,
                                                color = AuroraCyan,
                                                modifier = Modifier.weight(1f)
                                            )
                                            TagPill(
                                                text = "${insight.dragTechniqueScore}/100",
                                                color = OptimalMint
                                            )
                                        }

                                        Text(
                                            text = insight.coachingSummary,
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = InkPrimary
                                        )

                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(DeepSpaceSurface.copy(alpha = 0.85f))
                                                .border(1.dp, AuroraCyan.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                                                .padding(14.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column {
                                                Text(
                                                    text = "SUGGESTED GENERAL SENS",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = InkMuted
                                                )
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    Text(
                                                        text = "${insight.recommendedGeneralSens}",
                                                        fontFamily = JetBrainsMonoFontFamily,
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 24.sp,
                                                        color = AuroraCyan
                                                    )
                                                    TagPill(text = insight.sensitivityDeltaLabel, color = AuroraTeal)
                                                }
                                            }
                                            AuroraGlowButton(
                                                text = "Apply",
                                                icon = Icons.Rounded.Tune,
                                                onClick = { onApplyRecommendedSens(insight.recommendedGeneralSens) },
                                                modifier = Modifier.testTag("analysis_apply_ai_sens_button")
                                            )
                                        }

                                        Text(
                                            text = "KEY BOTTLENECK: ${insight.primaryIssue}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = NeckAmber
                                        )

                                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            insight.actionableDrills.forEach { drill ->
                                                Row(
                                                    verticalAlignment = Alignment.Top,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.CheckCircle,
                                                        contentDescription = null,
                                                        tint = AuroraTeal,
                                                        modifier = Modifier
                                                            .padding(top = 2.dp)
                                                            .size(16.dp)
                                                    )
                                                    Text(
                                                        text = drill,
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        color = InkSecondary
                                                    )
                                                }
                                            }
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
private fun DragCurveCanvas(
    attempts: List<DragAttemptRecord>,
    spotlightIndex: Int,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        // Ideal headshot target corridor
        drawRect(
            color = AuroraTeal.copy(alpha = 0.08f),
            topLeft = Offset(w * 0.42f, h * 0.08f),
            size = androidx.compose.ui.geometry.Size(w * 0.16f, h * 0.84f)
        )
        drawLine(
            color = AuroraCyan.copy(alpha = 0.25f),
            start = Offset(w * 0.50f, h * 0.08f),
            end = Offset(w * 0.50f, h * 0.92f),
            strokeWidth = 1.dp.toPx()
        )
        // Ideal crown elevation line
        drawLine(
            color = HeadshotCrimson.copy(alpha = 0.42f),
            start = Offset(w * 0.12f, h * 0.24f),
            end = Offset(w * 0.88f, h * 0.24f),
            strokeWidth = 1.5.dp.toPx()
        )

        attempts.forEachIndexed { idx, attempt ->
            if (attempt.path.size < 2) return@forEachIndexed
            val isSpotlight = spotlightIndex == -1 || spotlightIndex == idx
            val baseColor = when (attempt.hitZone) {
                HitZone.HEAD -> OptimalMint
                HitZone.NECK -> NeckAmber
                HitZone.BODY -> AuroraCyan
                HitZone.MISS -> MissSlate
            }
            val alpha = if (isSpotlight) 0.92f else 0.18f
            val strokeWidth = if (spotlightIndex == idx) 4.dp.toPx() else 2.2.dp.toPx()

            val path = Path().apply {
                val first = attempt.path.first()
                moveTo(first.normX * w, first.normY * h)
                for (pIdx in 1 until attempt.path.size) {
                    val pt = attempt.path[pIdx]
                    lineTo(pt.normX * w, pt.normY * h)
                }
            }
            drawPath(
                path = path,
                color = baseColor.copy(alpha = alpha),
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
            val end = attempt.path.last()
            drawCircle(
                color = baseColor.copy(alpha = alpha),
                radius = if (spotlightIndex == idx) 5.dp.toPx() else 3.dp.toPx(),
                center = Offset(end.normX * w, end.normY * h)
            )
        }
    }
}

@Composable
private fun ShotChip(
    label: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) accent.copy(alpha = 0.22f) else GlassSurface.copy(alpha = 0.55f))
            .border(1.dp, if (selected) accent else Color.White.copy(alpha = 0.12f), RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) accent else InkSecondary
        )
    }
}
