package com.example.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.ScreenShare
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.model.UserSettings
import com.example.overlay.EditableZoneType
import com.example.overlay.LiveOverlayRuntimeSnapshot
import com.example.overlay.OverlayCalibrationConfig
import com.example.overlay.OverlayCalibrationStore
import com.example.overlay.OverlayRuntimeState
import com.example.overlay.OverlayServiceStatus
import com.example.overlay.ScreenAnalysisService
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
import com.example.ui.theme.GlassSurfaceHigh
import com.example.ui.theme.HeadshotCrimson
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.NeckAmber
import com.example.ui.theme.OptimalMint
import com.example.ui.theme.VoidObsidian
import kotlin.math.min
import kotlin.math.roundToInt

@Composable
fun OverlayLabScreen(
    settings: UserSettings,
    onApplyGeneralSensitivity: (Int) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    LaunchedEffect(Unit) {
        val loaded = OverlayCalibrationStore.ensureLoaded(context)
        if (loaded.lastSavedTimestampMs == 0L && settings.generalSensitivity in 0..200) {
            OverlayCalibrationStore.save(
                context,
                loaded.copy(generalSensitivity = settings.generalSensitivity)
            )
        }
    }

    val savedConfig by OverlayCalibrationStore.config.collectAsStateWithLifecycle()
    val runtime by OverlayRuntimeState.snapshot.collectAsStateWithLifecycle()

    var draftConfig by remember(savedConfig) { mutableStateOf(savedConfig) }
    var sensText by remember(savedConfig.generalSensitivity) {
        mutableStateOf(savedConfig.generalSensitivity.toString())
    }
    var selectedZone by remember { mutableStateOf(EditableZoneType.FIRE_BUTTON) }
    var feedbackMessage by remember { mutableStateOf<String?>(null) }

    var hasOverlayPermission by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    var hasNotificationPermission by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
        )
    }

    // Re-check overlay & notification permissions whenever user returns from Android Settings
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasOverlayPermission = Settings.canDrawOverlays(context)
                hasNotificationPermission = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                    ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.POST_NOTIFICATIONS
                    ) == PackageManager.PERMISSION_GRANTED
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotificationPermission = granted
        feedbackMessage = if (granted) {
            "Notification permission granted for foreground status."
        } else {
            "Notifications declined; overlay still works while active."
        }
    }

    val mediaProjectionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            OverlayCalibrationStore.save(context, draftConfig)
            ScreenAnalysisService.startCapture(context, result.resultCode, data)
            feedbackMessage = "Screen capture & non-blocking overlay started. Switch to Free Fire Training Ground."
        } else {
            feedbackMessage = "Screen capture permission was cancelled."
        }
    }

    fun launchScreenCaptureFlow() {
        if (!Settings.canDrawOverlays(context)) {
            hasOverlayPermission = false
            feedbackMessage = "Grant 'Display over other apps' first so the transparent zone overlay can appear."
            openOverlaySettings(context)
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotificationPermission) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        val projectionManager =
            context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        mediaProjectionLauncher.launch(projectionManager.createScreenCaptureIntent())
    }

    fun applyDraftLive(updated: OverlayCalibrationConfig) {
        draftConfig = updated
        // Push immediately to store when service is running so overlay moves smoothly in real time
        if (runtime.status == OverlayServiceStatus.RUNNING || runtime.status == OverlayServiceStatus.PAUSED) {
            OverlayCalibrationStore.save(context, updated)
        }
    }

    AuroraBackdrop {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            AuroraTopBar(
                title = "Training Ground Overlay",
                subtitle = "Real-time screen analysis & zone calibration",
                onBack = onBack,
                trailingAction = {
                    val statusColor = when (runtime.status) {
                        OverlayServiceStatus.RUNNING -> OptimalMint
                        OverlayServiceStatus.PAUSED -> NeckAmber
                        OverlayServiceStatus.ERROR -> HeadshotCrimson
                        OverlayServiceStatus.IDLE -> AuroraCyan
                    }
                    TagPill(text = runtime.status.label.uppercase(), color = statusColor)
                }
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 660.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // 1. Start Training / Screen Capture & Overlay Control Deck
                OverlaySessionControlCard(
                    runtime = runtime,
                    hasOverlayPermission = hasOverlayPermission,
                    hasNotificationPermission = hasNotificationPermission,
                    feedbackMessage = feedbackMessage,
                    onRequestOverlayPermission = { openOverlaySettings(context) },
                    onRequestNotificationPermission = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    },
                    onStartTraining = { launchScreenCaptureFlow() },
                    onTogglePause = { ScreenAnalysisService.togglePause(context) },
                    onStopTraining = {
                        ScreenAnalysisService.stopCapture(context)
                        feedbackMessage = "Screen analysis and overlay stopped."
                    }
                )

                // 2. Real-Time Frame Analysis Readout (No Fake Data)
                LiveAnalysisTelemetryCard(runtime = runtime)

                // 3. Interactive 3-Zone Calibration Canvas + Fine Controls
                AuroraGlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    accentColor = AuroraCyan,
                    contentPadding = PaddingValues(16.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SectionLabel(text = "Detection Zone Calibration")
                            TagPill(text = "DRAG OR SLIDE", color = AuroraTeal)
                        }

                        Text(
                            text = "Select a zone below and drag on the 16:9 Training Ground preview to match your Free Fire HUD.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = InkSecondary
                        )

                        // Zone selector chips
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            EditableZoneType.entries.forEach { zone ->
                                val selected = zone == selectedZone
                                val accent = when (zone) {
                                    EditableZoneType.FIRE_BUTTON -> AuroraCyan
                                    EditableZoneType.CROSSHAIR -> AuroraTeal
                                    EditableZoneType.ENEMY -> HeadshotCrimson
                                }
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(
                                            if (selected) accent.copy(alpha = 0.20f)
                                            else GlassSurface.copy(alpha = 0.65f)
                                        )
                                        .border(
                                            1.dp,
                                            if (selected) accent else Color.White.copy(alpha = 0.12f),
                                            RoundedCornerShape(12.dp)
                                        )
                                        .clickable { selectedZone = zone }
                                        .padding(vertical = 10.dp, horizontal = 6.dp)
                                        .testTag("zone_tab_${zone.name.lowercase()}"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = zone.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (selected) accent else InkSecondary,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1
                                    )
                                }
                            }
                        }

                        // Interactive 16:9 HUD Calibration Canvas
                        InteractiveZoneCalibrationCanvas(
                            config = draftConfig,
                            selectedZone = selectedZone,
                            onDragSelectedZone = { dxNorm, dyNorm ->
                                val updated = when (selectedZone) {
                                    EditableZoneType.FIRE_BUTTON -> draftConfig.copy(
                                        fireButtonZone = draftConfig.fireButtonZone.copy(
                                            centerX = (draftConfig.fireButtonZone.centerX + dxNorm).coerceIn(0.06f, 0.94f),
                                            centerY = (draftConfig.fireButtonZone.centerY + dyNorm).coerceIn(0.08f, 0.92f)
                                        )
                                    )
                                    EditableZoneType.CROSSHAIR -> draftConfig.copy(
                                        crosshairZone = draftConfig.crosshairZone.copy(
                                            centerX = (draftConfig.crosshairZone.centerX + dxNorm).coerceIn(0.10f, 0.90f),
                                            centerY = (draftConfig.crosshairZone.centerY + dyNorm).coerceIn(0.10f, 0.90f)
                                        )
                                    )
                                    EditableZoneType.ENEMY -> draftConfig.copy(
                                        enemyZone = draftConfig.enemyZone.copy(
                                            centerX = (draftConfig.enemyZone.centerX + dxNorm).coerceIn(0.10f, 0.90f),
                                            centerY = (draftConfig.enemyZone.centerY + dyNorm).coerceIn(0.14f, 0.86f)
                                        )
                                    )
                                }
                                applyDraftLive(updated)
                            }
                        )

                        // Fine-tune sliders for the active zone
                        ZoneFineTuneSliders(
                            config = draftConfig,
                            selectedZone = selectedZone,
                            onUpdate = ::applyDraftLive
                        )
                    }
                }

                // 4. Overlay Appearance & Pass-Through Controls
                AuroraGlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    accentColor = AuroraTeal,
                    contentPadding = PaddingValues(16.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        SectionLabel(text = "Transparent Overlay Visuals", accent = AuroraTeal)

                        CompactCalibrationSlider(
                            label = "Overlay Opacity",
                            valueText = "${(draftConfig.overlayOpacity * 100f).roundToInt()}%",
                            value = draftConfig.overlayOpacity,
                            valueRange = 0.20f..0.95f,
                            accent = AuroraTeal,
                            onValueChange = { applyDraftLive(draftConfig.copy(overlayOpacity = it)) }
                        )

                        CompactCalibrationSlider(
                            label = "Line & Circle Stroke",
                            valueText = String.format("%.1f dp", draftConfig.strokeWidthDp),
                            value = draftConfig.strokeWidthDp,
                            valueRange = 1.0f..4.5f,
                            accent = AuroraCyan,
                            onValueChange = { applyDraftLive(draftConfig.copy(strokeWidthDp = it)) }
                        )

                        OverlayToggleRow(
                            label = "Transparent Alignment Guide Lines",
                            checked = draftConfig.showGuideLines,
                            onCheckedChange = { applyDraftLive(draftConfig.copy(showGuideLines = it)) }
                        )
                        OverlayToggleRow(
                            label = "Fire Button Circle",
                            checked = draftConfig.showFireZone,
                            onCheckedChange = { applyDraftLive(draftConfig.copy(showFireZone = it)) }
                        )
                        OverlayToggleRow(
                            label = "Crosshair Tracking Circle",
                            checked = draftConfig.showCrosshairZone,
                            onCheckedChange = { applyDraftLive(draftConfig.copy(showCrosshairZone = it)) }
                        )
                        OverlayToggleRow(
                            label = "Enemy Box & Head Circle",
                            checked = draftConfig.showEnemyZone,
                            onCheckedChange = { applyDraftLive(draftConfig.copy(showEnemyZone = it)) }
                        )
                    }
                }

                // 5. General Sensitivity (0-200) Input & Local Calibration Save
                AuroraGlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    highlighted = true,
                    accentColor = AuroraIndigo,
                    contentPadding = PaddingValues(16.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SectionLabel(text = "General Sensitivity (0–200)", accent = AuroraIndigo)
                            TagPill(text = "LOCAL SAVE", color = AuroraIndigo)
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            OutlinedTextField(
                                value = sensText,
                                onValueChange = { raw ->
                                    val digits = raw.filter { it.isDigit() }.take(3)
                                    sensText = digits
                                    val parsed = digits.toIntOrNull()
                                    if (parsed != null) {
                                        val clamped = parsed.coerceIn(0, 200)
                                        draftConfig = draftConfig.copy(generalSensitivity = clamped)
                                    }
                                },
                                label = { Text("General (0–200)") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = AuroraCyan,
                                    unfocusedBorderColor = Color.White.copy(alpha = 0.22f),
                                    focusedLabelColor = AuroraCyan,
                                    unfocusedLabelColor = InkSecondary,
                                    focusedTextColor = InkPrimary,
                                    unfocusedTextColor = InkPrimary,
                                    cursorColor = AuroraCyan
                                ),
                                modifier = Modifier
                                    .width(150.dp)
                                    .testTag("overlay_general_sens_input")
                            )

                            Column(modifier = Modifier.weight(1f)) {
                                Slider(
                                    value = draftConfig.generalSensitivity.toFloat(),
                                    onValueChange = { v ->
                                        val rounded = v.roundToInt().coerceIn(0, 200)
                                        draftConfig = draftConfig.copy(generalSensitivity = rounded)
                                        sensText = rounded.toString()
                                    },
                                    valueRange = 0f..200f,
                                    colors = SliderDefaults.colors(
                                        thumbColor = AuroraCyan,
                                        activeTrackColor = AuroraCyan,
                                        inactiveTrackColor = GlassSurfaceHigh
                                    ),
                                    modifier = Modifier.testTag("overlay_general_sens_slider")
                                )
                                Text(
                                    text = "Current: ${draftConfig.generalSensitivity} / 200",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = InkSecondary
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            AuroraGlowButton(
                                text = "Save Calibration",
                                icon = Icons.Rounded.Save,
                                onClick = {
                                    val clamped = (sensText.toIntOrNull() ?: draftConfig.generalSensitivity)
                                        .coerceIn(0, 200)
                                    val toSave = draftConfig.copy(generalSensitivity = clamped)
                                    val saved = OverlayCalibrationStore.save(context, toSave)
                                    draftConfig = saved
                                    sensText = saved.generalSensitivity.toString()
                                    onApplyGeneralSensitivity(saved.generalSensitivity)
                                    feedbackMessage = "Saved all 3 zones and General Sensitivity (${saved.generalSensitivity}) locally."
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("overlay_save_calibration_button")
                            )

                            OutlinedButton(
                                onClick = {
                                    val reset = OverlayCalibrationStore.resetZonesToDefaults(context)
                                    draftConfig = reset
                                    sensText = reset.generalSensitivity.toString()
                                    feedbackMessage = "Detection zones reset to Free Fire landscape defaults."
                                },
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .height(52.dp)
                                    .testTag("overlay_reset_zones_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.RestartAlt,
                                    contentDescription = "Reset zones",
                                    tint = InkSecondary
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Reset", color = InkSecondary)
                            }
                        }
                    }
                }

                // 6. Fair-Play & Technical Transparency Card
                AuroraGlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    accentColor = OptimalMint,
                    contentPadding = PaddingValues(14.dp)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = null,
                            tint = OptimalMint,
                            modifier = Modifier.size(22.dp)
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "100% Manual Practice & Transparent Capture",
                                style = MaterialTheme.typography.titleSmall,
                                color = InkPrimary
                            )
                            Text(
                                text = "All aiming, dragging, and firing stay fully manual. The visual overlay is non-blocking (pass-through) and never injects touches or modifies game memory. Screen capture analyzes visible frame pixels only—it cannot read raw finger speed from another app.",
                                style = MaterialTheme.typography.bodySmall,
                                color = InkSecondary
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun OverlaySessionControlCard(
    runtime: LiveOverlayRuntimeSnapshot,
    hasOverlayPermission: Boolean,
    hasNotificationPermission: Boolean,
    feedbackMessage: String?,
    onRequestOverlayPermission: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onStartTraining: () -> Unit,
    onTogglePause: () -> Unit,
    onStopTraining: () -> Unit
) {
    val isActive = runtime.status == OverlayServiceStatus.RUNNING ||
        runtime.status == OverlayServiceStatus.PAUSED

    AuroraGlassCard(
        modifier = Modifier.fillMaxWidth(),
        highlighted = true,
        accentColor = if (isActive) OptimalMint else AuroraCyan,
        contentPadding = PaddingValues(16.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SectionLabel(
                    text = "Screen Capture & Floating Overlay",
                    accent = if (isActive) OptimalMint else AuroraCyan
                )
                TagPill(
                    text = if (isActive) "FLOATING PILL ON" else "MEDIAPROJECTION",
                    color = if (isActive) OptimalMint else AuroraCyan
                )
            }

            // Permission status rows
            PermissionStatusRow(
                icon = Icons.Rounded.Layers,
                title = "Display Over Other Apps",
                subtitle = if (hasOverlayPermission) {
                    "Granted • non-blocking overlay ready"
                } else {
                    "Required for transparent Training Ground overlay"
                },
                granted = hasOverlayPermission,
                actionLabel = "Allow",
                onAction = onRequestOverlayPermission,
                testTag = "overlay_permission_button"
            )

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                PermissionStatusRow(
                    icon = Icons.Rounded.NotificationsActive,
                    title = "Foreground Service Notification",
                    subtitle = if (hasNotificationPermission) {
                        "Granted • quick Start/Stop notification enabled"
                    } else {
                        "Recommended for live capture status notification"
                    },
                    granted = hasNotificationPermission,
                    actionLabel = "Grant",
                    onAction = onRequestNotificationPermission,
                    testTag = "notification_permission_button"
                )
            }

            if (!isActive) {
                AuroraGlowButton(
                    text = "Start Training (Screen Capture + Overlay)",
                    icon = Icons.Rounded.ScreenShare,
                    onClick = onStartTraining,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("overlay_start_training_button")
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AuroraGlowButton(
                        text = if (runtime.analysisEnabled) "Pause Analysis" else "Resume Analysis",
                        icon = if (runtime.analysisEnabled) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        accentColor = if (runtime.analysisEnabled) NeckAmber else OptimalMint,
                        onClick = onTogglePause,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("overlay_toggle_pause_button")
                    )
                    Button(
                        onClick = onStopTraining,
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = HeadshotCrimson.copy(alpha = 0.22f),
                            contentColor = HeadshotCrimson
                        ),
                        modifier = Modifier
                            .height(52.dp)
                            .testTag("overlay_stop_training_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Stop,
                            contentDescription = "Stop overlay",
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Stop", fontWeight = FontWeight.Bold)
                    }
                }
            }

            val message = runtime.errorMessage ?: feedbackMessage
            if (!message.isNullOrBlank()) {
                val isError = runtime.errorMessage != null
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isError) HeadshotCrimson else AuroraTeal
                )
            }
        }
    }
}

