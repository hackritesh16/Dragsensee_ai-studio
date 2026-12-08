package com.example.overlay

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

private const val PREFS_NAME = "dragsense_overlay_calibration_v1"

/**
 * Offline-first local storage for Free Fire Training Ground detection zones, overlay visuals,
 * and General Sensitivity (0-200). Shared between Compose UI and ScreenAnalysisService.
 */
object OverlayCalibrationStore {
    private val _config = MutableStateFlow(OverlayCalibrationConfig())
    val config: StateFlow<OverlayCalibrationConfig> = _config.asStateFlow()

    @Volatile
    private var initialized = false

    fun ensureLoaded(context: Context): OverlayCalibrationConfig {
        if (!initialized) {
            synchronized(this) {
                if (!initialized) {
                    _config.value = readFromPrefs(context.applicationContext)
                    initialized = true
                }
            }
        }
        return _config.value
    }

    fun updateAndSave(
        context: Context,
        transform: (OverlayCalibrationConfig) -> OverlayCalibrationConfig
    ): OverlayCalibrationConfig {
        val current = ensureLoaded(context)
        val updated = sanitize(transform(current)).copy(
            lastSavedTimestampMs = System.currentTimeMillis()
        )
        _config.value = updated
        writeToPrefs(context.applicationContext, updated)
        return updated
    }

    fun save(context: Context, newConfig: OverlayCalibrationConfig): OverlayCalibrationConfig {
        val sanitized = sanitize(newConfig).copy(
            lastSavedTimestampMs = System.currentTimeMillis()
        )
        _config.value = sanitized
        initialized = true
        writeToPrefs(context.applicationContext, sanitized)
        return sanitized
    }

    fun resetZonesToDefaults(context: Context): OverlayCalibrationConfig {
        val current = ensureLoaded(context)
        val defaults = OverlayCalibrationConfig(
            generalSensitivity = current.generalSensitivity,
            lastSavedTimestampMs = System.currentTimeMillis()
        )
        _config.value = defaults
        writeToPrefs(context.applicationContext, defaults)
        return defaults
    }

    private fun sanitize(cfg: OverlayCalibrationConfig): OverlayCalibrationConfig {
        return cfg.copy(
            generalSensitivity = cfg.generalSensitivity.coerceIn(0, 200),
            fireButtonZone = CircleZone(
                centerX = cfg.fireButtonZone.centerX.coerceIn(0.06f, 0.94f),
                centerY = cfg.fireButtonZone.centerY.coerceIn(0.08f, 0.92f),
                radiusFraction = cfg.fireButtonZone.radiusFraction.coerceIn(0.04f, 0.22f)
            ),
            crosshairZone = CircleZone(
                centerX = cfg.crosshairZone.centerX.coerceIn(0.10f, 0.90f),
                centerY = cfg.crosshairZone.centerY.coerceIn(0.10f, 0.90f),
                radiusFraction = cfg.crosshairZone.radiusFraction.coerceIn(0.03f, 0.18f)
            ),
            enemyZone = EnemyDetectionZone(
                centerX = cfg.enemyZone.centerX.coerceIn(0.10f, 0.90f),
                centerY = cfg.enemyZone.centerY.coerceIn(0.14f, 0.86f),
                widthFraction = cfg.enemyZone.widthFraction.coerceIn(0.08f, 0.45f),
                heightFraction = cfg.enemyZone.heightFraction.coerceIn(0.16f, 0.72f),
                headOffsetYFraction = cfg.enemyZone.headOffsetYFraction.coerceIn(-0.48f, 0.10f),
                headRadiusFraction = cfg.enemyZone.headRadiusFraction.coerceIn(0.02f, 0.11f)
            ),
            overlayOpacity = cfg.overlayOpacity.coerceIn(0.20f, 0.95f),
            strokeWidthDp = cfg.strokeWidthDp.coerceIn(1.0f, 4.5f)
        )
    }

