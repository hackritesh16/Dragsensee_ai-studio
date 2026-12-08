package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.ScreenShare
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.model.AggregateAnalytics
import com.example.core.model.DrillMode
import com.example.core.model.TrainingSession
import com.example.core.model.UserSettings
import com.example.overlay.OverlayServiceStatus
import com.example.ui.components.AuroraBackdrop
import com.example.ui.components.AuroraGlassCard
import com.example.ui.components.AuroraGlowButton
import com.example.ui.components.SectionLabel
import com.example.ui.components.TagPill
import com.example.ui.components.TelemetryStatChip
import com.example.ui.theme.AuroraCyan
import com.example.ui.theme.AuroraIndigo
import com.example.ui.theme.AuroraTeal
import com.example.ui.theme.GlassSurface
import com.example.ui.theme.GlassSurfaceHigh
import com.example.ui.theme.HeadshotCrimson
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.OptimalMint
import com.example.ui.theme.VoidObsidian

@Composable
fun HomeScreen(
    settings: UserSettings,
    analytics: AggregateAnalytics,
    recentSession: TrainingSession?,
    selectedDrillMode: DrillMode,
    overlayStatus: OverlayServiceStatus,
    onSelectDrillMode: (DrillMode) -> Unit,
    onStartTraining: () -> Unit,
    onOpenOverlayLab: () -> Unit,
    onOpenCalibration: () -> Unit,
    onOpenDragAnalysis: (String?) -> Unit,
    onOpenHistory: () -> Unit,
    onOpenSettings: () -> Unit
) {
    var appeared by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { appeared = true }

    AuroraBackdrop(showHeroTexture = true) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 640.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                // Brand Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_dragsense_icon_1796676775805),
                        contentDescription = stringResource(R.string.cd_app_emblem),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(46.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .border(1.dp, AuroraCyan.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "DragSense AI",
                                style = MaterialTheme.typography.headlineMedium,
                                color = InkPrimary
                            )
                            TagPill(text = "CLOUD SYNC", color = AuroraTeal)
                        }
                        Text(
                            text = "Free Fire Aim & Sensitivity Lab",
                            style = MaterialTheme.typography.bodyMedium,
                            color = InkSecondary
                        )
                    }
                    Surface(
                        shape = CircleShape,
                        color = GlassSurface.copy(alpha = 0.85f),
                        border = BorderStroke(1.dp, AuroraCyan.copy(alpha = 0.30f)),
                        modifier = Modifier.size(48.dp)
                    ) {
                        IconButton(
                            onClick = onOpenSettings,
                            modifier = Modifier.testTag("home_top_settings_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Settings,
                                contentDescription = stringResource(R.string.cd_settings),
                                tint = AuroraCyan
                            )
                        }
                    }
                }

                // Hero Sensitivity & Start Training Deck
                AnimatedVisibility(
                    visible = appeared,
                    enter = fadeIn() + slideInVertically(
                        initialOffsetY = { 28 },
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow)
                    )
                ) {
                    AuroraGlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        highlighted = true,
                        accentColor = AuroraCyan,
                        contentPadding = PaddingValues(20.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    SectionLabel(text = "Active Sensitivity Profile")
                                    Text(
                                        text = "General ${settings.generalSensitivity}",
                                        style = MaterialTheme.typography.displayMedium,
                                        color = InkPrimary
                                    )
                                    Text(
                                        text = "RD ${settings.redDotSensitivity}  •  2x ${settings.scope2xSensitivity}  •  4x ${settings.scope4xSensitivity}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = InkSecondary
                                    )
                                }
                                SensitivityRingGauge(
                                    generalSens = settings.generalSensitivity,
                                    modifier = Modifier.size(84.dp)
                                )
                            }

                            // Drill Mode Selector Strip
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = "SELECT LANDSCAPE DRILL",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = InkMuted
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    DrillMode.entries.forEach { mode ->
                                        val isSelected = mode == selectedDrillMode
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(
                                                    if (isSelected) AuroraCyan.copy(alpha = 0.20f)
                                                    else GlassSurface.copy(alpha = 0.6f)
                                                )
                                                .border(
                                                    1.dp,
                                                    if (isSelected) AuroraCyan else Color.White.copy(alpha = 0.12f),
                                                    RoundedCornerShape(12.dp)
                                                )
                                                .clickable { onSelectDrillMode(mode) }
                                                .padding(horizontal = 12.dp, vertical = 8.dp)
                                                .testTag("drill_chip_${mode.name.lowercase()}")
                                        ) {
                                            Text(
                                                text = mode.displayName,
                                                style = MaterialTheme.typography.labelLarge,
                                                color = if (isSelected) AuroraCyan else InkSecondary
                                            )
                                        }
                                    }
                                }
                            }

                            AuroraGlowButton(
                                text = "Start Training  •  ${selectedDrillMode.displayName}",
                                icon = Icons.Rounded.PlayArrow,
                                onClick = onStartTraining,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("home_start_training_button")
                            )
                        }
                    }
                }

                // Live Telemetry Strip
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TelemetryStatChip(
                        label = "Headshot %",
                        value = if (analytics.totalSessions == 0) "--" else "${analytics.overallHeadshotRate}%",
                        accent = if (analytics.overallHeadshotRate >= 60) OptimalMint else AuroraCyan,
                        modifier = Modifier.weight(1f)
                    )
                    TelemetryStatChip(
                        label = "Reaction",
                        value = if (analytics.totalSessions == 0) "--" else "${analytics.avgReactionMs}ms",
                        accent = AuroraTeal,
                        modifier = Modifier.weight(1f)
                    )
                    TelemetryStatChip(
                        label = "Stability",
                        value = if (analytics.totalSessions == 0) "--" else "${analytics.avgConsistencyScore}",
                        accent = AuroraIndigo,
                        modifier = Modifier.weight(1f)
                    )
                }

                // Training Ground Real-Time Screen Analysis & Visual Overlay Banner
                val isOverlayActive = overlayStatus == OverlayServiceStatus.RUNNING ||
                    overlayStatus == OverlayServiceStatus.PAUSED
                AuroraGlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("home_overlay_lab_card"),
                    highlighted = isOverlayActive,
                    accentColor = if (isOverlayActive) OptimalMint else AuroraTeal,
                    onClick = onOpenOverlayLab,
                    contentPadding = PaddingValues(16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    (if (isOverlayActive) OptimalMint else AuroraTeal).copy(alpha = 0.16f)
                                )
                                .border(
                                    1.dp,
                                    (if (isOverlayActive) OptimalMint else AuroraTeal).copy(alpha = 0.42f),
                                    RoundedCornerShape(14.dp)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ScreenShare,
                                contentDescription = null,
                                tint = if (isOverlayActive) OptimalMint else AuroraTeal,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Live Screen Overlay",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = InkPrimary
                                )
                                TagPill(
                                    text = if (isOverlayActive) overlayStatus.label.uppercase() else "TRAINING GROUND",
                                    color = if (isOverlayActive) OptimalMint else AuroraCyan,
                                    horizontalPadding = 8.dp
                                )
                            }
                            Text(
                                text = "Calibrate Fire, Crosshair & Enemy/Head zones with non-blocking MediaProjection capture.",
                                style = MaterialTheme.typography.bodySmall,
                                color = InkSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = null,
                            tint = if (isOverlayActive) OptimalMint else AuroraTeal
                        )
                    }
                }

                // Core Command Modules Grid
                SectionLabel(text = "Training Modules")

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    HomeModuleCard(
                        title = "Sensitivity Calibration",
                        subtitle = "Auto-tune 0–200 scale",
                        badge = "GEN ${settings.generalSensitivity}",
                        icon = Icons.Rounded.Tune,
                        accent = AuroraCyan,
                        onClick = onOpenCalibration,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("home_calibration_card")
                    )
                    HomeModuleCard(
                        title = "Drag Analysis",
                        subtitle = "Curves & AI Coach",
                        badge = "AI READY",
                        icon = Icons.Rounded.Insights,
                        accent = AuroraTeal,
                        onClick = { onOpenDragAnalysis(recentSession?.id) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("home_drag_analysis_card")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    HomeModuleCard(
                        title = "History",
                        subtitle = "Offline session logs",
                        badge = "${analytics.totalSessions} RUNS",
                        icon = Icons.Rounded.History,
                        accent = AuroraIndigo,
                        onClick = onOpenHistory,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("home_history_card")
                    )
                    HomeModuleCard(
                        title = "Settings",
                        subtitle = "HUD & sensitivity lab",
                        badge = "BTN ${settings.fireButtonSizePercent}%",
                        icon = Icons.Rounded.Settings,
                        accent = Color(0xFF93C5FD),
                        onClick = onOpenSettings,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("home_settings_card")
                    )
                }

                // Latest Session Spotlight or First-Run Onboarding Card
                if (recentSession != null) {
                    AuroraGlassCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("home_latest_session_card"),
                        accentColor = AuroraTeal,
                        onClick = { onOpenDragAnalysis(recentSession.id) }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(AuroraTeal.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = AuroraTeal
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Latest: ${recentSession.drillMode.displayName}",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = InkPrimary
                                )
                                Text(
                                    text = "${recentSession.headshotRatePercent}% HS  •  ${recentSession.avgReactionMs}ms  •  Score ${recentSession.consistencyScore}/100",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = InkSecondary
                                )
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                contentDescription = null,
                                tint = AuroraTeal
                            )
                        }
                    }
                } else {
                    AuroraGlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        accentColor = AuroraIndigo,
                        onClick = onOpenCalibration
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(AuroraCyan.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.GpsFixed,
                                    contentDescription = null,
                                    tint = AuroraCyan
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Calibrate Before Your First Drill",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = InkPrimary
                                )
                                Text(
                                    text = "Swipe 6 head-lock drags to measure your natural thumb speed and dial in your 0–200 sensitivity.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = InkSecondary
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun HomeModuleCard(
    title: String,
    subtitle: String,
    badge: String,
    icon: ImageVector,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    AuroraGlassCard(
        modifier = modifier.height(152.dp),
        accentColor = accent,
        onClick = onClick,
        contentPadding = PaddingValues(16.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .background(accent.copy(alpha = 0.16f))
                        .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(13.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(22.dp)
                    )
                }
                TagPill(text = badge, color = accent, horizontalPadding = 8.dp)
            }

            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = InkPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = InkSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun SensitivityRingGauge(
    generalSens: Int,
    modifier: Modifier = Modifier
) {
    val progress = (generalSens / 200f).coerceIn(0.05f, 1f)
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = 7.dp.toPx()
            val inset = stroke / 2f
            val arcSize = Size(size.width - stroke, size.height - stroke)

            drawArc(
                color = GlassSurfaceHigh,
                startAngle = 135f,
                sweepAngle = 270f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
            drawArc(
                brush = Brush.sweepGradient(
                    colors = listOf(AuroraIndigo, AuroraCyan, AuroraTeal, AuroraCyan)
                ),
                startAngle = 135f,
                sweepAngle = 270f * progress,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "$generalSens",
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 20.sp,
                color = AuroraCyan
            )
            Text(
                text = "/200",
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 10.sp,
                color = InkMuted
            )
        }
    }
}
