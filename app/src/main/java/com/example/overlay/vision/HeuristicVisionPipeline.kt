package com.example.overlay.vision

import android.media.Image
import com.example.overlay.DetectionSource
import com.example.overlay.EnemyMovementDirection
import com.example.overlay.FrameAnalysisResult
import com.example.overlay.ManualTargetCorrection
import com.example.overlay.OverlayCalibrationConfig
import com.example.overlay.TargetRangeClass
import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Lightweight on-device computer vision pipeline operating directly on MediaProjection RGBA_8888 frames.
 *
 * Features:
 * - Reticle contrast & compactness detection inside calibrated Crosshair zone with EMA smoothing
 * - Column/row projection silhouette segmentation inside Enemy ROI (and optional Manual Target
 *   Correction anchor window) to extract a vertical body rectangle & estimated head circle
 * - Temporal horizontal velocity tracking (Left / Right / Stationary) and apparent height range
 *   classification (Short / Mid / Long)
 * - Honest confidence scoring — never fabricates detections when pixels fail visual thresholds
 */
class HeuristicVisionPipeline : VisionFrameDetector {

    override val engineName: String = "On-Device Silhouette & Reticle v2"

    // Reusable downsampled luminance frame buffers (avoids per-frame GC churn)
    private var prevGridWidth = 0
    private var prevGridHeight = 0
    private var prevLumaGrid: IntArray = IntArray(0)
    private var currLumaGrid: IntArray = IntArray(0)

    // Reusable column/row projection scratch arrays for silhouette bounding box extraction
    private var colCounts: IntArray = IntArray(0)
    private var colMinY: IntArray = IntArray(0)
    private var colMaxY: IntArray = IntArray(0)

    // Crosshair temporal smoother state
    private var hasSmoothCrosshair = false
    private var smoothChX = 0f
    private var smoothChY = 0f
    private var prevChX = 0f
    private var prevChY = 0f
    private var crosshairStreak = 0

    // Enemy temporal smoother & velocity state
    private var hasSmoothEnemy = false
    private var smoothEnemyLeft = 0f
    private var smoothEnemyTop = 0f
    private var smoothEnemyRight = 0f
    private var smoothEnemyBottom = 0f
    private var smoothHeadX = 0f
    private var smoothHeadY = 0f
    private var smoothHeadR = 0f
    private var prevEnemyCenterX = 0f
    private var prevEnemyTimestampMs = 0L
    private var smoothEnemyVx = 0f
    private var enemyStreak = 0

    private data class CandidateEnemyBox(
        val left: Float,
        val top: Float,
        val right: Float,
        val bottom: Float,
        val centerX: Float,
        val centerY: Float,
        val headX: Float,
        val headY: Float,
        val headRadiusNorm: Float,
        val confidence: Float,
        val motionScore: Float
    )

    override fun reset() {
        prevGridWidth = 0
        prevGridHeight = 0
        prevLumaGrid = IntArray(0)
        currLumaGrid = IntArray(0)
        resetCrosshairState()
        resetEnemyState()
    }

    private fun resetCrosshairState() {
        hasSmoothCrosshair = false
        crosshairStreak = 0
    }

    private fun resetEnemyState() {
        hasSmoothEnemy = false
        enemyStreak = 0
        smoothEnemyVx = 0f
        prevEnemyTimestampMs = 0L
    }

