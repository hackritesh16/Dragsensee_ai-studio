package com.example.overlay

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.util.TypedValue
import android.view.View
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Full-screen transparent visual overlay drawn over Free Fire Training Ground.
 *
 * Attached with FLAG_NOT_TOUCHABLE | FLAG_NOT_FOCUSABLE so normal touch controls
 * pass directly to the game underneath without any interference.
 *
 * Renders:
 * - Calibrated Fire Button circle (preserved and screen-aligned)
 * - Calibrated Crosshair tracking circle + real tracked crosshair marker
 * - Calibrated Enemy search ROI + real detected vertical body rectangle & estimated head circle
 * - Enemy movement (Left/Right/Stationary), range (Short/Mid/Long), and confidence tag
 * - Optional manual target correction anchor (when enabled by player)
 */
class VisualOverlayCanvasView(context: Context) : View(context) {

    private var config: OverlayCalibrationConfig = OverlayCalibrationConfig()
    private var frameResult: FrameAnalysisResult = FrameAnalysisResult()
    private var manualCorrection: ManualTargetCorrection = ManualTargetCorrection()
    private var analysisActive: Boolean = true

    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    private val dashedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        pathEffect = DashPathEffect(floatArrayOf(dp(7f), dp(5f)), 0f)
    }

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = sp(10.5f)
        isFakeBoldText = true
        setShadowLayer(4f, 0f, 1f, Color.argb(190, 5, 10, 20))
    }

    private val enemyRoiRect = RectF()
    private val detectedBodyRect = RectF()
    private val manualAnchorRect = RectF()

    fun updateOverlayState(
        newConfig: OverlayCalibrationConfig,
        newResult: FrameAnalysisResult,
        newManualCorrection: ManualTargetCorrection,
        isAnalyzing: Boolean
    ) {
        config = newConfig
        frameResult = newResult
        manualCorrection = newManualCorrection
        analysisActive = isAnalyzing
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val minDim = min(w, h)
        val baseOpacity = if (analysisActive) config.overlayOpacity else (config.overlayOpacity * 0.45f)
        val strokePx = dp(config.strokeWidthDp)

        val fireCx = config.fireButtonZone.centerX * w
        val fireCy = config.fireButtonZone.centerY * h
        val fireR = config.fireButtonZone.radiusFraction * minDim

        val chCx = config.crosshairZone.centerX * w
        val chCy = config.crosshairZone.centerY * h
        val chR = config.crosshairZone.radiusFraction * minDim

        val enemyCx = config.enemyZone.centerX * w
        val enemyCy = config.enemyZone.centerY * h
        val enemyHalfW = (config.enemyZone.widthFraction * w) * 0.5f
        val enemyHalfH = (config.enemyZone.heightFraction * h) * 0.5f
        val calibratedHeadCy = config.enemyZone.headCenterY * h
        val calibratedHeadR = config.enemyZone.headRadiusFraction * minDim

        // 1. Calibrated Enemy ROI box + calibrated head guide
        if (config.showEnemyZone) {
            enemyRoiRect.set(
                enemyCx - enemyHalfW,
                enemyCy - enemyHalfH,
                enemyCx + enemyHalfW,
                enemyCy + enemyHalfH
            )

            // Subtle ROI search frame (dashed when live enemy body is detected so body box stands out)
            val roiAlpha = if (analysisActive && frameResult.enemyDetected) baseOpacity * 0.42f else baseOpacity * 0.78f
            fillPaint.color = withAlpha(COLOR_INDIGO, baseOpacity * 0.06f)
            canvas.drawRoundRect(enemyRoiRect, dp(10f), dp(10f), fillPaint)

            dashedPaint.strokeWidth = strokePx * 0.85f
            dashedPaint.color = withAlpha(COLOR_INDIGO, roiAlpha)
            canvas.drawRoundRect(enemyRoiRect, dp(10f), dp(10f), dashedPaint)

            // Calibrated head guide circle (dimmed when real detected head circle is active)
            val guideHeadAlpha = if (analysisActive && frameResult.enemyDetected) baseOpacity * 0.30f else baseOpacity * 0.78f
            strokePaint.strokeWidth = strokePx * 0.85f
            strokePaint.color = withAlpha(COLOR_HEAD_CRIMSON, guideHeadAlpha)
            canvas.drawCircle(enemyCx, calibratedHeadCy, calibratedHeadR, strokePaint)

            labelPaint.color = withAlpha(COLOR_INDIGO, roiAlpha)
            canvas.drawText("ENEMY ROI", enemyRoiRect.left + dp(4f), enemyRoiRect.top - dp(5f), labelPaint)
        }

        // 2. Manual Target Correction Anchor (shown whenever player activates manual assist)
        if (manualCorrection.enabled) {
            val ax = manualCorrection.anchorX * w
            val ay = manualCorrection.anchorY * h
            val halfW = (manualCorrection.searchWidthFraction * w) * 0.5f
            val halfH = (manualCorrection.searchHeightFraction * h) * 0.5f
            manualAnchorRect.set(ax - halfW, ay - halfH, ax + halfW, ay + halfH)

            dashedPaint.strokeWidth = strokePx * 0.9f
            dashedPaint.color = withAlpha(COLOR_AMBER, baseOpacity * 0.85f)
            canvas.drawRoundRect(manualAnchorRect, dp(8f), dp(8f), dashedPaint)

            strokePaint.strokeWidth = strokePx * 0.85f
            strokePaint.color = withAlpha(COLOR_AMBER, baseOpacity * 0.92f)
            canvas.drawLine(ax - dp(7f), ay, ax + dp(7f), ay, strokePaint)
            canvas.drawLine(ax, ay - dp(7f), ax, ay + dp(7f), strokePaint)

            labelPaint.color = withAlpha(COLOR_AMBER, baseOpacity * 0.95f)
            canvas.drawText("MANUAL ANCHOR", manualAnchorRect.left + dp(3f), manualAnchorRect.top - dp(4f), labelPaint)
        }

        // 3. Real Detected Enemy Vertical Body Rectangle & Estimated Head Circle (ONLY when truly detected)
        if (analysisActive && config.showEnemyZone && frameResult.enemyDetected) {
            val l = frameResult.detectedEnemyLeft
            val t = frameResult.detectedEnemyTop
            val r = frameResult.detectedEnemyRight
            val b = frameResult.detectedEnemyBottom
            if (l != null && t != null && r != null && b != null) {
                detectedBodyRect.set(l * w, t * h, r * w, b * h)

                fillPaint.color = withAlpha(COLOR_MINT, baseOpacity * 0.11f)
                canvas.drawRoundRect(detectedBodyRect, dp(6f), dp(6f), fillPaint)

                strokePaint.strokeWidth = strokePx * 1.15f
                strokePaint.color = withAlpha(COLOR_MINT, baseOpacity * 0.95f)
                canvas.drawRoundRect(detectedBodyRect, dp(6f), dp(6f), strokePaint)

                // Corner accent brackets for rapid visual lock readability
                val corner = min(dp(12f), min(detectedBodyRect.width(), detectedBodyRect.height()) * 0.25f)
                strokePaint.strokeWidth = strokePx * 1.45f
                strokePaint.color = withAlpha(COLOR_CYAN, baseOpacity)
                // Top-left
                canvas.drawLine(detectedBodyRect.left, detectedBodyRect.top + corner, detectedBodyRect.left, detectedBodyRect.top, strokePaint)
                canvas.drawLine(detectedBodyRect.left, detectedBodyRect.top, detectedBodyRect.left + corner, detectedBodyRect.top, strokePaint)
                // Top-right
                canvas.drawLine(detectedBodyRect.right - corner, detectedBodyRect.top, detectedBodyRect.right, detectedBodyRect.top, strokePaint)
                canvas.drawLine(detectedBodyRect.right, detectedBodyRect.top, detectedBodyRect.right, detectedBodyRect.top + corner, strokePaint)
                // Bottom-left
                canvas.drawLine(detectedBodyRect.left, detectedBodyRect.bottom - corner, detectedBodyRect.left, detectedBodyRect.bottom, strokePaint)
                canvas.drawLine(detectedBodyRect.left, detectedBodyRect.bottom, detectedBodyRect.left + corner, detectedBodyRect.bottom, strokePaint)
                // Bottom-right
                canvas.drawLine(detectedBodyRect.right - corner, detectedBodyRect.bottom, detectedBodyRect.right, detectedBodyRect.bottom, strokePaint)
                canvas.drawLine(detectedBodyRect.right, detectedBodyRect.bottom - corner, detectedBodyRect.right, detectedBodyRect.bottom, strokePaint)

                // Diagnostic telemetry label above detected body rectangle
                val confPct = (frameResult.enemyConfidence * 100f).roundToInt()
                val dirLabel = frameResult.movementDirection.shortCode
                val rangeLabel = frameResult.rangeClass.label.uppercase()
                val sourceTag = if (frameResult.detectionSource == DetectionSource.MANUAL_ASSISTED) " [M]" else ""
                labelPaint.color = withAlpha(COLOR_MINT, baseOpacity)
                canvas.drawText(
                    "$rangeLabel • $dirLabel • $confPct%$sourceTag",
                    detectedBodyRect.left,
                    (detectedBodyRect.top - dp(5f)).coerceAtLeast(dp(14f)),
                    labelPaint
                )
            }

            // Estimated Head Position Circle
            val hx = frameResult.detectedHeadX
            val hy = frameResult.detectedHeadY
            if (hx != null && hy != null) {
                val headPxX = hx * w
                val headPxY = hy * h
                val headPxR = ((frameResult.detectedHeadRadiusNorm ?: config.enemyZone.headRadiusFraction) * minDim)
                    .coerceIn(dp(8f), dp(42f))

                fillPaint.color = withAlpha(COLOR_HEAD_CRIMSON, baseOpacity * 0.22f)
                canvas.drawCircle(headPxX, headPxY, headPxR, fillPaint)

                strokePaint.strokeWidth = strokePx * 1.15f
                strokePaint.color = withAlpha(COLOR_HEAD_CRIMSON, baseOpacity)
                canvas.drawCircle(headPxX, headPxY, headPxR, strokePaint)

                fillPaint.color = withAlpha(COLOR_HEAD_CRIMSON, baseOpacity)
                canvas.drawCircle(headPxX, headPxY, dp(2.8f), fillPaint)

                labelPaint.color = withAlpha(COLOR_HEAD_CRIMSON, baseOpacity)
                canvas.drawText("HEAD", headPxX + headPxR + dp(4f), headPxY + dp(3.5f), labelPaint)
            }
        }

        // 4. Relative Crosshair-to-Head Alignment Error Vector (ONLY when both are genuinely detected)
        if (analysisActive && config.showGuideLines && frameResult.crosshairDetected && frameResult.enemyDetected) {
            val cx = frameResult.detectedCrosshairX
            val cy = frameResult.detectedCrosshairY
            val hx = frameResult.detectedHeadX
            val hy = frameResult.detectedHeadY
            if (cx != null && cy != null && hx != null && hy != null) {
                dashedPaint.strokeWidth = strokePx * 0.8f
                dashedPaint.color = withAlpha(COLOR_HEAD_CRIMSON, baseOpacity * 0.72f)
                canvas.drawLine(cx * w, cy * h, hx * w, hy * h, dashedPaint)
            }
        } else if (config.showGuideLines && config.showFireZone && config.showCrosshairZone) {
            // Subtle static calibration reference between Fire and Crosshair zones
            dashedPaint.strokeWidth = strokePx * 0.65f
            dashedPaint.color = withAlpha(COLOR_CYAN, baseOpacity * 0.30f)
            canvas.drawLine(fireCx, fireCy, chCx, chCy, dashedPaint)
        }

        // 5. Crosshair circular tracking zone + real tracked crosshair marker
        if (config.showCrosshairZone) {
            fillPaint.color = withAlpha(COLOR_TEAL, baseOpacity * 0.07f)
            canvas.drawCircle(chCx, chCy, chR, fillPaint)

            strokePaint.strokeWidth = strokePx
            strokePaint.color = withAlpha(
                if (frameResult.crosshairDetected) COLOR_CYAN else COLOR_TEAL,
                baseOpacity * 0.88f
            )
            canvas.drawCircle(chCx, chCy, chR, strokePaint)

            // Reticle edge ticks
            val gap = chR * 0.38f
            strokePaint.strokeWidth = strokePx * 0.75f
            strokePaint.color = withAlpha(COLOR_TEAL, baseOpacity * 0.68f)
            canvas.drawLine(chCx - chR + dp(2f), chCy, chCx - gap, chCy, strokePaint)
            canvas.drawLine(chCx + gap, chCy, chCx + chR - dp(2f), chCy, strokePaint)
            canvas.drawLine(chCx, chCy - chR + dp(2f), chCx, chCy - gap, strokePaint)
            canvas.drawLine(chCx, chCy + gap, chCx, chCy + chR - dp(2f), strokePaint)

            // Real tracked crosshair marker
            if (analysisActive && frameResult.crosshairDetected) {
                val detCx = frameResult.detectedCrosshairX
                val detCy = frameResult.detectedCrosshairY
                if (detCx != null && detCy != null) {
                    fillPaint.color = withAlpha(COLOR_CYAN, baseOpacity)
                    canvas.drawCircle(detCx * w, detCy * h, dp(3.0f), fillPaint)
                    strokePaint.strokeWidth = strokePx * 0.9f
                    strokePaint.color = withAlpha(COLOR_CYAN, baseOpacity * 0.92f)
                    canvas.drawCircle(detCx * w, detCy * h, dp(8.5f), strokePaint)
                }
            }

            val chConf = if (frameResult.crosshairDetected) {
                " ${(frameResult.crosshairConfidence * 100f).roundToInt()}%"
            } else {
                ""
            }
            labelPaint.color = withAlpha(COLOR_TEAL, baseOpacity * 0.90f)
            canvas.drawText("CH$chConf", chCx - dp(16f), chCy + chR + dp(13f), labelPaint)
        }

        // 6. Preserved Calibrated Fire Button circular overlay zone (exact screen-aligned coordinates)
        if (config.showFireZone) {
            fillPaint.color = withAlpha(COLOR_CYAN, baseOpacity * 0.11f)
            canvas.drawCircle(fireCx, fireCy, fireR, fillPaint)

            strokePaint.strokeWidth = strokePx * 1.1f
            strokePaint.color = withAlpha(COLOR_CYAN, baseOpacity * 0.92f)
            canvas.drawCircle(fireCx, fireCy, fireR, strokePaint)

            // Small center reference dot (no dynamic drag guides in this phase)
            fillPaint.color = withAlpha(COLOR_CYAN, baseOpacity * 0.80f)
            canvas.drawCircle(fireCx, fireCy, dp(2.6f), fillPaint)

            labelPaint.color = withAlpha(COLOR_CYAN, baseOpacity * 0.92f)
            canvas.drawText("FIRE", fireCx - dp(12f), fireCy - fireR - dp(6f), labelPaint)
        }
    }

    private fun withAlpha(color: Int, opacity: Float): Int {
        val alpha = (opacity.coerceIn(0f, 1f) * 255f).toInt()
        return Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color))
    }

    private fun dp(value: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, resources.displayMetrics)

    private fun sp(value: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, value, resources.displayMetrics)

    companion object {
        private const val COLOR_CYAN = 0xFF00E5FF.toInt()
        private const val COLOR_TEAL = 0xFF14F1D9.toInt()
        private const val COLOR_INDIGO = 0xFF4D7CFE.toInt()
        private const val COLOR_HEAD_CRIMSON = 0xFFFF4D6D.toInt()
        private const val COLOR_MINT = 0xFF2EE59D.toInt()
        private const val COLOR_AMBER = 0xFFFFB703.toInt()
    }
}
