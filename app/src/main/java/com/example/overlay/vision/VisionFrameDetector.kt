package com.example.overlay.vision

import android.media.Image
import com.example.overlay.FrameAnalysisResult
import com.example.overlay.ManualTargetCorrection
import com.example.overlay.OverlayCalibrationConfig

/**
 * Replaceable on-device vision pipeline contract for analyzing live MediaProjection frames.
 *
 * Future phases can plug in an ML/TFLite/MediaPipe detector by implementing this interface
 * without changing ScreenAnalysisService, VisualOverlayCanvasView, or Room sample logging.
 */
interface VisionFrameDetector {
    val engineName: String

    fun reset()

    fun analyzeFrame(
        image: Image,
        config: OverlayCalibrationConfig,
        manualCorrection: ManualTargetCorrection = ManualTargetCorrection(),
        timestampMs: Long = System.currentTimeMillis()
    ): FrameAnalysisResult
}
