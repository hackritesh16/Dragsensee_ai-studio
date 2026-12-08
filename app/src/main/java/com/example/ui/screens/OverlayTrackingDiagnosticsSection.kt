package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.TrackingSampleEntity
import com.example.overlay.EnemyMovementDirection
import com.example.overlay.LiveOverlayRuntimeSnapshot
import com.example.overlay.ManualTargetCorrection
import com.example.overlay.OverlayServiceStatus
import com.example.overlay.TargetRangeClass
import com.example.ui.components.AuroraGlassCard
import com.example.ui.components.SectionLabel
import com.example.ui.components.TagPill
import com.example.ui.components.TelemetryStatChip
import com.example.ui.theme.AuroraCyan
import com.example.ui.theme.AuroraIndigo
import com.example.ui.theme.AuroraTeal
import com.example.ui.theme.DeepSpaceSurface
import com.example.ui.theme.GlassSurface
import com.example.ui.theme.GlassSurfaceHigh
import com.example.ui.theme.HeadshotCrimson
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.NeckAmber
import com.example.ui.theme.OptimalMint
import com.example.ui.theme.VoidObsidian
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Phase 3 Real-Time Enemy & Crosshair Tracking Diagnostics, Manual Target Correction,
 * and Local Room Sample Log cards for OverlayLabScreen.
 */
@Composable
fun OverlayTrackingDiagnosticsSection(
    runtime: LiveOverlayRuntimeSnapshot,
    recentSamples: List<TrackingSampleEntity>,
    totalSampleCount: Int,
    alignedPairCount: Int,
    onToggleRecordingSamples: (Boolean) -> Unit,
    onUpdateManualCorrection: ((ManualTargetCorrection) -> ManualTargetCorrection) -> Unit,
    onClearManualCorrection: () -> Unit,
    onClearSavedSamples: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        LiveDetectionDiagnosticsCard(runtime = runtime)

        ManualTargetCorrectionCard(
            manualCorrection = runtime.manualCorrection,
            onUpdateManualCorrection = onUpdateManualCorrection,
            onClearManualCorrection = onClearManualCorrection
        )

        LocalTrackingSamplesCard(
            recordingSamples = runtime.recordingSamples,
            sessionSamplesRecorded = runtime.sessionSamplesRecorded,
            totalSampleCount = totalSampleCount,
            alignedPairCount = alignedPairCount,
            recentSamples = recentSamples,
            onToggleRecordingSamples = onToggleRecordingSamples,
            onClearSavedSamples = onClearSavedSamples
        )
    }
}

