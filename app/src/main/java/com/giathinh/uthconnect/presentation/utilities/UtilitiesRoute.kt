package com.giathinh.uthconnect.presentation.utilities

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.giathinh.uthconnect.domain.analytics.AnalyticsScreen
import com.giathinh.uthconnect.domain.model.UtilityModuleId
import com.giathinh.uthconnect.presentation.navigation.analyticsScreen
import com.giathinh.uthconnect.presentation.navigation.uthNavEnterTransition
import com.giathinh.uthconnect.presentation.navigation.uthNavExitTransition
import com.giathinh.uthconnect.presentation.navigation.uthNavPopEnterTransition
import com.giathinh.uthconnect.presentation.navigation.uthNavPopExitTransition
import com.giathinh.uthconnect.presentation.utilities.campuses.CampusesScreen
import com.giathinh.uthconnect.presentation.utilities.settings.SettingsScreen
import com.giathinh.uthconnect.presentation.utilities.trainingpoint.TrainingPointScreen
import com.giathinh.uthconnect.presentation.utilities.tuition.TuitionScreen

/**
 * Tầng nối (route) của tab Tiện ích: Quản lý ViewModel và Navigation con
 * giữa Hub Tiện ích với các màn hình con tương ứng.
 */
@Composable
fun UtilitiesRoute(
    modifier: Modifier = Modifier,
    onScreen: (AnalyticsScreen) -> Unit = {},
    onOpenModule: (UtilityModuleId) -> Unit = {},
    onNavigateToTickets: () -> Unit = {},
    onNavigateToSchedule: () -> Unit = {},
    studentAssistantEnabled: Boolean = false,
    onNavigateToStudentAssistant: () -> Unit = {},
    viewModel: UtilitiesViewModel = hiltViewModel(),
    navController: NavHostController = rememberNavController(),
) {
    DisposableEffect(navController, onScreen) {
        val listener = NavController.OnDestinationChangedListener { _, destination, _ ->
            destination.analyticsScreen()?.let(onScreen)
        }
        navController.addOnDestinationChangedListener(listener)
        onDispose { navController.removeOnDestinationChangedListener(listener) }
    }
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val tuitionState by viewModel.tuitionState.collectAsStateWithLifecycle()
    val trainingPointState by viewModel.trainingPointState.collectAsStateWithLifecycle()
    val settingsState by viewModel.settingsState.collectAsStateWithLifecycle()

    // Đổi ngôn ngữ chỉ có hiệu lực khi activity dựng lại tài nguyên: Locale được áp
    // trong `MainActivity.attachBaseContext`, chạy trước mọi Composable.
    val context = LocalContext.current
    LaunchedEffect(viewModel, context) {
        viewModel.events.collect { event ->
            when (event) {
                UtilitiesEvent.LanguageChanged -> activityOf(context)?.recreate()
            }
        }
    }

    NavHost(
        navController = navController,
        startDestination = UtilitiesDestination.Hub,
        modifier = modifier,
        enterTransition = uthNavEnterTransition(),
        exitTransition = uthNavExitTransition(),
        popEnterTransition = uthNavPopEnterTransition(),
        popExitTransition = uthNavPopExitTransition(),
    ) {
        composable<UtilitiesDestination.Hub> {
            UtilitiesScreen(
                uiState = uiState,
                onAction = { action ->
                    if (action is UtilitiesAction.OpenModule) {
                        if (uiState.modules.any { it.id == action.moduleId && it.enabled }) {
                            onOpenModule(action.moduleId)
                        }
                    } else {
                        viewModel.onAction(action)
                    }
                },
                onNavigateToTuition = { navController.navigate(UtilitiesDestination.Tuition) },
                onNavigateToTrainingPoint = { navController.navigate(UtilitiesDestination.TrainingPoint) },
                onNavigateToCampuses = { navController.navigate(UtilitiesDestination.Campuses) },
                onNavigateToSettings = { navController.navigate(UtilitiesDestination.Settings) },
                onNavigateToTickets = onNavigateToTickets,
                onNavigateToSchedule = onNavigateToSchedule,
                studentAssistantEnabled = studentAssistantEnabled,
                onNavigateToStudentAssistant = onNavigateToStudentAssistant,
            )
        }

        composable<UtilitiesDestination.Tuition> {
            TuitionScreen(
                uiState = tuitionState,
                onBack = { navController.popBackStack() },
            )
        }

        composable<UtilitiesDestination.TrainingPoint> {
            TrainingPointScreen(
                uiState = trainingPointState,
                onBack = { navController.popBackStack() },
            )
        }

        composable<UtilitiesDestination.Campuses> {
            CampusesScreen(
                onBack = { navController.popBackStack() },
            )
        }

        composable<UtilitiesDestination.Settings> {
            SettingsScreen(
                uiState = settingsState,
                onToggleTuitionReminder = { viewModel.onAction(UtilitiesAction.TuitionReminderChanged(it)) },
                onToggleTrainingPointNotif = { viewModel.onAction(UtilitiesAction.TrainingPointNotifChanged(it)) },
                onSelectLanguage = { viewModel.onAction(UtilitiesAction.LanguageSelected(it)) },
                onBack = { navController.popBackStack() },
            )
        }
    }
}

/** Settings entry point used by flows outside the nested Utilities navigation graph. */
@Composable
fun SettingsRoute(
    modifier: Modifier = Modifier,
    onBack: () -> Unit,
    viewModel: UtilitiesViewModel = hiltViewModel(),
) {
    val settingsState by viewModel.settingsState.collectAsStateWithLifecycle()

    val context = LocalContext.current
    LaunchedEffect(viewModel, context) {
        viewModel.events.collect { event ->
            when (event) {
                UtilitiesEvent.LanguageChanged -> activityOf(context)?.recreate()
            }
        }
    }

    SettingsScreen(
        modifier = modifier,
        uiState = settingsState,
        onToggleTuitionReminder = { viewModel.onAction(UtilitiesAction.TuitionReminderChanged(it)) },
        onToggleTrainingPointNotif = { viewModel.onAction(UtilitiesAction.TrainingPointNotifChanged(it)) },
        onSelectLanguage = { viewModel.onAction(UtilitiesAction.LanguageSelected(it)) },
        onBack = onBack,
    )
}

/**
 * `LocalContext` trong `NavHost` là `ContextThemeWrapper`, cast thẳng ra Activity không
 * được — phải đi ngược chuỗi `baseContext` (cùng cách `AuthRoute` đọc intent deep link).
 */
private fun activityOf(context: Context): Activity? {
    var current = context
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}