    private fun readFromPrefs(context: Context): OverlayCalibrationConfig {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val defaults = OverlayCalibrationConfig()
        return sanitize(
            OverlayCalibrationConfig(
                generalSensitivity = prefs.getInt("general_sens", defaults.generalSensitivity),
                fireButtonZone = CircleZone(
                    centerX = prefs.getFloat("fire_x", defaults.fireButtonZone.centerX),
                    centerY = prefs.getFloat("fire_y", defaults.fireButtonZone.centerY),
                    radiusFraction = prefs.getFloat("fire_r", defaults.fireButtonZone.radiusFraction)
                ),
                crosshairZone = CircleZone(
                    centerX = prefs.getFloat("ch_x", defaults.crosshairZone.centerX),
                    centerY = prefs.getFloat("ch_y", defaults.crosshairZone.centerY),
                    radiusFraction = prefs.getFloat("ch_r", defaults.crosshairZone.radiusFraction)
                ),
                enemyZone = EnemyDetectionZone(
                    centerX = prefs.getFloat("enemy_x", defaults.enemyZone.centerX),
                    centerY = prefs.getFloat("enemy_y", defaults.enemyZone.centerY),
                    widthFraction = prefs.getFloat("enemy_w", defaults.enemyZone.widthFraction),
                    heightFraction = prefs.getFloat("enemy_h", defaults.enemyZone.heightFraction),
                    headOffsetYFraction = prefs.getFloat("head_off_y", defaults.enemyZone.headOffsetYFraction),
                    headRadiusFraction = prefs.getFloat("head_r", defaults.enemyZone.headRadiusFraction)
                ),
                overlayOpacity = prefs.getFloat("overlay_opacity", defaults.overlayOpacity),
                strokeWidthDp = prefs.getFloat("stroke_dp", defaults.strokeWidthDp),
                showGuideLines = prefs.getBoolean("show_guides", defaults.showGuideLines),
                showFireZone = prefs.getBoolean("show_fire", defaults.showFireZone),
                showCrosshairZone = prefs.getBoolean("show_ch", defaults.showCrosshairZone),
                showEnemyZone = prefs.getBoolean("show_enemy", defaults.showEnemyZone),
                lastSavedTimestampMs = prefs.getLong("saved_ts", 0L)
            )
        )
    }

    private fun writeToPrefs(context: Context, cfg: OverlayCalibrationConfig) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putInt("general_sens", cfg.generalSensitivity)
            .putFloat("fire_x", cfg.fireButtonZone.centerX)
            .putFloat("fire_y", cfg.fireButtonZone.centerY)
            .putFloat("fire_r", cfg.fireButtonZone.radiusFraction)
            .putFloat("ch_x", cfg.crosshairZone.centerX)
            .putFloat("ch_y", cfg.crosshairZone.centerY)
            .putFloat("ch_r", cfg.crosshairZone.radiusFraction)
            .putFloat("enemy_x", cfg.enemyZone.centerX)
            .putFloat("enemy_y", cfg.enemyZone.centerY)
            .putFloat("enemy_w", cfg.enemyZone.widthFraction)
            .putFloat("enemy_h", cfg.enemyZone.heightFraction)
            .putFloat("head_off_y", cfg.enemyZone.headOffsetYFraction)
            .putFloat("head_r", cfg.enemyZone.headRadiusFraction)
            .putFloat("overlay_opacity", cfg.overlayOpacity)
            .putFloat("stroke_dp", cfg.strokeWidthDp)
            .putBoolean("show_guides", cfg.showGuideLines)
            .putBoolean("show_fire", cfg.showFireZone)
            .putBoolean("show_ch", cfg.showCrosshairZone)
            .putBoolean("show_enemy", cfg.showEnemyZone)
            .putLong("saved_ts", cfg.lastSavedTimestampMs)
            .apply()
    }
}
