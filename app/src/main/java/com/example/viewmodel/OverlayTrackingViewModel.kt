package com.example.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.TrackingSampleEntity
import com.example.data.repository.TrackingSampleRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * ViewModel exposing locally recorded Room tracking samples for the Overlay Lab diagnostics UI.
 */
class OverlayTrackingViewModel(
    private val repository: TrackingSampleRepository
) : ViewModel() {

    val recentSamples: StateFlow<List<TrackingSampleEntity>> = repository.recentSamples
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = emptyList()
        )

    val totalSampleCount: StateFlow<Int> = repository.totalSampleCount
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = 0
        )

    val alignedPairCount: StateFlow<Int> = repository.alignedPairCount
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = 0
        )

    fun clearAllSamples() {
        viewModelScope.launch {
            repository.clearAllSamples()
        }
    }
}
