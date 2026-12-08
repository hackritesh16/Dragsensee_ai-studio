package com.example.ui.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.core.firebase.authStateFlow
import com.example.core.firebase.signOutUser
import com.example.data.repository.AiCoachRepository
import com.example.data.repository.FirestoreDragSenseRepository
import com.example.overlay.OverlayRuntimeState
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CalibrationScreen
import com.example.ui.screens.DragAnalysisScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.OverlayLabScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TrainingScreen
import com.example.ui.theme.AuroraCyan
import com.example.ui.theme.DeepSpaceSurface
import com.example.ui.theme.InkPrimary
import com.example.viewmodel.DragSenseViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

object AppRoutes {
    const val HOME = "home"
    const val TRAINING = "training"
    const val OVERLAY_LAB = "overlay_lab"
    const val CALIBRATION = "calibration"
    const val ANALYSIS = "analysis"
    const val HISTORY = "history"
    const val SETTINGS = "settings"
}

@Composable
fun DragSenseAppRoot(
    auth: FirebaseAuth = Firebase.auth
) {
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser

    if (user == null) {
        // Unauthenticated state: gate feature ViewModels and Firestore queries behind Google Sign-In.
        AuthScreen(onAuthSuccess = {})
    } else {
        // Key composition and ViewModel strictly by user.uid for clean account switching & sign-out teardown.
        key(user.uid) {
            AuthenticatedDragSenseApp(
                currentUserId = user.uid,
                userDisplayName = user.displayName.orEmpty().ifBlank { "Player" },
                userEmail = user.email.orEmpty()
            )
        }
    }
}

