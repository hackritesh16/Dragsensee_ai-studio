package com.example.overlay

import android.media.Image
import com.example.overlay.vision.HeuristicVisionPipeline
import com.example.overlay.vision.VisionFrameDetector

/**
 * Facade delegating live MediaProjection frame analysis to the active replaceable
 * [VisionFrameDetector] implementation.
 */
class ScreenFrameAnalyzer(
    private val detector: VisionFrameDetector = HeuristicVisionPipeline()
) {
    val engineName: String
        get() = detector.engineName

    fun reset() {
        detector.reset()
    }

    fun analyze(
        image: Image,
        config: OverlayCalibrationConfig,
        manualCorrection: ManualTargetCorrection = ManualTargetCorrection(),
        timestampMs: Long = System.currentTimeMillis()
    ): FrameAnalysisResult {
        return detector.analyzeFrame(
            image = image,
            config = config,
            manualCorrection = manualCorrection,
            timestampMs = timestampMs
        )
    }
}