    override fun analyzeFrame(
        image: Image,
        config: OverlayCalibrationConfig,
        manualCorrection: ManualTargetCorrection,
        timestampMs: Long
    ): FrameAnalysisResult {
        val startNs = System.nanoTime()
        val width = image.width
        val height = image.height
        if (width <= 12 || height <= 12) {
            return FrameAnalysisResult(
                timestampMs = timestampMs,
                engineName = engineName,
                statusNote = "Invalid frame dimensions"
            )
        }

        val plane = image.planes.firstOrNull() ?: return FrameAnalysisResult(
            timestampMs = timestampMs,
            engineName = engineName,
            statusNote = "No image plane available"
        )
        val buffer = plane.buffer
        val pixelStride = plane.pixelStride
        val rowStride = plane.rowStride
        val capacity = buffer.capacity()
        if (pixelStride < 3 || rowStride < width * pixelStride) {
            return FrameAnalysisResult(
                timestampMs = timestampMs,
                engineName = engineName,
                statusNote = "Unsupported pixel layout"
            )
        }

        // Downsampled luminance grid (~140 cells on short edge) for fast CPU execution
        val step = max(2, min(width, height) / 140)
        val gridW = (width + step - 1) / step
        val gridH = (height + step - 1) / step
        val gridSize = gridW * gridH

        val hasPrev = (prevGridWidth == gridW && prevGridHeight == gridH && prevLumaGrid.size == gridSize)
        if (currLumaGrid.size != gridSize) {
            currLumaGrid = IntArray(gridSize)
        }
        if (colCounts.size < gridW) {
            colCounts = IntArray(gridW)
            colMinY = IntArray(gridW)
            colMaxY = IntArray(gridW)
        }

        val minDim = min(width, height).toFloat()

        // Fire Button circle bounds (preserved from calibrated Fire zone)
        val fireCx = config.fireButtonZone.centerX * width
        val fireCy = config.fireButtonZone.centerY * height
        val fireR = config.fireButtonZone.radiusFraction * minDim
        val fireRSq = fireR * fireR

        // Crosshair circle bounds
        val chCx = config.crosshairZone.centerX * width
        val chCy = config.crosshairZone.centerY * height
        val chR = config.crosshairZone.radiusFraction * minDim
        val chRSq = chR * chR
        val chOuterRSq = (chR * 1.22f) * (chR * 1.22f)

        var totalMotionSum = 0L
        var totalGridSamples = 0
        var fireDeltaSum = 0L
        var fireSamples = 0
        var chRingLumaSum = 0L
        var chRingCount = 0

        // Pass 1: Build downsampled luma grid + global visible motion + fire visual delta + crosshair ring bg
        var gy = 0
        var y = 0
        while (y < height && gy < gridH) {
            val rowOffset = y * rowStride
            var gx = 0
            var x = 0
            while (x < width && gx < gridW) {
                val offset = rowOffset + x * pixelStride
                if (offset + 2 < capacity) {
                    val r = buffer.get(offset).toInt() and 0xFF
                    val g = buffer.get(offset + 1).toInt() and 0xFF
                    val b = buffer.get(offset + 2).toInt() and 0xFF
                    val luma = (77 * r + 150 * g + 29 * b) shr 8

                    val idx = gy * gridW + gx
                    currLumaGrid[idx] = luma

                    if (hasPrev) {
                        val delta = abs(luma - prevLumaGrid[idx])
                        totalMotionSum += delta
                        totalGridSamples++

                        val dfx = x - fireCx
                        val dfy = y - fireCy
                        if (dfx * dfx + dfy * dfy <= fireRSq) {
                            fireDeltaSum += delta
                            fireSamples++
                        }
                    }

                    val dcx = x - chCx
                    val dcy = y - chCy
                    val chDistSq = dcx * dcx + dcy * dcy
                    if (chDistSq >= chRSq * 0.72f && chDistSq <= chOuterRSq) {
                        chRingLumaSum += luma
                        chRingCount++
                    }
                }
                x += step
                gx++
            }
            y += step
            gy++
        }

        val visibleMovementScore = if (totalGridSamples > 0) {
            ((totalMotionSum.toFloat() / totalGridSamples) / 38f).coerceIn(0f, 1f)
        } else {
            0f
        }
        val fireZoneVisualDelta = if (fireSamples > 0) {
            ((fireDeltaSum.toFloat() / fireSamples) / 42f).coerceIn(0f, 1f)
        } else {
            0f
        }

        // Pass 2: Crosshair Reticle Detection & Smooth Tracking
        val chBgLuma = if (chRingCount > 0) (chRingLumaSum / chRingCount).toInt() else 112
        val chStep = max(1, step / 2)
        val chMinX = max(0, (chCx - chR).roundToInt())
        val chMaxX = min(width - 1, (chCx + chR).roundToInt())
        val chMinY = max(0, (chCy - chR).roundToInt())
        val chMaxY = min(height - 1, (chCy + chR).roundToInt())

        var chTotalInside = 0
        var chFeatureCount = 0
        var chWeightedX = 0.0
        var chWeightedY = 0.0
        var chWeightSum = 0.0
        var chContrastAccum = 0.0
        var chMinFx = Int.MAX_VALUE
        var chMaxFx = Int.MIN_VALUE
        var chMinFy = Int.MAX_VALUE
        var chMaxFy = Int.MIN_VALUE

        var cy = chMinY
        while (cy <= chMaxY) {
            val rowOffset = cy * rowStride
            val dy = cy - chCy
            val dySq = dy * dy
            var cx = chMinX
            while (cx <= chMaxX) {
                val dx = cx - chCx
                if (dx * dx + dySq <= chRSq) {
                    val offset = rowOffset + cx * pixelStride
                    if (offset + 2 < capacity) {
                        chTotalInside++
                        val r = buffer.get(offset).toInt() and 0xFF
                        val g = buffer.get(offset + 1).toInt() and 0xFF
                        val b = buffer.get(offset + 2).toInt() and 0xFF
                        val luma = (77 * r + 150 * g + 29 * b) shr 8

                        val brightContrast = luma - chBgLuma
                        val isBrightReticle = luma >= 202 && brightContrast >= 40
                        val isRedReticle = r >= 178 && (r - g) >= 54 && (r - b) >= 54

                        if (isBrightReticle || isRedReticle) {
                            val weight = if (isRedReticle) {
                                ((r - max(g, b)) / 115.0).coerceIn(0.45, 2.0)
                            } else {
                                (brightContrast / 88.0).coerceIn(0.45, 2.0)
                            }
                            chFeatureCount++
                            chWeightedX += cx * weight
                            chWeightedY += cy * weight
                            chWeightSum += weight
                            chContrastAccum += weight
                            if (cx < chMinFx) chMinFx = cx
                            if (cx > chMaxFx) chMaxFx = cx
                            if (cy < chMinFy) chMinFy = cy
                            if (cy > chMaxFy) chMaxFy = cy
                        }
                    }
                }
                cx += chStep
            }
            cy += chStep
        }

        val chRatio = if (chTotalInside > 0) chFeatureCount.toFloat() / chTotalInside else 0f
        val crosshairDetected = chFeatureCount >= 4 && chRatio in 0.0035f..0.28f && chWeightSum > 0.0

        var outChX: Float? = null
        var outChY: Float? = null
        var chDeltaX = 0f
        var chDeltaY = 0f
        var chMoveNorm = 0f
        var crosshairContrastScore = 0f
        var crosshairConfidence = 0f

        if (crosshairDetected) {
            val rawChX = (chWeightedX / chWeightSum / width).toFloat().coerceIn(0f, 1f)
            val rawChY = (chWeightedY / chWeightSum / height).toFloat().coerceIn(0f, 1f)
            crosshairContrastScore = ((chContrastAccum / chFeatureCount) / 1.5).toFloat().coerceIn(0f, 1f)

            // Compactness score: real reticle spans a coherent central region, not edge scatter
            val spanX = if (chMaxFx >= chMinFx) (chMaxFx - chMinFx) / max(1f, chR * 2f) else 1f
            val spanY = if (chMaxFy >= chMinFy) (chMaxFy - chMinFy) / max(1f, chR * 2f) else 1f
            val compactness = (1f - abs(0.32f - (spanX + spanY) * 0.5f)).coerceIn(0.25f, 1f)

            if (!hasSmoothCrosshair) {
                smoothChX = rawChX
                smoothChY = rawChY
                prevChX = rawChX
                prevChY = rawChY
                hasSmoothCrosshair = true
                crosshairStreak = 1
            } else {
                prevChX = smoothChX
                prevChY = smoothChY
                val jump = hypot(rawChX - smoothChX, rawChY - smoothChY)
                val alpha = if (jump > 0.045f) 0.80f else CROSSHAIR_EMA_ALPHA
                smoothChX += alpha * (rawChX - smoothChX)
                smoothChY += alpha * (rawChY - smoothChY)
                chDeltaX = smoothChX - prevChX
                chDeltaY = smoothChY - prevChY
                chMoveNorm = hypot(chDeltaX, chDeltaY)
                crosshairStreak = min(crosshairStreak + 1, 20)
            }

            val temporalBoost = (crosshairStreak / 6f).coerceIn(0.25f, 1f)
            crosshairConfidence = (
                crosshairContrastScore * 0.45f +
                    compactness * 0.30f +
                    temporalBoost * 0.25f
                ).coerceIn(0f, 1f)

            outChX = smoothChX
            outChY = smoothChY
        } else {
            resetCrosshairState()
        }

        // Pass 3: Enemy Bot Vertical Body Detection (Primary Auto ROI -> Optional Manual Correction ROI)
        val autoHalfW = (config.enemyZone.widthFraction * width) * 0.5f
        val autoHalfH = (config.enemyZone.heightFraction * height) * 0.5f
        val autoLeft = (config.enemyZone.centerX * width - autoHalfW).coerceIn(0f, (width - 1).toFloat())
        val autoRight = (config.enemyZone.centerX * width + autoHalfW).coerceIn(autoLeft + 4f, (width - 1).toFloat())
        val autoTop = (config.enemyZone.centerY * height - autoHalfH).coerceIn(0f, (height - 1).toFloat())
        val autoBottom = (config.enemyZone.centerY * height + autoHalfH).coerceIn(autoTop + 4f, (height - 1).toFloat())

        var detectionSource = DetectionSource.NONE
        var candidate = detectEnemyInRoi(
            buffer = buffer,
            width = width,
            height = height,
            rowStride = rowStride,
            pixelStride = pixelStride,
            capacity = capacity,
            step = step,
            gridW = gridW,
            gridH = gridH,
            hasPrev = hasPrev,
            roiLeft = autoLeft,
            roiTop = autoTop,
            roiRight = autoRight,
            roiBottom = autoBottom,
            colorDiffThreshold = 88
        )
        if (candidate != null) {
            detectionSource = DetectionSource.AUTO
        } else if (manualCorrection.enabled) {
            // Focused local re-check around the player's manual target anchor when auto detection misses
            val mHalfW = (manualCorrection.searchWidthFraction * width) * 0.5f
            val mHalfH = (manualCorrection.searchHeightFraction * height) * 0.5f
            val mLeft = (manualCorrection.anchorX * width - mHalfW).coerceIn(0f, (width - 1).toFloat())
            val mRight = (manualCorrection.anchorX * width + mHalfW).coerceIn(mLeft + 4f, (width - 1).toFloat())
            val mTop = (manualCorrection.anchorY * height - mHalfH).coerceIn(0f, (height - 1).toFloat())
            val mBottom = (manualCorrection.anchorY * height + mHalfH).coerceIn(mTop + 4f, (height - 1).toFloat())

            candidate = detectEnemyInRoi(
                buffer = buffer,
                width = width,
                height = height,
                rowStride = rowStride,
                pixelStride = pixelStride,
                capacity = capacity,
                step = step,
                gridW = gridW,
                gridH = gridH,
                hasPrev = hasPrev,
                roiLeft = mLeft,
                roiTop = mTop,
                roiRight = mRight,
                roiBottom = mBottom,
                colorDiffThreshold = 72
            )
            if (candidate != null) {
                detectionSource = DetectionSource.MANUAL_ASSISTED
            }
        }

        // Smooth Enemy Body Box, Head Circle, Velocity (Left/Right/Stationary), & Range (Short/Mid/Long)
        var enemyDetected = false
        var outEnemyLeft: Float? = null
        var outEnemyTop: Float? = null
        var outEnemyRight: Float? = null
        var outEnemyBottom: Float? = null
        var outEnemyX: Float? = null
        var outEnemyY: Float? = null
        var outEnemyW: Float? = null
        var outEnemyH: Float? = null
        var outHeadX: Float? = null
        var outHeadY: Float? = null
        var outHeadR: Float? = null
        var enemyConfidence = 0f
        var enemyMotionScore = 0f
        var movementDirection = EnemyMovementDirection.UNKNOWN
        var velocityX = 0f
        var rangeClass = TargetRangeClass.UNKNOWN

        if (candidate != null) {
            enemyDetected = true
            enemyMotionScore = candidate.motionScore

            if (!hasSmoothEnemy) {
                smoothEnemyLeft = candidate.left
                smoothEnemyTop = candidate.top
                smoothEnemyRight = candidate.right
                smoothEnemyBottom = candidate.bottom
                smoothHeadX = candidate.headX
                smoothHeadY = candidate.headY
                smoothHeadR = candidate.headRadiusNorm
                prevEnemyCenterX = candidate.centerX
                prevEnemyTimestampMs = timestampMs
                smoothEnemyVx = 0f
                hasSmoothEnemy = true
                enemyStreak = 1
            } else {
                val prevCx = (smoothEnemyLeft + smoothEnemyRight) * 0.5f
                val jump = abs(candidate.centerX - prevCx)
                val alpha = if (jump > 0.14f) 0.78f else ENEMY_EMA_ALPHA

                smoothEnemyLeft += alpha * (candidate.left - smoothEnemyLeft)
                smoothEnemyTop += alpha * (candidate.top - smoothEnemyTop)
                smoothEnemyRight += alpha * (candidate.right - smoothEnemyRight)
                smoothEnemyBottom += alpha * (candidate.bottom - smoothEnemyBottom)
                smoothHeadX += alpha * (candidate.headX - smoothHeadX)
                smoothHeadY += alpha * (candidate.headY - smoothHeadY)
                smoothHeadR += alpha * (candidate.headRadiusNorm - smoothHeadR)

                val currCx = (smoothEnemyLeft + smoothEnemyRight) * 0.5f
                val dtSec = ((timestampMs - prevEnemyTimestampMs).coerceIn(25L, 600L)) / 1000f
                val instantVx = (currCx - prevEnemyCenterX) / dtSec
                smoothEnemyVx = smoothEnemyVx * 0.58f + instantVx * 0.42f

                prevEnemyCenterX = currCx
                prevEnemyTimestampMs = timestampMs
                enemyStreak = min(enemyStreak + 1, 20)
            }

            val boxW = (smoothEnemyRight - smoothEnemyLeft).coerceIn(0.01f, 0.95f)
            val boxH = (smoothEnemyBottom - smoothEnemyTop).coerceIn(0.02f, 0.95f)
            val centerX = ((smoothEnemyLeft + smoothEnemyRight) * 0.5f).coerceIn(0f, 1f)
            val centerY = ((smoothEnemyTop + smoothEnemyBottom) * 0.5f).coerceIn(0f, 1f)

            outEnemyLeft = smoothEnemyLeft.coerceIn(0f, 1f)
            outEnemyTop = smoothEnemyTop.coerceIn(0f, 1f)
            outEnemyRight = smoothEnemyRight.coerceIn(0f, 1f)
            outEnemyBottom = smoothEnemyBottom.coerceIn(0f, 1f)
            outEnemyX = centerX
            outEnemyY = centerY
            outEnemyW = boxW
            outEnemyH = boxH
            outHeadX = smoothHeadX.coerceIn(0f, 1f)
            outHeadY = smoothHeadY.coerceIn(0f, 1f)
            outHeadR = smoothHeadR.coerceIn(0.014f, 0.11f)

            val temporalBoost = (enemyStreak / 5f).coerceIn(0.30f, 1f)
            enemyConfidence = (candidate.confidence * 0.78f + temporalBoost * 0.22f).coerceIn(0f, 1f)

            velocityX = smoothEnemyVx
            movementDirection = when {
                enemyStreak < 2 -> EnemyMovementDirection.STATIONARY
                smoothEnemyVx <= -MOVEMENT_DEADBAND_NORM_PER_SEC -> EnemyMovementDirection.LEFT
                smoothEnemyVx >= MOVEMENT_DEADBAND_NORM_PER_SEC -> EnemyMovementDirection.RIGHT
                else -> EnemyMovementDirection.STATIONARY
            }

            rangeClass = classifyRangeByApparentHeight(boxH)
        } else {
            resetEnemyState()
        }

        // Crosshair-to-Head relative alignment error (strictly computed from real detected features)
        val alignmentErrorX: Float?
        val alignmentErrorY: Float?
        val alignmentDistanceNorm: Float?
        if (enemyDetected && crosshairDetected && outHeadX != null && outHeadY != null && outChX != null && outChY != null) {
            alignmentErrorX = outHeadX - outChX // + = head is right of crosshair
            alignmentErrorY = outChY - outHeadY // + = head is above crosshair
            alignmentDistanceNorm = hypot(alignmentErrorX, alignmentErrorY)
        } else {
            alignmentErrorX = null
            alignmentErrorY = null
            alignmentDistanceNorm = null
        }

        val trackingConfidence = when {
            enemyDetected && crosshairDetected -> (enemyConfidence * 0.60f + crosshairConfidence * 0.40f)
            enemyDetected -> enemyConfidence * 0.72f
            crosshairDetected -> crosshairConfidence * 0.52f
            else -> 0f
        }.coerceIn(0f, 1f)

        // Swap luminance grid buffers for next real frame comparison
        if (prevLumaGrid.size != gridSize) {
            prevLumaGrid = currLumaGrid.copyOf()
        } else {
            System.arraycopy(currLumaGrid, 0, prevLumaGrid, 0, gridSize)
        }
        prevGridWidth = gridW
        prevGridHeight = gridH

        val processingTimeMs = (System.nanoTime() - startNs) / 1_000_000f

        val statusNote = when {
            !hasPrev -> "Calibrating baseline frame..."
            enemyDetected && crosshairDetected ->
                "${rangeClass.label} range • ${movementDirection.label} • ${(trackingConfidence * 100f).roundToInt()}% conf"
            enemyDetected ->
                "Enemy ${rangeClass.label} (${movementDirection.label}) • crosshair not locked"
            crosshairDetected && manualCorrection.enabled ->
                "Crosshair locked • no bot near manual anchor"
            crosshairDetected ->
                "Crosshair locked • waiting for enemy bot in ROI"
            manualCorrection.enabled ->
                "Manual anchor active • no target pixels passed threshold"
            visibleMovementScore > 0.08f ->
                "Screen movement active • zones clear"
            else ->
                "Live capture active • waiting for target"
        }

        return FrameAnalysisResult(
            timestampMs = timestampMs,
            engineName = engineName,
            processingTimeMs = processingTimeMs,
            detectionSource = detectionSource,
            crosshairDetected = crosshairDetected,
            detectedCrosshairX = outChX,
            detectedCrosshairY = outChY,
            crosshairContrastScore = crosshairContrastScore,
            crosshairConfidence = crosshairConfidence,
            crosshairDeltaX = chDeltaX,
            crosshairDeltaY = chDeltaY,
            crosshairMoveNorm = chMoveNorm,
            enemyDetected = enemyDetected,
            detectedEnemyLeft = outEnemyLeft,
            detectedEnemyTop = outEnemyTop,
            detectedEnemyRight = outEnemyRight,
            detectedEnemyBottom = outEnemyBottom,
            detectedEnemyX = outEnemyX,
            detectedEnemyY = outEnemyY,
            detectedEnemyWidthNorm = outEnemyW,
            detectedEnemyHeightNorm = outEnemyH,
            detectedHeadX = outHeadX,
            detectedHeadY = outHeadY,
            detectedHeadRadiusNorm = outHeadR,
            enemyConfidence = enemyConfidence,
            movementDirection = movementDirection,
            enemyVelocityXNormPerSec = velocityX,
            rangeClass = rangeClass,
            alignmentErrorX = alignmentErrorX,
            alignmentErrorY = alignmentErrorY,
            alignmentDistanceNorm = alignmentDistanceNorm,
            headDeltaYNormalized = alignmentErrorY,
            trackingConfidence = trackingConfidence,
            visibleMovementScore = visibleMovementScore,
            enemyMotionScore = enemyMotionScore,
            fireZoneVisualDelta = fireZoneVisualDelta,
            manualAnchorActive = manualCorrection.enabled,
            statusNote = statusNote
        )
    }

