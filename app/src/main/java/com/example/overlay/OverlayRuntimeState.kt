package com.example.overlay

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Shared runtime telemetry bridge between ScreenAnalysisService and Jetpack Compose UI.
 */
object OverlayRuntimeState {
    private val _snapshot = MutableStateFlow(LiveOverlayRuntimeSnapshot())
    val snapshot: StateFlow<LiveOverlayRuntimeSnapshot> = _snapshot.asStateFlow()

    fun update(transform: (LiveOverlayRuntimeSnapshot) -> LiveOverlayRuntimeSnapshot) {
        _snapshot.update(transform)
    }

    fun updateManualCorrection(transform: (ManualTargetCorrection) -> ManualTargetCorrection) {
        _snapshot.update { prev ->
            prev.copy(
                manualCorrection = transform(prev.manualCorrection).copy(
                    updatedAtMs = System.currentTimeMillis()
                )
            )
        }
    }

    fun clearManualCorrection() {
        _snapshot.update { prev ->
            prev.copy(
                manualCorrection = ManualTargetCorrection(
                    enabled = false,
                    updatedAtMs = System.currentTimeMillis()
                )
            )
        }
    }

    fun setRecordingSamples(enabled: Boolean) {
        _snapshot.update { prev -> prev.copy(recordingSamples = enabled) }
    }

    fun resetToIdle(errorMessage: String? = null) {
        val prevManual = _snapshot.value.manualCorrection
        val prevRecording = _snapshot.value.recordingSamples
        _snapshot.value = LiveOverlayRuntimeSnapshot(
            status = if (errorMessage != null) OverlayServiceStatus.ERROR else OverlayServiceStatus.IDLE,
            analysisEnabled = false,
            recordingSamples = prevRecording,
            manualCorrection = prevManual,
            errorMessage = errorMessage
        )
    }
}