@Composable
private fun AuthenticatedDragSenseApp(
    currentUserId: String,
    userDisplayName: String,
    userEmail: String
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: DragSenseViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                DragSenseViewModel(
                    repository = FirestoreDragSenseRepository(db),
                    aiCoachRepository = AiCoachRepository(),
                    currentUserId = currentUserId
                )
            }
        }
    )

    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    val sessions by viewModel.sessions.collectAsStateWithLifecycle()
    val calibrations by viewModel.calibrations.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val analytics by viewModel.analytics.collectAsStateWithLifecycle()
    val selectedDrillMode by viewModel.selectedDrillMode.collectAsStateWithLifecycle()
    val selectedAnalysisSessionId by viewModel.selectedAnalysisSessionId.collectAsStateWithLifecycle()
    val aiCoachState by viewModel.aiCoachState.collectAsStateWithLifecycle()
    val syncError by viewModel.syncError.collectAsStateWithLifecycle()
    val overlayRuntime by OverlayRuntimeState.snapshot.collectAsStateWithLifecycle()

    LaunchedEffect(syncError) {
        val message = syncError
        if (!message.isNullOrBlank()) {
            snackbarHostState.showSnackbar(message)
            viewModel.dismissSyncError()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        NavHost(
            navController = navController,
            startDestination = AppRoutes.HOME,
            enterTransition = {
                fadeIn(animationSpec = tween(220)) + slideIntoContainer(
                    towards = AnimatedContentTransitionScope.SlideDirection.Start,
                    animationSpec = tween(240),
                    initialOffset = { it / 8 }
                )
            },
            exitTransition = {
                fadeOut(animationSpec = tween(180))
            },
            popEnterTransition = {
                fadeIn(animationSpec = tween(220))
            },
            popExitTransition = {
                fadeOut(animationSpec = tween(180)) + slideOutOfContainer(
                    towards = AnimatedContentTransitionScope.SlideDirection.End,
                    animationSpec = tween(220),
                    targetOffset = { it / 8 }
                )
            }
        ) {
            composable(AppRoutes.HOME) {
                HomeScreen(
                    settings = settings,
                    analytics = analytics,
                    recentSession = sessions.firstOrNull(),
                    selectedDrillMode = selectedDrillMode,
                    overlayStatus = overlayRuntime.status,
                    onSelectDrillMode = viewModel::selectDrillMode,
                    onStartTraining = { navController.navigate(AppRoutes.TRAINING) },
                    onOpenOverlayLab = { navController.navigate(AppRoutes.OVERLAY_LAB) },
                    onOpenCalibration = { navController.navigate(AppRoutes.CALIBRATION) },
                    onOpenDragAnalysis = { sessionId ->
                        viewModel.selectSessionForAnalysis(sessionId)
                        navController.navigate(AppRoutes.ANALYSIS)
                    },
                    onOpenHistory = { navController.navigate(AppRoutes.HISTORY) },
                    onOpenSettings = { navController.navigate(AppRoutes.SETTINGS) }
                )
            }

            composable(AppRoutes.OVERLAY_LAB) {
                OverlayLabScreen(
                    settings = settings,
                    onApplyGeneralSensitivity = viewModel::applyGeneralSensitivity,
                    onBack = { navController.popBackStack() }
                )
            }

            composable(AppRoutes.TRAINING) {
                TrainingScreen(
                    drillMode = selectedDrillMode,
                    settings = settings,
                    onSelectDrillMode = viewModel::selectDrillMode,
                    onSessionCompleted = { session ->
                        viewModel.recordTrainingSession(session)
                    },
                    onOpenDragAnalysis = {
                        navController.navigate(AppRoutes.ANALYSIS) {
                            popUpTo(AppRoutes.HOME)
                        }
                    },
                    onExit = { navController.popBackStack() }
                )
            }

            composable(AppRoutes.CALIBRATION) {
                CalibrationScreen(
                    settings = settings,
                    savedCalibrations = calibrations,
                    onComputeCalibration = viewModel::computeCalibrationProfile,
                    onSaveCalibration = { profile, applyNow ->
                        viewModel.saveAndOptionallyApplyCalibration(profile, applyNow)
                    },
                    onApplySavedCalibration = viewModel::applyCalibration,
                    onBack = { navController.popBackStack() }
                )
            }

            composable(AppRoutes.ANALYSIS) {
                DragAnalysisScreen(
                    sessions = sessions,
                    selectedSessionId = selectedAnalysisSessionId,
                    analytics = analytics,
                    settings = settings,
                    aiCoachState = aiCoachState,
                    onSelectSession = viewModel::selectSessionForAnalysis,
                    onRequestAiCoach = viewModel::requestAiDragAnalysis,
                    onApplyRecommendedSens = viewModel::applyGeneralSensitivity,
                    onStartTraining = {
                        navController.navigate(AppRoutes.TRAINING) {
                            popUpTo(AppRoutes.HOME)
                        }
                    },
                    onBack = { navController.popBackStack() }
                )
            }

            composable(AppRoutes.HISTORY) {
                HistoryScreen(
                    sessions = sessions,
                    calibrations = calibrations,
                    analytics = analytics,
                    onInspectSession = { sessionId ->
                        viewModel.selectSessionForAnalysis(sessionId)
                        navController.navigate(AppRoutes.ANALYSIS)
                    },
                    onDeleteSession = viewModel::deleteTrainingSession,
                    onApplyCalibration = viewModel::applyCalibration,
                    onDeleteCalibration = viewModel::deleteCalibration,
                    onStartTraining = { navController.navigate(AppRoutes.TRAINING) },
                    onOpenCalibration = { navController.navigate(AppRoutes.CALIBRATION) },
                    onBack = { navController.popBackStack() }
                )
            }

            composable(AppRoutes.SETTINGS) {
                SettingsScreen(
                    settings = settings,
                    userDisplayName = userDisplayName,
                    userEmail = userEmail,
                    onUpdateSettings = viewModel::updateSettings,
                    onResetDefaults = viewModel::resetSettingsToDefaults,
                    onClearHistory = viewModel::clearAllHistory,
                    onSignOut = {
                        signOutUser(
                            credentialManager = credentialManager,
                            scope = scope
                        )
                    },
                    onBack = { navController.popBackStack() }
                )
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(16.dp)
        ) { data ->
            Snackbar(
                snackbarData = data,
                containerColor = DeepSpaceSurface,
                contentColor = InkPrimary,
                actionColor = AuroraCyan
            )
        }
    }
}
