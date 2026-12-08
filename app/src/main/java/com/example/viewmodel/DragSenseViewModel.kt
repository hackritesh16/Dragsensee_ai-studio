package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.model.AggregateAnalytics
import com.example.core.model.AiCoachInsight
import com.example.core.model.CalibrationProfile
import com.example.core.model.CrosshairStyle
import com.example.core.model.DrillMode
import com.example.core.model.TrainingSession
import com.example.core.model.UserSettings
import com.example.data.repository.AiCoachRepository
import com.example.data.repository.FirestoreDragSenseRepository
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val TAG = "DragSenseViewModel"
private const val STOP_TIMEOUT_MS = 5000L

sealed interface SyncDataState<out T> {
    data object Loading : SyncDataState<Nothing>
    data class Success<T>(val data: T) : SyncDataState<T>
    data class Error(val message: String) : SyncDataState<Nothing>
}

sealed interface AiCoachUiState {
    data object Idle : AiCoachUiState
    data object Loading : AiCoachUiState
    data class Success(val insight: AiCoachInsight) : AiCoachUiState
    data class Error(val message: String) : AiCoachUiState
}

class DragSenseViewModel(
    private val repository: FirestoreDragSenseRepository,
    private val aiCoachRepository: AiCoachRepository,
    private val currentUserId: String
) : ViewModel() {

    private val _syncError = MutableStateFlow<String?>(null)
    val syncError: StateFlow<String?> = _syncError.asStateFlow()

    val sessionsState: StateFlow<SyncDataState<List<TrainingSession>>> =
        repository.observeSessions(currentUserId)
            .map<List<TrainingSession>, SyncDataState<List<TrainingSession>>> {
                SyncDataState.Success(it)
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing sessions", rootError)
                _syncError.value = rootError.localizedMessage ?: "Failed to sync training sessions."
                emit(SyncDataState.Error(rootError.localizedMessage ?: "Failed to sync training sessions."))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), SyncDataState.Loading)

    val sessions: StateFlow<List<TrainingSession>> = sessionsState
        .map { state -> (state as? SyncDataState.Success)?.data ?: emptyList() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val calibrationsState: StateFlow<SyncDataState<List<CalibrationProfile>>> =
        repository.observeCalibrations(currentUserId)
            .map<List<CalibrationProfile>, SyncDataState<List<CalibrationProfile>>> {
                SyncDataState.Success(it)
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing calibrations", rootError)
                _syncError.value = rootError.localizedMessage ?: "Failed to sync calibrations."
                emit(SyncDataState.Error(rootError.localizedMessage ?: "Failed to sync calibrations."))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), SyncDataState.Loading)

    val calibrations: StateFlow<List<CalibrationProfile>> = calibrationsState
        .map { state -> (state as? SyncDataState.Success)?.data ?: emptyList() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val settingsState: StateFlow<SyncDataState<UserSettings>> =
        repository.observeSettings(currentUserId)
            .map<UserSettings, SyncDataState<UserSettings>> { SyncDataState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing settings", rootError)
                _syncError.value = rootError.localizedMessage ?: "Failed to sync settings."
                emit(SyncDataState.Error(rootError.localizedMessage ?: "Failed to sync settings."))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), SyncDataState.Loading)

    val settings: StateFlow<UserSettings> = settingsState
        .map { state -> (state as? SyncDataState.Success)?.data ?: UserSettings() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UserSettings())

    val analytics: StateFlow<AggregateAnalytics> = sessions
        .map { repository.computeAggregateAnalytics(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), AggregateAnalytics())

    private val _selectedDrillMode = MutableStateFlow(DrillMode.ONE_TAP_DRAG)
    val selectedDrillMode: StateFlow<DrillMode> = _selectedDrillMode.asStateFlow()

    private val _selectedAnalysisSessionId = MutableStateFlow<String?>(null)
    val selectedAnalysisSessionId: StateFlow<String?> = _selectedAnalysisSessionId.asStateFlow()

    private val _aiCoachState = MutableStateFlow<AiCoachUiState>(AiCoachUiState.Idle)
    val aiCoachState: StateFlow<AiCoachUiState> = _aiCoachState.asStateFlow()

    fun dismissSyncError() {
        _syncError.value = null
    }

    fun selectDrillMode(mode: DrillMode) {
        _selectedDrillMode.value = mode
    }

    fun selectSessionForAnalysis(sessionId: String?) {
        _selectedAnalysisSessionId.value = sessionId
        _aiCoachState.value = AiCoachUiState.Idle
    }

    fun recordTrainingSession(session: TrainingSession, onSaved: (String) -> Unit = {}) {
        viewModelScope.launch {
            repository.saveTrainingSession(currentUserId, session)
                .onSuccess { savedId ->
                    _selectedAnalysisSessionId.value = savedId
                    _aiCoachState.value = AiCoachUiState.Idle
                    onSaved(savedId)
                }
                .onFailure { err ->
                    _syncError.value = err.localizedMessage ?: "Unable to save training session."
                }
        }
    }

    fun deleteTrainingSession(sessionId: String) {
        viewModelScope.launch {
            repository.deleteTrainingSession(currentUserId, sessionId)
                .onSuccess {
                    if (_selectedAnalysisSessionId.value == sessionId) {
                        _selectedAnalysisSessionId.value = null
                    }
                }
                .onFailure { err ->
                    _syncError.value = err.localizedMessage ?: "Unable to delete session."
                }
        }
    }

    fun computeCalibrationProfile(
        startingSens: Int,
        overshootRatios: List<Float>,
        angleDeviations: List<Float>
    ): CalibrationProfile {
        return repository.computeCalibrationFromSwipes(
            startingGeneralSens = startingSens,
            overshootRatios = overshootRatios,
            angleDeviations = angleDeviations
        )
    }

    fun saveAndOptionallyApplyCalibration(
        profile: CalibrationProfile,
        applyNow: Boolean,
        onDone: () -> Unit = {}
    ) {
        viewModelScope.launch {
            repository.saveCalibration(currentUserId, profile, applyNow, settings.value)
                .onSuccess { onDone() }
                .onFailure { err ->
                    _syncError.value = err.localizedMessage ?: "Unable to save calibration profile."
                }
        }
    }

    fun applyCalibration(profile: CalibrationProfile) {
        viewModelScope.launch {
            repository.applyCalibrationProfile(currentUserId, profile, settings.value)
                .onFailure { err ->
                    _syncError.value = err.localizedMessage ?: "Unable to apply calibration profile."
                }
        }
    }

    fun deleteCalibration(calibrationId: String) {
        viewModelScope.launch {
            repository.deleteCalibration(currentUserId, calibrationId)
                .onFailure { err ->
                    _syncError.value = err.localizedMessage ?: "Unable to delete calibration profile."
                }
        }
    }

    fun updateSettings(transform: (UserSettings) -> UserSettings) {
        viewModelScope.launch {
            val updated = transform(settings.value)
            repository.saveSettings(currentUserId, updated)
                .onFailure { err ->
                    _syncError.value = err.localizedMessage ?: "Unable to save settings."
                }
        }
    }

    fun applyGeneralSensitivity(newGeneral: Int) {
        val clamped = newGeneral.coerceIn(0, 200)
        updateSettings { it.copy(generalSensitivity = clamped) }
    }

    fun updateCrosshairStyle(style: CrosshairStyle) {
        updateSettings { it.copy(crosshairStyle = style) }
    }

    fun resetSettingsToDefaults() {
        viewModelScope.launch {
            repository.saveSettings(currentUserId, UserSettings())
                .onFailure { err ->
                    _syncError.value = err.localizedMessage ?: "Unable to reset settings."
                }
        }
    }

    fun clearAllHistory() {
        viewModelScope.launch {
            repository.clearAllUserHistory(currentUserId)
                .onSuccess {
                    _selectedAnalysisSessionId.value = null
                    _aiCoachState.value = AiCoachUiState.Idle
                }
                .onFailure { err ->
                    _syncError.value = err.localizedMessage ?: "Unable to clear history."
                }
        }
    }

    fun requestAiDragAnalysis(focusSession: TrainingSession?) {
        viewModelScope.launch {
            _aiCoachState.value = AiCoachUiState.Loading
            try {
                val insight = aiCoachRepository.analyzeDragTelemetry(
                    session = focusSession,
                    analytics = analytics.value,
                    settings = settings.value
                )
                _aiCoachState.value = AiCoachUiState.Success(insight)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI Coach timed out", e)
                _aiCoachState.value = AiCoachUiState.Error(
                    "AI Coach timed out. Check your connection and try again."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI Coach request failed", e)
                _aiCoachState.value = AiCoachUiState.Error(
                    e.localizedMessage ?: "Unable to reach AI Coach right now."
                )
            }
        }
    }
}