@Composable
private fun PermissionStatusRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    granted: Boolean,
    actionLabel: String,
    onAction: () -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(GlassSurface.copy(alpha = 0.62f))
            .border(
                1.dp,
                if (granted) OptimalMint.copy(alpha = 0.35f) else NeckAmber.copy(alpha = 0.35f),
                RoundedCornerShape(14.dp)
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = if (granted) Icons.Rounded.CheckCircle else icon,
            contentDescription = null,
            tint = if (granted) OptimalMint else NeckAmber,
            modifier = Modifier.size(22.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = InkPrimary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = InkSecondary
            )
        }
        if (!granted) {
            OutlinedButton(
                onClick = onAction,
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier.testTag(testTag)
            ) {
                Text(actionLabel, color = AuroraCyan, style = MaterialTheme.typography.labelMedium)
            }
        } else {
            TagPill(text = "READY", color = OptimalMint)
        }
    }
}

@Composable
private fun LiveAnalysisTelemetryCard(runtime: LiveOverlayRuntimeSnapshot) {
    val frame = runtime.lastFrameResult
    val movePct = (frame.visibleMovementScore * 100f).roundToInt()

    AuroraGlassCard(
        modifier = Modifier.fillMaxWidth(),
        accentColor = AuroraTeal,
        contentPadding = PaddingValues(16.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SectionLabel(text = "Live Screen-Frame Status", accent = AuroraTeal)
                Text(
                    text = if (runtime.framesAnalyzed > 0L) {
                        "${runtime.fps.roundToInt()} FPS • ${runtime.framesAnalyzed} frames"
                    } else {
                        "No frames yet"
                    },
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.sp,
                    color = InkSecondary
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TelemetryStatChip(
                    label = "Crosshair",
                    value = if (frame.crosshairDetected) "FOUND" else "--",
                    accent = if (frame.crosshairDetected) AuroraCyan else InkMuted,
                    modifier = Modifier.weight(1f)
                )
                TelemetryStatChip(
                    label = "Enemy/Head",
                    value = if (frame.enemyDetected) "FOUND" else "--",
                    accent = if (frame.enemyDetected) OptimalMint else InkMuted,
                    modifier = Modifier.weight(1f)
                )
                TelemetryStatChip(
                    label = "Screen Move",
                    value = if (runtime.framesAnalyzed > 0L) "$movePct%" else "--",
                    accent = AuroraTeal,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(DeepSpaceSurface.copy(alpha = 0.72f))
                    .padding(horizontal = 12.dp, vertical = 9.dp),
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

            if (frame.enemyDetected && frame.detectedHeadX != null && frame.detectedHeadY != null) {
                Text(
                    text = String.format(
                        "Detected Head: (%.2f, %.2f)  •  Head Vertical Delta: %+.3f",
                        frame.detectedHeadX,
                        frame.detectedHeadY,
                        frame.headDeltaYNormalized ?: 0f
                    ),
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.sp,
                    color = OptimalMint
                )
            }
        }
    }
}

@Composable
private fun InteractiveZoneCalibrationCanvas(
    config: OverlayCalibrationConfig,
    selectedZone: EditableZoneType,
    onDragSelectedZone: (dxNorm: Float, dyNorm: Float) -> Unit
) {
    val dashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f) }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .clip(RoundedCornerShape(16.dp))
            .background(VoidObsidian)
            .border(1.dp, AuroraCyan.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
            .pointerInput(selectedZone) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    val w = size.width.toFloat().coerceAtLeast(1f)
                    val h = size.height.toFloat().coerceAtLeast(1f)
                    onDragSelectedZone(dragAmount.x / w, dragAmount.y / h)
                }
            }
            .testTag("overlay_zone_calibration_canvas")
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val minDim = min(w, h)

            // Subtle landscape HUD reference grid
            val gridColor = Color.White.copy(alpha = 0.06f)
            for (i in 1..7) {
                val gx = w * (i / 8f)
                drawLine(gridColor, Offset(gx, 0f), Offset(gx, h), strokeWidth = 1f)
            }
            for (j in 1..3) {
                val gy = h * (j / 4f)
                drawLine(gridColor, Offset(0f, gy), Offset(w, gy), strokeWidth = 1f)
            }

            val fireCenter = Offset(config.fireButtonZone.centerX * w, config.fireButtonZone.centerY * h)
            val fireR = config.fireButtonZone.radiusFraction * minDim
            val chCenter = Offset(config.crosshairZone.centerX * w, config.crosshairZone.centerY * h)
            val chR = config.crosshairZone.radiusFraction * minDim
            val enemyCx = config.enemyZone.centerX * w
            val enemyCy = config.enemyZone.centerY * h
            val enemyW = config.enemyZone.widthFraction * w
            val enemyH = config.enemyZone.heightFraction * h
            val headCenter = Offset(enemyCx, config.enemyZone.headCenterY * h)
            val headR = config.enemyZone.headRadiusFraction * minDim

            val strokePx = config.strokeWidthDp.dp.toPx()
            val alpha = config.overlayOpacity

            // Guide lines
            if (config.showGuideLines) {
                drawLine(
                    color = AuroraCyan.copy(alpha = alpha * 0.42f),
                    start = fireCenter,
                    end = chCenter,
                    strokeWidth = strokePx * 0.7f,
                    pathEffect = dashEffect
                )
                drawLine(
                    color = HeadshotCrimson.copy(alpha = alpha * 0.48f),
                    start = chCenter,
                    end = headCenter,
                    strokeWidth = strokePx * 0.7f,
                    pathEffect = dashEffect
                )
            }

            // Enemy vertical detection box + separate head circle
            if (config.showEnemyZone) {
                val selectedBoost = if (selectedZone == EditableZoneType.ENEMY) 1.45f else 1f
                val topLeft = Offset(enemyCx - enemyW * 0.5f, enemyCy - enemyH * 0.5f)
                drawRoundRect(
                    color = AuroraIndigo.copy(alpha = alpha * 0.14f),
                    topLeft = topLeft,
                    size = Size(enemyW, enemyH),
                    cornerRadius = CornerRadius(10f, 10f)
                )
                drawRoundRect(
                    color = AuroraIndigo.copy(alpha = alpha * 0.92f),
                    topLeft = topLeft,
                    size = Size(enemyW, enemyH),
                    cornerRadius = CornerRadius(10f, 10f),
                    style = Stroke(width = strokePx * selectedBoost)
                )
                drawCircle(
                    color = HeadshotCrimson.copy(alpha = alpha * 0.20f),
                    radius = headR,
                    center = headCenter
                )
                drawCircle(
                    color = HeadshotCrimson.copy(alpha = alpha * 0.95f),
                    radius = headR,
                    center = headCenter,
                    style = Stroke(width = strokePx * selectedBoost)
                )
                drawCircle(
                    color = HeadshotCrimson.copy(alpha = alpha),
                    radius = 3.dp.toPx(),
                    center = headCenter
                )
            }

            // Crosshair circle
            if (config.showCrosshairZone) {
                val selectedBoost = if (selectedZone == EditableZoneType.CROSSHAIR) 1.45f else 1f
                drawCircle(
                    color = AuroraTeal.copy(alpha = alpha * 0.12f),
                    radius = chR,
                    center = chCenter
                )
                drawCircle(
                    color = AuroraTeal.copy(alpha = alpha * 0.92f),
                    radius = chR,
                    center = chCenter,
                    style = Stroke(width = strokePx * selectedBoost)
                )
                drawLine(
                    color = AuroraTeal.copy(alpha = alpha * 0.8f),
                    start = Offset(chCenter.x - chR * 0.5f, chCenter.y),
                    end = Offset(chCenter.x + chR * 0.5f, chCenter.y),
                    strokeWidth = strokePx * 0.7f
                )
                drawLine(
                    color = AuroraTeal.copy(alpha = alpha * 0.8f),
                    start = Offset(chCenter.x, chCenter.y - chR * 0.5f),
                    end = Offset(chCenter.x, chCenter.y + chR * 0.5f),
                    strokeWidth = strokePx * 0.7f
                )
            }

            // Fire Button circle
            if (config.showFireZone) {
                val selectedBoost = if (selectedZone == EditableZoneType.FIRE_BUTTON) 1.45f else 1f
                drawCircle(
                    color = AuroraCyan.copy(alpha = alpha * 0.14f),
                    radius = fireR,
                    center = fireCenter
                )
                drawCircle(
                    color = AuroraCyan.copy(alpha = alpha * 0.95f),
                    radius = fireR,
                    center = fireCenter,
                    style = Stroke(width = strokePx * selectedBoost)
                )
                drawCircle(
                    color = AuroraCyan.copy(alpha = alpha),
                    radius = 3.dp.toPx(),
                    center = fireCenter
                )
            }
        }

        // Corner legend badge
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(8.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(VoidObsidian.copy(alpha = 0.78f))
                .padding(horizontal = 8.dp, vertical = 4.dp)
        ) {
            Text(
                text = "16:9 HUD • Drag to move ${selectedZone.label}",
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 10.sp,
                color = AuroraCyan
            )
        }
    }
}