@Composable
private fun LiveDetectionDiagnosticsCard(runtime: LiveOverlayRuntimeSnapshot) {
    val frame = runtime.lastFrameResult
    val trackingConfPct = (frame.trackingConfidence * 100f).roundToInt()
    val enemyConfPct = (frame.enemyConfidence * 100f).roundToInt()
    val chConfPct = (frame.crosshairConfidence * 100f).roundToInt()

    AuroraGlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("overlay_diagnostics_card"),
        accentColor = AuroraTeal,
        contentPadding = PaddingValues(16.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SectionLabel(text = "Real-Time Tracking & Diagnostics", accent = AuroraTeal)
                Text(
                    text = if (runtime.framesAnalyzed > 0L) {
                        "${runtime.fps.roundToInt()} FPS • ${String.format(Locale.US, "%.1f", frame.processingTimeMs)}ms"
                    } else {
                        "0 FPS • Idle"
                    },
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.sp,
                    color = AuroraCyan
                )
            }

            // Engine & Resolution diagnostic header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = frame.engineName,
                    style = MaterialTheme.typography.labelSmall,
                    color = InkSecondary
                )
                if (runtime.captureWidth > 0 && runtime.captureHeight > 0) {
                    TagPill(
                        text = "${runtime.captureWidth}×${runtime.captureHeight}",
                        color = AuroraIndigo,
                        horizontalPadding = 8.dp
                    )
                }
            }

            // Row 1: Enemy Movement, Range, Tracking Confidence
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TelemetryStatChip(
                    label = "Movement",
                    value = if (frame.enemyDetected) frame.movementDirection.label else "--",
                    accent = when (frame.movementDirection) {
                        EnemyMovementDirection.LEFT, EnemyMovementDirection.RIGHT -> AuroraCyan
                        EnemyMovementDirection.STATIONARY -> OptimalMint
                        EnemyMovementDirection.UNKNOWN -> InkMuted
                    },
                    modifier = Modifier.weight(1f)
                )
                TelemetryStatChip(
                    label = "Range",
                    value = if (frame.enemyDetected) frame.rangeClass.label else "--",
                    accent = when (frame.rangeClass) {
                        TargetRangeClass.SHORT -> HeadshotCrimson
                        TargetRangeClass.MID -> NeckAmber
                        TargetRangeClass.LONG -> AuroraIndigo
                        TargetRangeClass.UNKNOWN -> InkMuted
                    },
                    modifier = Modifier.weight(1f)
                )
                TelemetryStatChip(
                    label = "Confidence",
                    value = if (trackingConfPct > 0) "$trackingConfPct%" else "--",
                    accent = if (trackingConfPct >= 60) OptimalMint else AuroraTeal,
                    modifier = Modifier.weight(1f)
                )
            }

            // Row 2: Crosshair Lock, Enemy Lock, Apparent Size
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TelemetryStatChip(
                    label = "Crosshair",
                    value = if (frame.crosshairDetected) "$chConfPct%" else "--",
                    accent = if (frame.crosshairDetected) AuroraCyan else InkMuted,
                    modifier = Modifier.weight(1f)
                )
                TelemetryStatChip(
                    label = "Enemy Bot",
                    value = if (frame.enemyDetected) "$enemyConfPct%" else "--",
                    accent = if (frame.enemyDetected) OptimalMint else InkMuted,
                    modifier = Modifier.weight(1f)
                )
                val sizeText = frame.detectedEnemyHeightNorm?.let { hNorm ->
                    "${(hNorm * 100f).roundToInt()}% H"
                } ?: "--"
                TelemetryStatChip(
                    label = "Bot Size",
                    value = sizeText,
                    accent = AuroraIndigo,
                    modifier = Modifier.weight(1f)
                )
            }

            // Crosshair-to-Head Alignment Error readout
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(DeepSpaceSurface.copy(alpha = 0.78f))
                    .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(
                                when (runtime.status) {
                                    OverlayServiceStatus.RUNNING -> OptimalMint
                                    OverlayServiceStatus.PAUSED -> NeckAmber
                                    OverlayServiceStatus.ERROR -> HeadshotCrimson
                                    OverlayServiceStatus.IDLE -> InkMuted
                                }
                            )
                    )
                    Text(
                        text = frame.statusNote,
                        style = MaterialTheme.typography.bodySmall,
                        color = InkPrimary,
                        modifier = Modifier.weight(1f)
                    )
                }

                val errX = frame.alignmentErrorX
                val errY = frame.alignmentErrorY
                val errDist = frame.alignmentDistanceNorm
                if (errX != null && errY != null && errDist != null) {
                    Text(
                        text = String.format(
                            Locale.US,
                            "Head vs Crosshair Error: ΔX %+.3f  •  ΔY %+.3f  •  Dist %.3f",
                            errX,
                            errY,
                            errDist
                        ),
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.sp,
                        color = OptimalMint
                    )
                } else {
                    Text(
                        text = "Head vs Crosshair Error: waiting for both crosshair and enemy detection",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.5.sp,
                        color = InkMuted
                    )
                }

                Text(
                    text = String.format(
                        Locale.US,
                        "Visible Crosshair Move: %.3f  •  Screen Motion: %d%%  •  Frames: %d",
                        frame.crosshairMoveNorm,
                        (frame.visibleMovementScore * 100f).roundToInt(),
                        runtime.framesAnalyzed
                    ),
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 10.5.sp,
                    color = InkSecondary
                )
            }
        }
    }
}

