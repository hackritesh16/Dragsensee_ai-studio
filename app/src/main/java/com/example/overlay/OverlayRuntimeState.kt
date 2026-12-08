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

    fun resetToIdle(errorMessage: String? = null) {
        _snapshot.value = LiveOverlayRuntimeSnapshot(
            status = if (errorMessage != null) OverlayServiceStatus.ERROR else OverlayServiceStatus.IDLE,
            analysisEnabled = false,
            errorMessage = errorMessage
        )
    }
}