@Composable
private fun ZoneFineTuneSliders(
    config: OverlayCalibrationConfig,
    selectedZone: EditableZoneType,
    onUpdate: (OverlayCalibrationConfig) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        when (selectedZone) {
            EditableZoneType.FIRE_BUTTON -> {
                CompactCalibrationSlider(
                    label = "Fire X Position",
                    valueText = "${(config.fireButtonZone.centerX * 100f).roundToInt()}%",
                    value = config.fireButtonZone.centerX,
                    valueRange = 0.06f..0.94f,
                    accent = AuroraCyan,
                    onValueChange = {
                        onUpdate(config.copy(fireButtonZone = config.fireButtonZone.copy(centerX = it)))
                    }
                )
                CompactCalibrationSlider(
                    label = "Fire Y Position",
                    valueText = "${(config.fireButtonZone.centerY * 100f).roundToInt()}%",
                    value = config.fireButtonZone.centerY,
                    valueRange = 0.08f..0.92f,
                    accent = AuroraCyan,
                    onValueChange = {
                        onUpdate(config.copy(fireButtonZone = config.fireButtonZone.copy(centerY = it)))
                    }
                )
                CompactCalibrationSlider(
                    label = "Fire Button Circle Radius",
                    valueText = "${(config.fireButtonZone.radiusFraction * 100f).roundToInt()}%",
                    value = config.fireButtonZone.radiusFraction,
                    valueRange = 0.04f..0.22f,
                    accent = AuroraCyan,
                    onValueChange = {
                        onUpdate(config.copy(fireButtonZone = config.fireButtonZone.copy(radiusFraction = it)))
                    }
                )
            }
            EditableZoneType.CROSSHAIR -> {
                CompactCalibrationSlider(
                    label = "Crosshair X Position",
                    valueText = "${(config.crosshairZone.centerX * 100f).roundToInt()}%",
                    value = config.crosshairZone.centerX,
                    valueRange = 0.10f..0.90f,
                    accent = AuroraTeal,
                    onValueChange = {
                        onUpdate(config.copy(crosshairZone = config.crosshairZone.copy(centerX = it)))
                    }
                )
                CompactCalibrationSlider(
                    label = "Crosshair Y Position",
                    valueText = "${(config.crosshairZone.centerY * 100f).roundToInt()}%",
                    value = config.crosshairZone.centerY,
                    valueRange = 0.10f..0.90f,
                    accent = AuroraTeal,
                    onValueChange = {
                        onUpdate(config.copy(crosshairZone = config.crosshairZone.copy(centerY = it)))
                    }
                )
                CompactCalibrationSlider(
                    label = "Crosshair Tracking Radius",
                    valueText = "${(config.crosshairZone.radiusFraction * 100f).roundToInt()}%",
                    value = config.crosshairZone.radiusFraction,
                    valueRange = 0.03f..0.18f,
                    accent = AuroraTeal,
                    onValueChange = {
                        onUpdate(config.copy(crosshairZone = config.crosshairZone.copy(radiusFraction = it)))
                    }
                )
            }
            EditableZoneType.ENEMY -> {
                CompactCalibrationSlider(
                    label = "Enemy Box X",
                    valueText = "${(config.enemyZone.centerX * 100f).roundToInt()}%",
                    value = config.enemyZone.centerX,
                    valueRange = 0.10f..0.90f,
                    accent = AuroraIndigo,
                    onValueChange = {
                        onUpdate(config.copy(enemyZone = config.enemyZone.copy(centerX = it)))
                    }
                )
                CompactCalibrationSlider(
                    label = "Enemy Box Y",
                    valueText = "${(config.enemyZone.centerY * 100f).roundToInt()}%",
                    value = config.enemyZone.centerY,
                    valueRange = 0.14f..0.86f,
                    accent = AuroraIndigo,
                    onValueChange = {
                        onUpdate(config.copy(enemyZone = config.enemyZone.copy(centerY = it)))
                    }
                )
                CompactCalibrationSlider(
                    label = "Enemy Box Width",
                    valueText = "${(config.enemyZone.widthFraction * 100f).roundToInt()}%",
                    value = config.enemyZone.widthFraction,
                    valueRange = 0.08f..0.45f,
                    accent = AuroraIndigo,
                    onValueChange = {
                        onUpdate(config.copy(enemyZone = config.enemyZone.copy(widthFraction = it)))
                    }
                )
                CompactCalibrationSlider(
                    label = "Enemy Box Height",
                    valueText = "${(config.enemyZone.heightFraction * 100f).roundToInt()}%",
                    value = config.enemyZone.heightFraction,
                    valueRange = 0.16f..0.72f,
                    accent = AuroraIndigo,
                    onValueChange = {
                        onUpdate(config.copy(enemyZone = config.enemyZone.copy(heightFraction = it)))
                    }
                )
                CompactCalibrationSlider(
                    label = "Head Circle Vertical Offset",
                    valueText = "${(config.enemyZone.headOffsetYFraction * 100f).roundToInt()}%",
                    value = config.enemyZone.headOffsetYFraction,
                    valueRange = -0.48f..0.10f,
                    accent = HeadshotCrimson,
                    onValueChange = {
                        onUpdate(config.copy(enemyZone = config.enemyZone.copy(headOffsetYFraction = it)))
                    }
                )
                CompactCalibrationSlider(
                    label = "Head Circle Radius",
                    valueText = "${(config.enemyZone.headRadiusFraction * 100f).roundToInt()}%",
                    value = config.enemyZone.headRadiusFraction,
                    valueRange = 0.02f..0.11f,
                    accent = HeadshotCrimson,
                    onValueChange = {
                        onUpdate(config.copy(enemyZone = config.enemyZone.copy(headRadiusFraction = it)))
                    }
                )
            }
        }
    }
}

@Composable
private fun CompactCalibrationSlider(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    accent: Color,
    onValueChange: (Float) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = InkSecondary
            )
            Text(
                text = valueText,
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = accent
            )
        }
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            valueRange = valueRange,
            colors = SliderDefaults.colors(
                thumbColor = accent,
                activeTrackColor = accent,
                inactiveTrackColor = GlassSurfaceHigh
            )
        )
    }
}

@Composable
private fun OverlayToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = InkPrimary,
            modifier = Modifier.weight(1f)
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = VoidObsidian,
                checkedTrackColor = AuroraCyan,
                uncheckedThumbColor = InkSecondary,
                uncheckedTrackColor = GlassSurfaceHigh
            )
        )
    }
}

private fun openOverlaySettings(context: Context) {
    val intent = Intent(
        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
        Uri.parse("package:${context.packageName}")
    ).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    context.startActivity(intent)
}
