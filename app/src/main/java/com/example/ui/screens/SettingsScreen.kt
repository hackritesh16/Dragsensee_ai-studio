package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.model.CrosshairStyle
import com.example.core.model.UserSettings
import com.example.ui.components.AuroraBackdrop
import com.example.ui.components.AuroraGlassCard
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
import com.example.ui.theme.VoidObsidian
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    settings: UserSettings,
    userDisplayName: String,
    userEmail: String,
    onUpdateSettings: ((UserSettings) -> UserSettings) -> Unit,
    onResetDefaults: () -> Unit,
    onClearHistory: () -> Unit,
    onSignOut: () -> Unit,
    onBack: () -> Unit
) {
    var showClearDialog by remember { mutableStateOf(false) }

    AuroraBackdrop {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            AuroraTopBar(
                title = "Settings",
                subtitle = "HUD, Sensitivity & Cloud Sync",
                onBack = onBack,
                trailingAction = {
                    TagPill(text = "FIRESTORE", color = AuroraTeal)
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
                    // Google Account & Firestore Cloud Sync Card
                    AuroraGlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        accentColor = OptimalMint,
                        contentPadding = PaddingValues(16.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(OptimalMint.copy(alpha = 0.16f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AccountCircle,
                                        contentDescription = null,
                                        tint = OptimalMint,
                                        modifier = Modifier.size(26.dp)
                                    )
                                }
                                Column {
                                    Text(
                                        text = userDisplayName,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = InkPrimary
                                    )
                                    Text(
                                        text = userEmail.ifBlank { "Google Account Synced" },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = InkSecondary
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = GlassSurface,
                                border = BorderStroke(1.dp, AuroraCyan.copy(alpha = 0.35f)),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable(onClick = onSignOut)
                                    .testTag("settings_sign_out_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.Logout,
                                        contentDescription = "Sign out",
                                        tint = AuroraCyan,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "Sign Out",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = InkPrimary
                                    )
                                }
                            }
                        }
                    }

                    // Free Fire 0-200 Sensitivity Matrix Card
                    AuroraGlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        highlighted = true,
                        accentColor = AuroraCyan,
                        contentPadding = PaddingValues(18.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            SectionLabel(text = "Free Fire Sensitivity (0–200)")

                            SensitivitySliderRow(
                                label = "General",
                                value = settings.generalSensitivity,
                                accent = AuroraCyan,
                                testTag = "slider_general_sens",
                                onValueChange = { v -> onUpdateSettings { it.copy(generalSensitivity = v) } }
                            )
                            SensitivitySliderRow(
                                label = "Red Dot",
                                value = settings.redDotSensitivity,
                                accent = AuroraTeal,
                                testTag = "slider_red_dot_sens",
                                onValueChange = { v -> onUpdateSettings { it.copy(redDotSensitivity = v) } }
                            )
                            SensitivitySliderRow(
                                label = "2x Scope",
                                value = settings.scope2xSensitivity,
                                accent = AuroraIndigo,
                                testTag = "slider_2x_sens",
                                onValueChange = { v -> onUpdateSettings { it.copy(scope2xSensitivity = v) } }
                            )
                            SensitivitySliderRow(
                                label = "4x Scope",
                                value = settings.scope4xSensitivity,
                                accent = Color(0xFF93C5FD),
                                testTag = "slider_4x_sens",
                                onValueChange = { v -> onUpdateSettings { it.copy(scope4xSensitivity = v) } }
                            )
                            SensitivitySliderRow(
                                label = "Sniper Scope",
                                value = settings.sniperSensitivity,
                                accent = InkSecondary,
                                testTag = "slider_sniper_sens",
                                onValueChange = { v -> onUpdateSettings { it.copy(sniperSensitivity = v) } }
                            )
                        }
                    }

                    // HUD Fire Button & Crosshair Style
                    AuroraGlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        accentColor = AuroraTeal,
                        contentPadding = PaddingValues(18.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            SectionLabel(text = "Fire Button & Reticle HUD", accent = AuroraTeal)

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Fire Button Scale: ${settings.fireButtonSizePercent}%",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = InkPrimary
                                    )
                                    Text(
                                        text = "Smaller buttons (42–55%) often allow longer upward drag travel.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = InkSecondary
                                    )
                                }
                                val previewDiameter = (40f + (settings.fireButtonSizePercent - 36) * 0.45f).dp
                                Box(
                                    modifier = Modifier
                                        .size(64.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(DeepSpaceSurface),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(previewDiameter)
                                            .clip(CircleShape)
                                            .background(AuroraCyan.copy(alpha = 0.25f))
                                            .border(1.5.dp, AuroraCyan, CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.GpsFixed,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }

                            Slider(
                                value = settings.fireButtonSizePercent.toFloat(),
                                onValueChange = { v ->
                                    onUpdateSettings { it.copy(fireButtonSizePercent = v.roundToInt().coerceIn(36, 80)) }
                                },
                                valueRange = 36f..80f,
                                colors = SliderDefaults.colors(
                                    thumbColor = AuroraTeal,
                                    activeTrackColor = AuroraTeal,
                                    inactiveTrackColor = GlassSurface
                                ),
                                modifier = Modifier.testTag("slider_fire_button_size")
                            )

                            Text(
                                text = "CROSSHAIR STYLE",
                                style = MaterialTheme.typography.labelSmall,
                                color = InkMuted
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CrosshairStyle.entries.forEach { style ->
                                    val selected = settings.crosshairStyle == style
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(
                                                if (selected) AuroraCyan.copy(alpha = 0.20f)
                                                else DeepSpaceSurface.copy(alpha = 0.7f)
                                            )
                                            .border(
                                                1.dp,
                                                if (selected) AuroraCyan else Color.White.copy(alpha = 0.14f),
                                                RoundedCornerShape(12.dp)
                                            )
                                            .clickable {
                                                onUpdateSettings { it.copy(crosshairStyle = style) }
                                            }
                                            .padding(vertical = 12.dp, horizontal = 6.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = style.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (selected) AuroraCyan else InkSecondary,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Ergonomics & Training Mode Preferences
                    AuroraGlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        accentColor = AuroraIndigo,
                        contentPadding = PaddingValues(18.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            SectionLabel(text = "Training Arena Controls", accent = AuroraIndigo)

                            SettingsToggleRow(
                                title = "Auto-Landscape Training Mode",
                                subtitle = "Rotate automatically to landscape when entering drills",
                                checked = settings.autoLandscapeTraining,
                                onCheckedChange = { enabled ->
                                    onUpdateSettings { it.copy(autoLandscapeTraining = enabled) }
                                }
                            )
                            SettingsToggleRow(
                                title = "Haptic Headshot Feedback",
                                subtitle = "Tactile vibration pulse on drag hits and calibration snaps",
                                checked = settings.hapticsEnabled,
                                onCheckedChange = { enabled ->
                                    onUpdateSettings { it.copy(hapticsEnabled = enabled) }
                                }
                            )
                            SettingsToggleRow(
                                title = "Show Live Drag Trail Overlay",
                                subtitle = "Render luminous cyan thumb curve in real time",
                                checked = settings.showDragTrailOverlay,
                                onCheckedChange = { enabled ->
                                    onUpdateSettings { it.copy(showDragTrailOverlay = enabled) }
                                }
                            )
                            SettingsToggleRow(
                                title = "Left-Handed Fire Button",
                                subtitle = "Mirror drag fire button to the bottom-left corner",
                                checked = settings.leftHandedFireButton,
                                onCheckedChange = { enabled ->
                                    onUpdateSettings { it.copy(leftHandedFireButton = enabled) }
                                }
                            )

                            Column {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "Target Strafe Speed",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = InkPrimary
                                    )
                                    Text(
                                        text = "${"%.1f".format(settings.targetSpeedMultiplier)}x",
                                        fontFamily = JetBrainsMonoFontFamily,
                                        color = AuroraCyan,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Slider(
                                    value = settings.targetSpeedMultiplier,
                                    onValueChange = { v ->
                                        onUpdateSettings { it.copy(targetSpeedMultiplier = (v * 10).roundToInt() / 10f) }
                                    },
                                    valueRange = 0.6f..1.6f,
                                    colors = SliderDefaults.colors(
                                        thumbColor = AuroraIndigo,
                                        activeTrackColor = AuroraIndigo,
                                        inactiveTrackColor = GlassSurface
                                    )
                                )
                            }
                        }
                    }

                    // Offline Data Management
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = GlassSurface.copy(alpha = 0.85f),
                            border = BorderStroke(1.dp, AuroraCyan.copy(alpha = 0.30f)),
                            modifier = Modifier
                                .weight(1f)
                                .height(52.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .clickable(onClick = onResetDefaults)
                                .testTag("settings_reset_defaults_button")
                        ) {
                            Row(
                                modifier = Modifier.fillMaxSize(),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.RestartAlt, null, tint = AuroraCyan, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.size(6.dp))
                                Text("Reset Sens", style = MaterialTheme.typography.labelLarge, color = InkPrimary)
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = HeadshotCrimson.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, HeadshotCrimson.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .weight(1f)
                                .height(52.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { showClearDialog = true }
                                .testTag("settings_clear_history_button")
                        ) {
                            Row(
                                modifier = Modifier.fillMaxSize(),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.DeleteForever, null, tint = HeadshotCrimson, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.size(6.dp))
                                Text("Clear Logs", style = MaterialTheme.typography.labelLarge, color = HeadshotCrimson)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            containerColor = DeepSpaceSurface,
            titleContentColor = InkPrimary,
            textContentColor = InkSecondary,
            title = { Text("Clear Offline Logs?") },
            text = { Text("This deletes all saved training sessions and calibration records stored on this device. Your active sensitivity sliders will be kept.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onClearHistory()
                        showClearDialog = false
                    }
                ) {
                    Text("Delete All", color = HeadshotCrimson, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) {
                    Text("Cancel", color = AuroraCyan)
                }
            }
        )
    }
}

@Composable
private fun SensitivitySliderRow(
    label: String,
    value: Int,
    accent: Color,
    testTag: String,
    onValueChange: (Int) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = label, style = MaterialTheme.typography.titleMedium, color = InkPrimary)
            Text(
                text = "$value",
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                color = accent
            )
        }
        Slider(
            value = value.toFloat(),
            onValueChange = { onValueChange(it.roundToInt().coerceIn(0, 200)) },
            valueRange = 0f..200f,
            colors = SliderDefaults.colors(
                thumbColor = accent,
                activeTrackColor = accent,
                inactiveTrackColor = DeepSpaceSurface
            ),
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(text = title, style = MaterialTheme.typography.titleMedium, color = InkPrimary)
            Text(text = subtitle, style = MaterialTheme.typography.bodyMedium, color = InkSecondary)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = VoidObsidian,
                checkedTrackColor = AuroraCyan,
                uncheckedThumbColor = InkSecondary,
                uncheckedTrackColor = DeepSpaceSurface
            )
        )
    }
}
