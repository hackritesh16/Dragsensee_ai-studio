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

/**
 * Full-screen transparent visual overlay drawn over Free Fire Training Ground.
 *
 * Attached with FLAG_NOT_TOUCHABLE | FLAG_NOT_FOCUSABLE so normal touch controls
 * pass directly to the game underneath without any interference.
 */
class VisualOverlayCanvasView(context: Context) : View(context) {

    private var config: OverlayCalibrationConfig = OverlayCalibrationConfig()
    private var frameResult: FrameAnalysisResult = FrameAnalysisResult()
    private var analysisActive: Boolean = true

    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    private val dashedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        pathEffect = DashPathEffect(floatArrayOf(dp(8f), dp(6f)), 0f)
    }

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = sp(10.5f)
        isFakeBoldText = true
        setShadowLayer(4f, 0f, 1f, Color.argb(180, 5, 10, 20))
    }

    private val enemyRect = RectF()

    fun updateOverlayState(
        newConfig: OverlayCalibrationConfig,
        newResult: FrameAnalysisResult,
        isAnalyzing: Boolean
    ) {
        config = newConfig
        frameResult = newResult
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
        val headCy = config.enemyZone.headCenterY * h
        val headR = config.enemyZone.headRadiusFraction * minDim

        // 1. Transparent alignment guide lines
        if (config.showGuideLines) {
            dashedPaint.strokeWidth = strokePx * 0.72f
            dashedPaint.color = withAlpha(COLOR_CYAN, baseOpacity * 0.42f)
            if (config.showFireZone && config.showCrosshairZone) {
                canvas.drawLine(fireCx, fireCy, chCx, chCy, dashedPaint)
            }
            if (config.showCrosshairZone && config.showEnemyZone) {
                dashedPaint.color = withAlpha(COLOR_HEAD_CRIMSON, baseOpacity * 0.48f)
                canvas.drawLine(chCx, chCy, enemyCx, headCy, dashedPaint)
            }
        }

        // 2. Enemy vertical rectangular detection box + separate Head-Position circle
        if (config.showEnemyZone) {
            enemyRect.set(
                enemyCx - enemyHalfW,
                enemyCy - enemyHalfH,
                enemyCx + enemyHalfW,
                enemyCy + enemyHalfH
            )

            // Subtle interior tint
            fillPaint.color = withAlpha(COLOR_INDIGO, baseOpacity * 0.10f)
            canvas.drawRoundRect(enemyRect, dp(10f), dp(10f), fillPaint)

            // Vertical box outline
            strokePaint.strokeWidth = strokePx
            strokePaint.color = withAlpha(
                if (frameResult.enemyDetected) COLOR_MINT else COLOR_INDIGO,
                baseOpacity * 0.85f
            )
            canvas.drawRoundRect(enemyRect, dp(10f), dp(10f), strokePaint)

            // Vertical center axis line inside enemy box
            dashedPaint.strokeWidth = strokePx * 0.65f
            dashedPaint.color = withAlpha(COLOR_INDIGO, baseOpacity * 0.45f)
            canvas.drawLine(enemyCx, enemyRect.top + dp(6f), enemyCx, enemyRect.bottom - dp(6f), dashedPaint)

            // Separate Head-Position Circle
            fillPaint.color = withAlpha(COLOR_HEAD_CRIMSON, baseOpacity * 0.16f)
            canvas.drawCircle(enemyCx, headCy, headR, fillPaint)

            strokePaint.strokeWidth = strokePx * 1.05f
            strokePaint.color = withAlpha(COLOR_HEAD_CRIMSON, baseOpacity * 0.92f)
            canvas.drawCircle(enemyCx, headCy, headR, strokePaint)

            // Head center pinpoint dot
            fillPaint.color = withAlpha(COLOR_HEAD_CRIMSON, baseOpacity * 0.95f)
            canvas.drawCircle(enemyCx, headCy, dp(2.4f), fillPaint)

            // Real detected enemy & head markers (ONLY drawn when truly detected in captured frame)
            if (analysisActive && frameResult.enemyDetected) {
                val detEx = frameResult.detectedEnemyX
                val detEy = frameResult.detectedEnemyY
                if (detEx != null && detEy != null) {
                    strokePaint.strokeWidth = strokePx * 0.9f
                    strokePaint.color = withAlpha(COLOR_MINT, baseOpacity * 0.92f)
                    canvas.drawCircle(detEx * w, detEy * h, dp(8f), strokePaint)
                }
                val detHx = frameResult.detectedHeadX
                val detHy = frameResult.detectedHeadY
                if (detHx != null && detHy != null) {
                    fillPaint.color = withAlpha(COLOR_MINT, baseOpacity * 0.95f)
                    canvas.drawCircle(detHx * w, detHy * h, dp(4f), fillPaint)
                    strokePaint.strokeWidth = strokePx * 0.95f
                    strokePaint.color = withAlpha(COLOR_MINT, baseOpacity * 0.88f)
                    canvas.drawCircle(detHx * w, detHy * h, dp(11f), strokePaint)
                }
            }

            labelPaint.color = withAlpha(COLOR_INDIGO, baseOpacity * 0.92f)
            canvas.drawText("ENEMY", enemyRect.left + dp(4f), enemyRect.top - dp(5f), labelPaint)
            labelPaint.color = withAlpha(COLOR_HEAD_CRIMSON, baseOpacity * 0.95f)
            canvas.drawText("HEAD", enemyCx + headR + dp(5f), headCy + dp(3.5f), labelPaint)
        }

        // 3. Crosshair circular tracking zone
        if (config.showCrosshairZone) {
            fillPaint.color = withAlpha(COLOR_TEAL, baseOpacity * 0.08f)
            canvas.drawCircle(chCx, chCy, chR, fillPaint)

            strokePaint.strokeWidth = strokePx
            strokePaint.color = withAlpha(
                if (frameResult.crosshairDetected) COLOR_CYAN else COLOR_TEAL,
                baseOpacity * 0.88f
            )
            canvas.drawCircle(chCx, chCy, chR, strokePaint)

            // Reticle edge ticks
            val tickLen = dp(7f)
            val gap = chR * 0.36f
            strokePaint.strokeWidth = strokePx * 0.8f
            strokePaint.color = withAlpha(COLOR_TEAL, baseOpacity * 0.72f)
            canvas.drawLine(chCx - chR + dp(2f), chCy, chCx - gap, chCy, strokePaint)
            canvas.drawLine(chCx + gap, chCy, chCx + chR - dp(2f), chCy, strokePaint)
            canvas.drawLine(chCx, chCy - chR + dp(2f), chCx, chCy - gap, strokePaint)
            canvas.drawLine(chCx, chCy + gap, chCx, chCy + chR - dp(2f), strokePaint)
            canvas.drawLine(chCx - tickLen * 0.45f, chCy, chCx + tickLen * 0.45f, chCy, strokePaint)

            // Real detected crosshair marker (ONLY drawn when detected from real frame)
            if (analysisActive && frameResult.crosshairDetected) {
                val detCx = frameResult.detectedCrosshairX
                val detCy = frameResult.detectedCrosshairY
                if (detCx != null && detCy != null) {
                    fillPaint.color = withAlpha(COLOR_CYAN, baseOpacity)
                    canvas.drawCircle(detCx * w, detCy * h, dp(3.2f), fillPaint)
                    strokePaint.strokeWidth = strokePx * 0.85f
                    strokePaint.color = withAlpha(COLOR_CYAN, baseOpacity * 0.85f)
                    canvas.drawCircle(detCx * w, detCy * h, dp(9f), strokePaint)
                }
            }

            labelPaint.color = withAlpha(COLOR_TEAL, baseOpacity * 0.90f)
            canvas.drawText("CROSSHAIR", chCx - dp(28f), chCy + chR + dp(13f), labelPaint)
        }

        // 4. Fire Button circular overlay zone
        if (config.showFireZone) {
            fillPaint.color = withAlpha(COLOR_CYAN, baseOpacity * 0.11f)
            canvas.drawCircle(fireCx, fireCy, fireR, fillPaint)

            strokePaint.strokeWidth = strokePx * 1.1f
            strokePaint.color = withAlpha(COLOR_CYAN, baseOpacity * 0.92f)
            canvas.drawCircle(fireCx, fireCy, fireR, strokePaint)

            // Upward drag direction reference arrow inside fire button circle
            val arrowLen = fireR * 0.45f
            strokePaint.strokeWidth = strokePx * 0.85f
            strokePaint.color = withAlpha(COLOR_CYAN, baseOpacity * 0.72f)
            canvas.drawLine(fireCx, fireCy + arrowLen * 0.55f, fireCx, fireCy - arrowLen * 0.65f, strokePaint)
            canvas.drawLine(
                fireCx,
                fireCy - arrowLen * 0.65f,
                fireCx - dp(5f),
                fireCy - arrowLen * 0.65f + dp(6f),
                strokePaint
            )
            canvas.drawLine(
                fireCx,
                fireCy - arrowLen * 0.65f,
                fireCx + dp(5f),
                fireCy - arrowLen * 0.65f + dp(6f),
                strokePaint
            )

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
    }
}