    /**
     * Extracts the dominant vertical human-proportioned foreground silhouette inside [roiLeft..roiRight, roiTop..roiBottom].
     * Returns null whenever real pixel contrast/motion does not form a plausible enemy bot silhouette.
     */
    private fun detectEnemyInRoi(
        buffer: ByteBuffer,
        width: Int,
        height: Int,
        rowStride: Int,
        pixelStride: Int,
        capacity: Int,
        step: Int,
        gridW: Int,
        gridH: Int,
        hasPrev: Boolean,
        roiLeft: Float,
        roiTop: Float,
        roiRight: Float,
        roiBottom: Float,
        colorDiffThreshold: Int
    ): CandidateEnemyBox? {
        val minGx = max(0, (roiLeft / step).toInt())
        val maxGx = min(gridW - 1, (roiRight / step).toInt())
        val minGy = max(0, (roiTop / step).toInt())
        val maxGy = min(gridH - 1, (roiBottom / step).toInt())
        if (maxGx - minGx < 3 || maxGy - minGy < 5) return null

        // Step A: Estimate local background RGB along the outer perimeter strip of the ROI
        var bgR = 0L
        var bgG = 0L
        var bgB = 0L
        var bgCount = 0

        for (gy in minGy..maxGy) {
            val py = min(height - 1, gy * step)
            val rowOffset = py * rowStride
            val isVertEdge = (gy == minGy || gy == maxGy)
            for (gx in minGx..maxGx) {
                val isHorizEdge = (gx == minGx || gx == maxGx)
                if (isVertEdge || isHorizEdge) {
                    val px = min(width - 1, gx * step)
                    val offset = rowOffset + px * pixelStride
                    if (offset + 2 < capacity) {
                        bgR += buffer.get(offset).toInt() and 0xFF
                        bgG += buffer.get(offset + 1).toInt() and 0xFF
                        bgB += buffer.get(offset + 2).toInt() and 0xFF
                        bgCount++
                    }
                }
            }
        }
        if (bgCount == 0) return null
        val meanBgR = (bgR / bgCount).toInt()
        val meanBgG = (bgG / bgCount).toInt()
        val meanBgB = (bgB / bgCount).toInt()

        // Step B: Reset column projection scratch arrays for this ROI
        for (gx in minGx..maxGx) {
            colCounts[gx] = 0
            colMinY[gx] = Int.MAX_VALUE
            colMaxY[gx] = Int.MIN_VALUE
        }

        var roiTotalCells = 0
        var roiActiveCells = 0
        var roiMotionSum = 0L
        var contrastStrengthSum = 0L

        // Step C: Build per-column foreground projection (background color contrast OR temporal motion)
        for (gy in minGy..maxGy) {
            val py = min(height - 1, gy * step)
            val rowOffset = py * rowStride
            for (gx in minGx..maxGx) {
                val px = min(width - 1, gx * step)
                val offset = rowOffset + px * pixelStride
                if (offset + 2 < capacity) {
                    roiTotalCells++
                    val r = buffer.get(offset).toInt() and 0xFF
                    val g = buffer.get(offset + 1).toInt() and 0xFF
                    val b = buffer.get(offset + 2).toInt() and 0xFF

                    val colorDiff = abs(r - meanBgR) + abs(g - meanBgG) + abs(b - meanBgB)
                    val idx = gy * gridW + gx
                    val motionDelta = if (hasPrev) abs(currLumaGrid[idx] - prevLumaGrid[idx]) else 0
                    roiMotionSum += motionDelta

                    if (colorDiff >= colorDiffThreshold || motionDelta >= 24) {
                        roiActiveCells++
                        contrastStrengthSum += max(colorDiff, motionDelta * 4)
                        colCounts[gx]++
                        if (gy < colMinY[gx]) colMinY[gx] = gy
                        if (gy > colMaxY[gx]) colMaxY[gx] = gy
                    }
                }
            }
        }

        val roiFillRatio = if (roiTotalCells > 0) roiActiveCells.toFloat() / roiTotalCells else 0f
        if (roiActiveCells < 14 || roiFillRatio !in 0.04f..0.78f) return null

        // Step D: Isolate the strongest contiguous vertical column band (rejects scattered noise)
        val roiGridH = max(1, maxGy - minGy + 1)
        val minColHeightCells = max(2, (roiGridH * 0.12f).roundToInt())

        var bestStartGx = -1
        var bestEndGx = -1
        var bestBandScore = 0

        var runStart = -1
        var runScore = 0
        var gapTolerance = 0

        for (gx in minGx..maxGx) {
            val activeInCol = colCounts[gx] >= minColHeightCells
            if (activeInCol) {
                if (runStart == -1) {
                    runStart = gx
                    runScore = 0
                }
                runScore += colCounts[gx]
                gapTolerance = 0
                if (runScore > bestBandScore) {
                    bestBandScore = runScore
                    bestStartGx = runStart
                    bestEndGx = gx
                }
            } else if (runStart != -1) {
                gapTolerance++
                if (gapTolerance > 1) {
                    runStart = -1
                    runScore = 0
                    gapTolerance = 0
                }
            }
        }

        if (bestStartGx < 0 || bestEndGx < bestStartGx || bestBandScore < 12) return null

        // Compute tight vertical body bounds across the winning horizontal band
        var bandTopGy = Int.MAX_VALUE
        var bandBottomGy = Int.MIN_VALUE
        var weightedCx = 0.0
        var weightSum = 0.0
        for (gx in bestStartGx..bestEndGx) {
            val c = colCounts[gx]
            if (c > 0) {
                if (colMinY[gx] < bandTopGy) bandTopGy = colMinY[gx]
                if (colMaxY[gx] > bandBottomGy) bandBottomGy = colMaxY[gx]
                weightedCx += gx * c
                weightSum += c
            }
        }
        if (bandTopGy >= bandBottomGy || weightSum <= 0.0) return null

        val leftPx = (bestStartGx * step).toFloat().coerceIn(0f, (width - 1).toFloat())
        val rightPx = ((bestEndGx + 1) * step).toFloat().coerceIn(leftPx + step, width.toFloat())
        val topPx = (bandTopGy * step).toFloat().coerceIn(0f, (height - 1).toFloat())
        val bottomPx = ((bandBottomGy + 1) * step).toFloat().coerceIn(topPx + step, height.toFloat())

        val bodyW = rightPx - leftPx
        val bodyH = bottomPx - topPx
        val heightNorm = bodyH / height.toFloat()
        val widthNorm = bodyW / width.toFloat()
        val aspectRatio = bodyH / max(1f, bodyW)

        // Human silhouette geometry check: must be reasonably vertical and visible in size
        if (heightNorm < 0.045f || widthNorm < 0.012f || aspectRatio !in 0.95f..5.2f) {
            return null
        }

        val bandAreaCells = max(1, (bestEndGx - bestStartGx + 1) * (bandBottomGy - bandTopGy + 1))
        val bandDensity = bestBandScore.toFloat() / bandAreaCells
        if (bandDensity < 0.16f) return null

        // Step E: Estimate Head Position from top 22% horizontal center of the detected silhouette
        val headEndGy = min(bandBottomGy, bandTopGy + max(1, ((bandBottomGy - bandTopGy) * 0.22f).roundToInt()))
        var headXAccum = 0.0
        var headCount = 0
        for (gy in bandTopGy..headEndGy) {
            val py = min(height - 1, gy * step)
            val rowOffset = py * rowStride
            for (gx in bestStartGx..bestEndGx) {
                val px = min(width - 1, gx * step)
                val offset = rowOffset + px * pixelStride
                if (offset + 2 < capacity) {
                    val r = buffer.get(offset).toInt() and 0xFF
                    val g = buffer.get(offset + 1).toInt() and 0xFF
                    val b = buffer.get(offset + 2).toInt() and 0xFF
                    val colorDiff = abs(r - meanBgR) + abs(g - meanBgG) + abs(b - meanBgB)
                    val idx = gy * gridW + gx
                    val motionDelta = if (hasPrev) abs(currLumaGrid[idx] - prevLumaGrid[idx]) else 0
                    if (colorDiff >= colorDiffThreshold || motionDelta >= 24) {
                        headXAccum += px
                        headCount++
                    }
                }
            }
        }

        val bodyCenterXNorm = ((weightedCx / weightSum) * step / width).toFloat().coerceIn(0f, 1f)
        val bodyCenterYNorm = (((topPx + bottomPx) * 0.5f) / height).coerceIn(0f, 1f)
        val headXNorm = if (headCount > 0) {
            (headXAccum / headCount / width).toFloat().coerceIn(leftPx / width, rightPx / width)
        } else {
            bodyCenterXNorm
        }
        val headYNorm = ((topPx + bodyH * 0.12f) / height).coerceIn(0.02f, 0.98f)
        val minDim = min(width, height).toFloat()
        val headRadiusPx = min(bodyW * 0.36f, bodyH * 0.135f).coerceAtLeast(step * 1.4f)
        val headRadiusNorm = (headRadiusPx / minDim).coerceIn(0.015f, 0.095f)

        // Honest visual confidence based on contrast, vertical proportion, and silhouette compactness
        val avgContrast = (contrastStrengthSum.toFloat() / max(1, roiActiveCells) / 180f).coerceIn(0f, 1f)
        val aspectScore = (1f - abs(aspectRatio - 2.3f) / 2.6f).coerceIn(0.25f, 1f)
        val densityScore = (bandDensity / 0.65f).coerceIn(0.20f, 1f)
        val motionScore = if (roiTotalCells > 0) {
            ((roiMotionSum.toFloat() / roiTotalCells) / 36f).coerceIn(0f, 1f)
        } else {
            0f
        }
        val confidence = (
            avgContrast * 0.42f +
                aspectScore * 0.30f +
                densityScore * 0.28f
            ).coerceIn(0.15f, 0.98f)

        return CandidateEnemyBox(
            left = (leftPx / width).coerceIn(0f, 1f),
            top = (topPx / height).coerceIn(0f, 1f),
            right = (rightPx / width).coerceIn(0f, 1f),
            bottom = (bottomPx / height).coerceIn(0f, 1f),
            centerX = bodyCenterXNorm,
            centerY = bodyCenterYNorm,
            headX = headXNorm,
            headY = headYNorm,
            headRadiusNorm = headRadiusNorm,
            confidence = confidence,
            motionScore = motionScore
        )
    }

    companion object {
        private const val CROSSHAIR_EMA_ALPHA = 0.56f
        private const val ENEMY_EMA_ALPHA = 0.44f
        private const val MOVEMENT_DEADBAND_NORM_PER_SEC = 0.042f

        fun classifyRangeByApparentHeight(heightNorm: Float): TargetRangeClass {
            return when {
                heightNorm >= 0.24f -> TargetRangeClass.SHORT
                heightNorm >= 0.115f -> TargetRangeClass.MID
                heightNorm > 0.03f -> TargetRangeClass.LONG
                else -> TargetRangeClass.UNKNOWN
            }
        }
    }
}
