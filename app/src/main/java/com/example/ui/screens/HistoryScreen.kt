package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.model.AggregateAnalytics
import com.example.core.model.CalibrationProfile
import com.example.core.model.TrainingSession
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
import com.example.ui.theme.OptimalMint
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HistoryScreen(
    sessions: List<TrainingSession>,
    calibrations: List<CalibrationProfile>,
    analytics: AggregateAnalytics,
    onInspectSession: (String) -> Unit,
    onDeleteSession: (String) -> Unit,
    onApplyCalibration: (CalibrationProfile) -> Unit,
    onDeleteCalibration: (String) -> Unit,
    onStartTraining: () -> Unit,
    onOpenCalibration: () -> Unit,
    onBack: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val dateFormatter = remember { SimpleDateFormat("MMM d • HH:mm", Locale.getDefault()) }

    AuroraBackdrop {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            AuroraTopBar(
                title = "History",
                subtitle = "Offline Training & Calibration Log",
                onBack = onBack,
                trailingAction = {
                    TagPill(text = "${sessions.size + calibrations.size} SAVED", color = AuroraIndigo)
                }
            )

            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.TopCenter
            ) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 640.dp),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Segmented Tab Control
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(DeepSpaceSurface.copy(alpha = 0.85f))
                                .border(1.dp, AuroraCyan.copy(alpha = 0.25f), RoundedCornerShape(16.dp))
                                .padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            HistoryTabButton(
                                title = "Training Runs (${sessions.size})",
                                selected = selectedTab == 0,
                                onClick = { selectedTab = 0 },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("history_tab_training")
                            )
                            HistoryTabButton(
                                title = "Calibrations (${calibrations.size})",
                                selected = selectedTab == 1,
                                onClick = { selectedTab = 1 },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("history_tab_calibrations")
                            )
                        }
                    }

                    if (selectedTab == 0) {
                        // Headshot Trend Sparkline
                        if (analytics.headshotTrend.size >= 2) {
                            item {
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
                                            SectionLabel(text = "Headshot % Progression")
                                            TagPill(text = "BEST ${analytics.bestHeadshotRate}%", color = OptimalMint)
                                        }
                                        HeadshotSparkline(
                                            values = analytics.headshotTrend,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(100.dp)
                                        )
                                    }
                                }
                            }
                        }

                        if (sessions.isEmpty()) {
                            item {
                                AuroraGlassCard(
                                    modifier = Modifier.fillMaxWidth(),
                                    accentColor = AuroraCyan,
                                    contentPadding = PaddingValues(24.dp)
                                ) {
                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(12.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = "No Training Sessions Yet",
                                            style = MaterialTheme.typography.titleLarge,
                                            color = InkPrimary
                                        )
                                        Text(
                                            text = "Every completed drill is stored offline automatically so you can track muscle-memory gains.",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = InkSecondary
                                        )
                                        AuroraGlowButton(
                                            text = "Start Training",
                                            icon = Icons.Rounded.PlayArrow,
                                            onClick = onStartTraining,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }
                            }
                        } else {
                            items(sessions, key = { it.id }) { session ->
                                AuroraGlassCard(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("history_session_card_${session.id}"),
                                    accentColor = if (session.headshotRatePercent >= 60) OptimalMint else AuroraCyan,
                                    onClick = { onInspectSession(session.id) },
                                    contentPadding = PaddingValues(16.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Text(
                                                    text = session.drillMode.displayName,
                                                    style = MaterialTheme.typography.titleMedium,
                                                    color = InkPrimary
                                                )
                                                TagPill(text = "GEN ${session.generalSensitivityUsed}", color = AuroraTeal)
                                            }
                                            Text(
                                                text = dateFormatter.format(Date(session.timestampMs)),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = InkMuted
                                            )
                                            Text(
                                                text = "${session.headshots}/${session.totalShots} HS (${session.headshotRatePercent}%)  •  ${session.avgReactionMs}ms  •  Score ${session.consistencyScore}",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = InkSecondary
                                            )
                                        }

                                        IconButton(
                                            onClick = { onDeleteSession(session.id) },
                                            modifier = Modifier.size(48.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.DeleteOutline,
                                                contentDescription = stringResource(R.string.cd_delete_session),
                                                tint = InkMuted
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        if (calibrations.isEmpty()) {
                            item {
                                AuroraGlassCard(
                                    modifier = Modifier.fillMaxWidth(),
                                    accentColor = AuroraTeal,
                                    contentPadding = PaddingValues(24.dp)
                                ) {
                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(12.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = "No Saved Calibrations Yet",
                                            style = MaterialTheme.typography.titleLarge,
                                            color = InkPrimary
                                        )
                                        Text(
                                            text = "Run the interactive swipe calibration lab to generate a personalized 0–200 sensitivity matrix.",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = InkSecondary
                                        )
                                        AuroraGlowButton(
                                            text = "Open Calibration Lab",
                                            icon = Icons.Rounded.Tune,
                                            accentColor = AuroraTeal,
                                            onClick = onOpenCalibration,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }
                            }
                        } else {
                            items(calibrations, key = { it.id }) { profile ->
                                AuroraGlassCard(
                                    modifier = Modifier.fillMaxWidth(),
                                    accentColor = if (profile.applied) OptimalMint else AuroraIndigo,
                                    contentPadding = PaddingValues(16.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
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
                                                text = "${dateFormatter.format(Date(profile.timestampMs))}  •  ${profile.diagnosisTitle}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = InkMuted
                                            )
                                            Text(
                                                text = "RD ${profile.recommendedRedDot} • 2x ${profile.recommendedScope2x} • 4x ${profile.recommendedScope4x} • Sniper ${profile.recommendedSniper}",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = InkSecondary
                                            )
                                        }

                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            if (!profile.applied) {
                                                Surface(
                                                    shape = CircleShape,
                                                    color = AuroraCyan.copy(alpha = 0.16f),
                                                    border = BorderStroke(1.dp, AuroraCyan.copy(alpha = 0.4f)),
                                                    modifier = Modifier
                                                        .clip(CircleShape)
                                                        .clickable { onApplyCalibration(profile) }
                                                        .padding(horizontal = 12.dp, vertical = 6.dp)
                                                ) {
                                                    Text(
                                                        text = "Apply",
                                                        style = MaterialTheme.typography.labelLarge,
                                                        color = AuroraCyan
                                                    )
                                                }
                                            }
                                            IconButton(
                                                onClick = { onDeleteCalibration(profile.id) },
                                                modifier = Modifier.size(48.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.DeleteOutline,
                                                    contentDescription = stringResource(R.string.cd_delete_session),
                                                    tint = InkMuted
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item { Spacer(modifier = Modifier.height(16.dp)) }
                }
            }
        }
    }
}

@Composable
private fun HistoryTabButton(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) AuroraCyan.copy(alpha = 0.22f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) AuroraCyan else InkSecondary
        )
    }
}

@Composable
private fun HeadshotSparkline(
    values: List<Int>,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        if (values.size < 2) return@Canvas
        val padX = 12.dp.toPx()
        val padY = 12.dp.toPx()
        val usableW = (size.width - padX * 2).coerceAtLeast(1f)
        val usableH = (size.height - padY * 2).coerceAtLeast(1f)

        val points = values.mapIndexed { idx, pct ->
            val x = padX + usableW * (idx.toFloat() / (values.lastIndex.coerceAtLeast(1)))
            val y = padY + usableH * (1f - (pct.coerceIn(0, 100) / 100f))
            Offset(x, y)
        }

        // Baseline 50% guide
        drawLine(
            color = Color.White.copy(alpha = 0.12f),
            start = Offset(padX, padY + usableH * 0.5f),
            end = Offset(size.width - padX, padY + usableH * 0.5f),
            strokeWidth = 1.dp.toPx()
        )

        val linePath = Path().apply {
            moveTo(points.first().x, points.first().y)
            for (i in 1 until points.size) {
                lineTo(points[i].x, points[i].y)
            }
        }
        val fillPath = Path().apply {
            addPath(linePath)
            lineTo(points.last().x, size.height - padY)
            lineTo(points.first().x, size.height - padY)
            close()
        }

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(AuroraCyan.copy(alpha = 0.28f), Color.Transparent)
            )
        )
        drawPath(
            path = linePath,
            brush = Brush.horizontalGradient(listOf(AuroraIndigo, AuroraCyan, AuroraTeal)),
            style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        points.forEach { pt ->
            drawCircle(color = AuroraCyan, radius = 4.dp.toPx(), center = pt)
            drawCircle(color = Color.White, radius = 1.8.dp.toPx(), center = pt)
        }
    }
}