@Composable
private fun ManualTargetCorrectionCard(
    manualCorrection: ManualTargetCorrection,
    onUpdateManualCorrection: ((ManualTargetCorrection) -> ManualTargetCorrection) -> Unit,
    onClearManualCorrection: () -> Unit
) {
    AuroraGlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("overlay_manual_correction_card"),
        accentColor = NeckAmber,
        contentPadding = PaddingValues(16.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CenterFocusStrong,
                        contentDescription = null,
                        tint = NeckAmber,
                        modifier = Modifier.size(18.dp)
                    )
                    SectionLabel(text = "Manual Target Correction", accent = NeckAmber)
                }
                Switch(
                    checked = manualCorrection.enabled,
                    onCheckedChange = { enabled ->
                        onUpdateManualCorrection { it.copy(enabled = enabled) }
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = VoidObsidian,
                        checkedTrackColor = NeckAmber,
                        uncheckedThumbColor = InkSecondary,
                        uncheckedTrackColor = GlassSurfaceHigh
                    ),
                    modifier = Modifier.testTag("manual_correction_switch")
                )
            }

            Text(
                text = "When cluttered Training Ground lighting causes auto-detection to miss, enable a manual anchor here or tap FIX on the floating pill to tap directly on the enemy bot.",
                style = MaterialTheme.typography.bodySmall,
                color = InkSecondary
            )

            if (manualCorrection.enabled) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Anchor X", style = MaterialTheme.typography.labelMedium, color = InkSecondary)
                        Text(
                            "${(manualCorrection.anchorX * 100f).roundToInt()}%",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            color = NeckAmber
                        )
                    }
                    Slider(
                        value = manualCorrection.anchorX,
                        onValueChange = { x ->
                            onUpdateManualCorrection { it.copy(enabled = true, anchorX = x.coerceIn(0.08f, 0.92f)) }
                        },
                        valueRange = 0.08f..0.92f,
                        colors = SliderDefaults.colors(
                            thumbColor = NeckAmber,
                            activeTrackColor = NeckAmber,
                            inactiveTrackColor = GlassSurfaceHigh
                        )
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Anchor Y", style = MaterialTheme.typography.labelMedium, color = InkSecondary)
                        Text(
                            "${(manualCorrection.anchorY * 100f).roundToInt()}%",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            color = NeckAmber
                        )
                    }
                    Slider(
                        value = manualCorrection.anchorY,
                        onValueChange = { y ->
                            onUpdateManualCorrection { it.copy(enabled = true, anchorY = y.coerceIn(0.10f, 0.90f)) }
                        },
                        valueRange = 0.10f..0.90f,
                        colors = SliderDefaults.colors(
                            thumbColor = NeckAmber,
                            activeTrackColor = NeckAmber,
                            inactiveTrackColor = GlassSurfaceHigh
                        )
                    )
                }

                OutlinedButton(
                    onClick = onClearManualCorrection,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("manual_correction_clear_button")
                ) {
                    Text("Clear Manual Anchor", color = NeckAmber, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@Composable
private fun LocalTrackingSamplesCard(
    recordingSamples: Boolean,
    sessionSamplesRecorded: Int,
    totalSampleCount: Int,
    alignedPairCount: Int,
    recentSamples: List<TrackingSampleEntity>,
    onToggleRecordingSamples: (Boolean) -> Unit,
    onClearSavedSamples: () -> Unit
) {
    val timeFormatter = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }

    AuroraGlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("overlay_local_samples_card"),
        accentColor = AuroraIndigo,
        contentPadding = PaddingValues(16.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Storage,
                        contentDescription = null,
                        tint = AuroraIndigo,
                        modifier = Modifier.size(18.dp)
                    )
                    SectionLabel(text = "Local Tracking Samples", accent = AuroraIndigo)
                }
                Switch(
                    checked = recordingSamples,
                    onCheckedChange = onToggleRecordingSamples,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = VoidObsidian,
                        checkedTrackColor = AuroraCyan,
                        uncheckedThumbColor = InkSecondary,
                        uncheckedTrackColor = GlassSurfaceHigh
                    ),
                    modifier = Modifier.testTag("record_tracking_samples_switch")
                )
            }

            Text(
                text = "Automatically saves real enemy/crosshair coordinates and timestamps locally for future sensitivity calibration.",
                style = MaterialTheme.typography.bodySmall,
                color = InkSecondary
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TelemetryStatChip(
                    label = "Saved",
                    value = "$totalSampleCount",
                    accent = AuroraCyan,
                    modifier = Modifier.weight(1f)
                )
                TelemetryStatChip(
                    label = "Aligned Pairs",
                    value = "$alignedPairCount",
                    accent = OptimalMint,
                    modifier = Modifier.weight(1f)
                )
                TelemetryStatChip(
                    label = "This Run",
                    value = "$sessionSamplesRecorded",
                    accent = AuroraIndigo,
                    modifier = Modifier.weight(1f)
                )
            }

            if (recentSamples.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(DeepSpaceSurface.copy(alpha = 0.65f))
                        .padding(14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No tracking samples saved yet. Start screen capture in Free Fire Training Ground to record real detections.",
                        style = MaterialTheme.typography.bodySmall,
                        color = InkMuted
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    recentSamples.take(6).forEach { sample ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(GlassSurface.copy(alpha = 0.65f))
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${timeFormatter.format(Date(sample.timestampMs))}  •  ${sample.rangeClass} / ${sample.movementDirection}",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = InkPrimary
                                )
                                val errLabel = if (sample.alignmentErrorX != null && sample.alignmentErrorY != null) {
                                    String.format(
                                        Locale.US,
                                        "ΔX %+.3f  ΔY %+.3f  •  Conf %d%%",
                                        sample.alignmentErrorX,
                                        sample.alignmentErrorY,
                                        (sample.trackingConfidence * 100f).roundToInt()
                                    )
                                } else {
                                    String.format(
                                        Locale.US,
                                        "CH:%s EN:%s  •  Conf %d%%",
                                        if (sample.crosshairDetected) "OK" else "--",
                                        if (sample.enemyDetected) "OK" else "--",
                                        (sample.trackingConfidence * 100f).roundToInt()
                                    )
                                }
                                Text(
                                    text = errLabel,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 10.sp,
                                    color = InkSecondary
                                )
                            }
                            TagPill(
                                text = "GEN ${sample.generalSensitivity}",
                                color = AuroraTeal,
                                horizontalPadding = 7.dp
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(2.dp))
                OutlinedButton(
                    onClick = onClearSavedSamples,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("clear_tracking_samples_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Clear local tracking samples",
                        tint = HeadshotCrimson,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Clear Saved Samples",
                        color = HeadshotCrimson,
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
        }
    }
}
