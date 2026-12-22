package com.giathinh.uthconnect

import android.animation.ValueAnimator
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.giathinh.uthconnect.core.designsystem.component.UthStartupBrandMark
import com.giathinh.uthconnect.core.designsystem.component.UthStartupSplashOverlay
import com.giathinh.uthconnect.core.designsystem.component.splashContentReveal
import com.giathinh.uthconnect.core.designsystem.component.uthScreenTransitionSpec
import com.giathinh.uthconnect.core.designsystem.theme.UTHConnectTheme
import com.giathinh.uthconnect.core.util.AppErrorReporter
import com.giathinh.uthconnect.data.push.PushIntentContract
import com.giathinh.uthconnect.domain.analytics.AnalyticsTracker
import com.giathinh.uthconnect.presentation.navigation.UthApp
import com.giathinh.uthconnect.presentation.studentassistant.StudentAssistantAiModeState
import com.google.firebase.FirebaseApp
import com.google.firebase.remoteconfig.ConfigUpdate
import com.google.firebase.remoteconfig.ConfigUpdateListener
import com.google.firebase.remoteconfig.ConfigUpdateListenerRegistration
import com.google.firebase.remoteconfig.FirebaseRemoteConfig
import com.google.firebase.remoteconfig.FirebaseRemoteConfigException
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import java.util.Locale
import javax.inject.Inject

/**
 * Single activity duy nhất của app. Mọi màn hình là Composable nằm trong
 * `NavHost` của [UthApp]; activity không chứa logic nghiệp vụ.
 *
 * `@AndroidEntryPoint` biến activity này thành **điểm vào DI duy nhất** của cả
 * cây Compose: Hilt thay `ViewModelProvider.Factory` mặc định bằng factory của nó,
 * nên `hiltViewModel()` trong các `…Route.kt` lấy được ViewModel mà không cần
 * truyền container thủ công.
 */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var analyticsTracker: AnalyticsTracker

    @Inject
    lateinit var assistantAiModeState: StudentAssistantAiModeState

    private var pushNotificationId by mutableStateOf<String?>(null)
    private val remoteConfigCoordinator: RemoteConfigGateCoordinator by lazy {
        RemoteConfigGateCoordinator(
            scope = lifecycleScope,
            backend = FirebaseRemoteConfigGateBackend(this, BuildConfig.DEBUG),
            currentVersion = BuildConfig.VERSION_NAME,
            isDebugBuild = BuildConfig.DEBUG,
        )
    }

    /**
     * Áp ngôn ngữ đã lưu **trước** khi dựng tài nguyên.
     *
     * Không dùng field `@Inject` ở đây vì Hilt injection chạy trong `onCreate`, tức là
     * sau `attachBaseContext`; [SettingsEntryPoint] là đường chính thức cho chỗ đó.
     * `applyOverrideConfiguration` (không phải `createConfigurationContext`) giữ nguyên
     * base context của activity nên window/insets/theme của app không đổi hành vi.
     */
    override fun attachBaseContext(newBase: Context) {
        val languageTag = EntryPointAccessors
            .fromApplication(newBase.applicationContext, SettingsEntryPoint::class.java)
            .settingsRepository()
            .currentLanguageTag()
        val configuration = Configuration(newBase.resources.configuration).apply {
            setLocale(Locale(languageTag))
        }
        applyOverrideConfiguration(configuration)
        super.attachBaseContext(newBase)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        pushNotificationId?.let { outState.putString(STATE_PENDING_PUSH_NOTIFICATION_ID, it) }
        super.onSaveInstanceState(outState)
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pushNotificationId = intent.getStringExtra(PushIntentContract.NOTIFICATION_ID)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        createNotificationChannel()
        val launchedFromHistory =
            (intent?.flags ?: 0) and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0
        pushNotificationId = savedInstanceState?.getString(STATE_PENDING_PUSH_NOTIFICATION_ID)
            ?: if (savedInstanceState == null && !launchedFromHistory) {
                intent?.getStringExtra(PushIntentContract.NOTIFICATION_ID)
            } else {
                null
            }
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        val skipSplash = savedInstanceState != null
        observeRemoteConfig()
        setContent {
            val gateUiState by remoteConfigCoordinator.state.collectAsStateWithLifecycle()
            val animationsEnabled = ValueAnimator.areAnimatorsEnabled()
            var isAuthRestoring by remember { mutableStateOf(true) }
            var splashDismissed by remember { mutableStateOf(skipSplash || !animationsEnabled) }
            UTHConnectTheme(darkTheme = false) {
                StartupGateContent(
                    gateUiState = gateUiState,
                    isAuthRestoring = isAuthRestoring,
                    showSplashOverlay = !splashDismissed,
                    onSplashFinished = { splashDismissed = true },
                    onRetry = { remoteConfigCoordinator.requestFetch(userInitiated = true) },
                    animationsEnabled = animationsEnabled,
                    availableContent = {
                        UthApp(
                            analyticsTracker = analyticsTracker,
                            studentAssistantEnabled = gateUiState.studentAssistantEnabled,
                            pushNotificationId = pushNotificationId,
                            onAuthRestoringChanged = { isAuthRestoring = it },
                            showAuthRestoringIndicator = splashDismissed,
                            onPushNavigationHandled = { id ->
                                if (pushNotificationId == id) {
                                    pushNotificationId = null
                                    intent?.removeExtra(PushIntentContract.NOTIFICATION_ID)
                                }
                            },
                        )
                    },
                )
            }
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(
                    PushIntentContract.CHANNEL_ID,
                    getString(R.string.notification_channel_updates),
                    NotificationManager.IMPORTANCE_HIGH,
                ).apply { description = getString(R.string.notification_channel_updates_description) },
            )
        }
    }

    @Suppress("TooGenericExceptionCaught")
    private fun observeRemoteConfig() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    remoteConfigCoordinator.state.collect { gateState ->
                        assistantAiModeState.update(gateState.studentAssistantAiEnabled)
                    }
                }
                remoteConfigCoordinator.requestFetch(userInitiated = false)
                val registration: ConfigUpdateListenerRegistration? =
                    if (FirebaseApp.getApps(this@MainActivity).isNotEmpty()) {
                        runCatching {
                            FirebaseRemoteConfig.getInstance().addOnConfigUpdateListener(
                                object : ConfigUpdateListener {
                                    override fun onUpdate(configUpdate: ConfigUpdate) {
                                        // SDK already fetched the updated config; serialize activate() behind any
                                        // active gate check instead of dropping the update or re-fetching.
                                        remoteConfigCoordinator.requestRealtimeActivation()
                                    }

                                    override fun onError(error: FirebaseRemoteConfigException) {
                                        AppErrorReporter.warn(
                                            "MainActivity",
                                            "Remote Config realtime listener error",
                                            error,
                                        )
                                    }
                                },
                            )
                        }.getOrNull()
                    } else {
                        null
                    }
                try {
                    awaitCancellation()
                } finally {
                    registration?.remove()
                }
            }
        }
    }

    companion object {
        private const val STATE_PENDING_PUSH_NOTIFICATION_ID = "pending_push_notification_id"
        internal const val RELEASE_FETCH_INTERVAL_SECONDS = 3600L
    }
}

