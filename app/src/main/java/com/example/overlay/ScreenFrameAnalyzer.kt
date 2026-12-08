package com.example.overlay

import android.media.Image
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Real RGBA pixel analyzer operating on live MediaProjection ImageReader frames.
 *
 * Strictly computes observables from actual frame bytes:
 * - Crosshair contrast & reticle centroid inside the calibrated Crosshair zone
 * - Enemy silhouette contrast/motion & upper head-region centroid inside the Enemy box
 * - Frame-to-frame visible screen movement and Fire Button visual delta
 *
 * Never synthesizes or fabricates detections. When a feature does not meet real visual
 * thresholds, detection flags remain false and coordinates remain null.
 */
class ScreenFrameAnalyzer {

    private var prevGridWidth = 0
    private var prevGridHeight = 0
    private var prevLumaGrid: IntArray = IntArray(0)

    fun reset() {
        prevGridWidth = 0
        prevGridHeight = 0
        prevLumaGrid = IntArray(0)
    }

    fun analyze(
        image: Image,
        config: OverlayCalibrationConfig,
        timestampMs: Long = System.currentTimeMillis()
    ): FrameAnalysisResult {
        val width = image.width
        val height = image.height
        if (width <= 8 || height <= 8) {
            return FrameAnalysisResult(
                timestampMs = timestampMs,
                statusNote = "Invalid frame dimensions"
            )
        }

        val plane = image.planes.firstOrNull() ?: return FrameAnalysisResult(
            timestampMs = timestampMs,
            statusNote = "No image plane available"
        )
        val buffer = plane.buffer
        val pixelStride = plane.pixelStride
        val rowStride = plane.rowStride
        val capacity = buffer.capacity()
        if (pixelStride < 3 || rowStride < width * pixelStride) {
            return FrameAnalysisResult(
                timestampMs = timestampMs,
                statusNote = "Unsupported pixel layout"
            )
        }

        // Downsample step so analysis runs smoothly at 10-12 FPS on mobile CPUs.
        val step = max(2, min(width, height) / 140)
        val gridW = (width + step - 1) / step
        val gridH = (height + step - 1) / step
        val gridSize = gridW * gridH

        val hasPrev = (prevGridWidth == gridW && prevGridHeight == gridH && prevLumaGrid.size == gridSize)
        val currLumaGrid = IntArray(gridSize)

        val minDim = min(width, height).toFloat()

        // Precompute Fire Button circle bounds in pixel space
        val fireCx = config.fireButtonZone.centerX * width
        val fireCy = config.fireButtonZone.centerY * height
        val fireR = config.fireButtonZone.radiusFraction * minDim
        val fireRSq = fireR * fireR

        // Precompute Crosshair circle bounds in pixel space
        val chCx = config.crosshairZone.centerX * width
        val chCy = config.crosshairZone.centerY * height
        val chR = config.crosshairZone.radiusFraction * minDim
        val chRSq = chR * chR
        val chOuterRSq = (chR * 1.18f) * (chR * 1.18f)

        // Precompute Enemy box bounds in pixel space
        val enemyHalfW = (config.enemyZone.widthFraction * width) * 0.5f
        val enemyHalfH = (config.enemyZone.heightFraction * height) * 0.5f
        val enemyLeft = (config.enemyZone.centerX * width - enemyHalfW).coerceIn(0f, (width - 1).toFloat())
        val enemyRight = (config.enemyZone.centerX * width + enemyHalfW).coerceIn(enemyLeft + 2f, (width - 1).toFloat())
        val enemyTop = (config.enemyZone.centerY * height - enemyHalfH).coerceIn(0f, (height - 1).toFloat())
        val enemyBottom = (config.enemyZone.centerY * height + enemyHalfH).coerceIn(enemyTop + 2f, (height - 1).toFloat())
        val enemyBoxW = max(1f, enemyRight - enemyLeft)
        val enemyBoxH = max(1f, enemyBottom - enemyTop)

        // Global + Fire motion accumulators
        var totalMotionSum = 0L
        var totalGridSamples = 0
        var fireDeltaSum = 0L
        var fireSamples = 0

        // Enemy border background reference accumulators (for contrast segmentation)
        var enemyBorderR = 0L
        var enemyBorderG = 0L
        var enemyBorderB = 0L
        var enemyBorderCount = 0

        // Crosshair ring background reference accumulators
        var chRingLumaSum = 0L
        var chRingCount = 0

        // Pass 1: Build luminance grid, compute visible screen movement, fire delta, and local backgrounds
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

                    // Crosshair outer perimeter background luma
                    val dcx = x - chCx
                    val dcy = y - chCy
                    val chDistSq = dcx * dcx + dcy * dcy
                    if (chDistSq >= chRSq * 0.72f && chDistSq <= chOuterRSq) {
                        chRingLumaSum += luma
                        chRingCount++
                    }

                    // Enemy box border strip background RGB
                    if (x >= enemyLeft && x <= enemyRight && y >= enemyTop && y <= enemyBottom) {
                        val nearHorizEdge = (x - enemyLeft <= enemyBoxW * 0.14f) || (enemyRight - x <= enemyBoxW * 0.14f)
                        val nearVertEdge = (y - enemyTop <= enemyBoxH * 0.10f) || (enemyBottom - y <= enemyBoxH * 0.10f)
                        if (nearHorizEdge || nearVertEdge) {
                            enemyBorderR += r
                            enemyBorderG += g
                            enemyBorderB += b
                            enemyBorderCount++
                        }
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

        // Pass 2: Fine-grained Crosshair reticle detection inside Crosshair circle
        val chBgLuma = if (chRingCount > 0) (chRingLumaSum / chRingCount).toInt() else 110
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

                        // Detect bright reticle (white/cyan) or red aim-lock reticle contrasting local surround
                        val brightContrast = luma - chBgLuma
                        val isBrightReticle = luma >= 205 && brightContrast >= 42
                        val isRedReticle = r >= 180 && (r - g) >= 58 && (r - b) >= 58

                        if (isBrightReticle || isRedReticle) {
                            val weight = if (isRedReticle) {
                                ((r - max(g, b)) / 120.0).coerceIn(0.4, 2.0)
                            } else {
                                (brightContrast / 90.0).coerceIn(0.4, 2.0)
                            }
                            chFeatureCount++
                            chWeightedX += cx * weight
                            chWeightedY += cy * weight
                            chWeightSum += weight
                            chContrastAccum += weight
                        }
                    }
                }
                cx += chStep
            }
            cy += chStep
        }

        val chRatio = if (chTotalInside > 0) chFeatureCount.toFloat() / chTotalInside else 0f
        // Reject empty frames (too few pixels) and flat bright surfaces (too many pixels)
        val crosshairDetected = chFeatureCount >= 4 && chRatio in 0.004f..0.28f && chWeightSum > 0.0
        val detectedCrosshairX = if (crosshairDetected) {
            (chWeightedX / chWeightSum / width).toFloat().coerceIn(0f, 1f)
        } else {
            null
        }
        val detectedCrosshairY = if (crosshairDetected) {
            (chWeightedY / chWeightSum / height).toFloat().coerceIn(0f, 1f)
        } else {
            null
        }
        val crosshairContrastScore = if (crosshairDetected && chFeatureCount > 0) {
            ((chContrastAccum / chFeatureCount) / 1.5).toFloat().coerceIn(0f, 1f)
        } else {
            0f
        }

        // Pass 3: Enemy vertical box foreground/motion & upper head-region analysis
        val bgR = if (enemyBorderCount > 0) (enemyBorderR / enemyBorderCount).toInt() else 128
        val bgG = if (enemyBorderCount > 0) (enemyBorderG / enemyBorderCount).toInt() else 128
        val bgB = if (enemyBorderCount > 0) (enemyBorderB / enemyBorderCount).toInt() else 128

        val eMinGx = max(0, (enemyLeft / step).toInt())
        val eMaxGx = min(gridW - 1, (enemyRight / step).toInt())
        val eMinGy = max(0, (enemyTop / step).toInt())
        val eMaxGy = min(gridH - 1, (enemyBottom / step).toInt())

        var enemyTotalCells = 0
        var enemyActiveCells = 0
        var enemyMotionSum = 0L
        var enemySumX = 0.0
        var enemySumY = 0.0
        var minActiveY = Int.MAX_VALUE
        var maxActiveY = Int.MIN_VALUE

        // Keep active cell coordinates for accurate upper-silhouette head centroid estimation
        val activeXs = ArrayList<Int>(128)
        val activeYs = ArrayList<Int>(128)

        for (egy in eMinGy..eMaxGy) {
            val py = min(height - 1, egy * step)
            val rowOffset = py * rowStride
            for (egx in eMinGx..eMaxGx) {
                val px = min(width - 1, egx * step)
                val offset = rowOffset + px * pixelStride
                if (offset + 2 < capacity) {
                    enemyTotalCells++
                    val r = buffer.get(offset).toInt() and 0xFF
                    val g = buffer.get(offset + 1).toInt() and 0xFF
                    val b = buffer.get(offset + 2).toInt() and 0xFF

                    val colorDiff = abs(r - bgR) + abs(g - bgG) + abs(b - bgB)
                    val idx = egy * gridW + egx
                    val motionDelta = if (hasPrev) abs(currLumaGrid[idx] - prevLumaGrid[idx]) else 0
                    enemyMotionSum += motionDelta

                    val isForeground = colorDiff >= 96 || motionDelta >= 24
                    if (isForeground) {
                        enemyActiveCells++
                        enemySumX += px
                        enemySumY += py
                        if (py < minActiveY) minActiveY = py
                        if (py > maxActiveY) maxActiveY = py
                        activeXs.add(px)
                        activeYs.add(py)
                    }
                }
            }
        }

        val enemyFillRatio = if (enemyTotalCells > 0) enemyActiveCells.toFloat() / enemyTotalCells else 0f
        val enemyMotionScore = if (enemyTotalCells > 0) {
            ((enemyMotionSum.toFloat() / enemyTotalCells) / 36f).coerceIn(0f, 1f)
        } else {
            0f
        }
        val silhouetteSpanPx = if (maxActiveY > minActiveY) (maxActiveY - minActiveY) else 0
        val minVerticalSpanPx = (enemyBoxH * 0.18f).roundToInt()

        // Require coherent non-uniform silhouette (prevents solid walls/menus from false positives)
        val enemyDetected = enemyActiveCells >= 12 &&
            enemyFillRatio in 0.05f..0.76f &&
            silhouetteSpanPx >= minVerticalSpanPx

        var detectedEnemyX: Float? = null
        var detectedEnemyY: Float? = null
        var detectedHeadX: Float? = null
        var detectedHeadY: Float? = null

        if (enemyDetected) {
            detectedEnemyX = (enemySumX / enemyActiveCells / width).toFloat().coerceIn(0f, 1f)
            detectedEnemyY = (enemySumY / enemyActiveCells / height).toFloat().coerceIn(0f, 1f)

            // Estimate head centroid from top 24% vertical slice of the detected silhouette
            val headCutoffY = minActiveY + max(step * 2, (silhouetteSpanPx * 0.24f).roundToInt())
            var headXSum = 0.0
            var headYSum = 0.0
            var headCount = 0
            for (i in activeYs.indices) {
                val ay = activeYs[i]
                if (ay <= headCutoffY) {
                    headXSum += activeXs[i]
                    headYSum += ay
                    headCount++
                }
            }
            if (headCount > 0) {
                detectedHeadX = (headXSum / headCount / width).toFloat().coerceIn(0f, 1f)
                detectedHeadY = (headYSum / headCount / height).toFloat().coerceIn(0f, 1f)
            }
        }

        val refCrosshairY = detectedCrosshairY ?: config.crosshairZone.centerY
        val headDeltaYNormalized = detectedHeadY?.let { headY ->
            refCrosshairY - headY // Positive = head is above crosshair (manual upward drag needed)
        }

        // Persist current luminance grid for next real frame comparison
        prevGridWidth = gridW
        prevGridHeight = gridH
        prevLumaGrid = currLumaGrid

        val statusNote = when {
            !hasPrev -> "Calibrating baseline frame..."
            enemyDetected && crosshairDetected -> "Crosshair & enemy head region detected"
            enemyDetected -> "Enemy silhouette detected in box"
            crosshairDetected -> "Crosshair detected • no enemy in box"
            visibleMovementScore > 0.08f -> "Screen movement detected • zones clear"
            else -> "Live capture active • waiting for target"
        }

        return FrameAnalysisResult(
            timestampMs = timestampMs,
            crosshairDetected = crosshairDetected,
            detectedCrosshairX = detectedCrosshairX,
            detectedCrosshairY = detectedCrosshairY,
            crosshairContrastScore = crosshairContrastScore,
            enemyDetected = enemyDetected,
            detectedEnemyX = detectedEnemyX,
            detectedEnemyY = detectedEnemyY,
            detectedHeadX = detectedHeadX,
            detectedHeadY = detectedHeadY,
            visibleMovementScore = visibleMovementScore,
            enemyMotionScore = enemyMotionScore,
            fireZoneVisualDelta = fireZoneVisualDelta,
            headDeltaYNormalized = headDeltaYNormalized,
            statusNote = statusNote
        )
    }
}