@Composable
internal fun StartupGateContent(
    gateUiState: RemoteGateUiState,
    onRetry: () -> Unit,
    availableContent: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    isAuthRestoring: Boolean = false,
    showSplashOverlay: Boolean = false,
    onSplashFinished: () -> Unit = {},
    animationsEnabled: Boolean = ValueAnimator.areAnimatorsEnabled(),
) {
    val isAppReady = when (gateUiState.availability) {
        null -> false
        AppAvailability.AVAILABLE -> !isAuthRestoring
        else -> true
    }
    val splashExitProgress = remember { Animatable(0f) }

    Box(modifier = modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = gateUiState.availability,
            transitionSpec = { uthScreenTransitionSpec(animationsEnabled) },
            modifier = Modifier
                .fillMaxSize()
                .splashContentReveal(
                    active = showSplashOverlay && animationsEnabled,
                    exitProgress = splashExitProgress,
                ),
            label = "startup_gate_transition",
        ) { state ->
            when (state) {
                null -> Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    if (!showSplashOverlay) {
                        UthStartupBrandMark(tintWhite = false)
                    }
                }

                AppAvailability.AVAILABLE -> availableContent()

                else -> AvailabilityScreen(
                    state = state,
                    updateUrl = gateUiState.updateUrl,
                    isRetrying = gateUiState.isChecking,
                    onRetry = onRetry,
                )
            }
        }

        if (showSplashOverlay) {
            UthStartupSplashOverlay(
                appReady = isAppReady,
                onFinished = onSplashFinished,
                exitProgress = splashExitProgress,
                animationsEnabled = animationsEnabled,
            )
        }
    }
}
