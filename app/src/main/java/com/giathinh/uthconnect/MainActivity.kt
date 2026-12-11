package com.giathinh.uthconnect

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.giathinh.uthconnect.core.designsystem.theme.UTHConnectTheme
import com.giathinh.uthconnect.core.util.AppErrorReporter
import com.giathinh.uthconnect.data.push.PushIntentContract
import com.giathinh.uthconnect.domain.analytics.AnalyticsTracker
import com.giathinh.uthconnect.domain.model.ThemeMode
import com.giathinh.uthconnect.domain.repository.SettingsRepository
import com.giathinh.uthconnect.presentation.navigation.UthApp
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
    lateinit var settingsRepository: SettingsRepository

    @Inject
    lateinit var analyticsTracker: AnalyticsTracker

    /**
     * Chế độ giao diện người dùng chọn trong Cài đặt. `by mutableStateOf` để đổi mode
     * là recompose ngay, không cần dựng lại activity.
     */
    private var themeMode by mutableStateOf(ThemeMode.SYSTEM)
    private var pushNotificationId by mutableStateOf<String?>(null)
    private val remoteConfigCoordinator: RemoteConfigGateCoordinator by lazy {
        RemoteConfigGateCoordinator(
            scope = lifecycleScope,
            backend = FirebaseRemoteConfigGateBackend(this, BuildConfig.DEBUG),
            currentVersion = BuildConfig.VERSION_NAME,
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
        enableEdgeToEdge()
        observeThemeMode()
        observeRemoteConfig()
        setContent {
            val gateUiState by remoteConfigCoordinator.state.collectAsStateWithLifecycle()
            UTHConnectTheme(darkTheme = themeMode.resolveDarkTheme(isSystemInDarkTheme())) {
                when (val state = gateUiState.availability) {
                    null -> Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator()
                    }

                    AppAvailability.AVAILABLE -> UthApp(
                        analyticsTracker = analyticsTracker,
                        pushNotificationId = pushNotificationId,
                        onPushNavigationHandled = { id ->
                            if (pushNotificationId == id) {
                                pushNotificationId = null
                                intent?.removeExtra(PushIntentContract.NOTIFICATION_ID)
                            }
                        },
                    )

                    else -> AvailabilityScreen(
                        state = state,
                        updateUrl = gateUiState.updateUrl,
                        isRetrying = gateUiState.isChecking,
                        onRetry = { remoteConfigCoordinator.requestFetch(userInitiated = true) },
                    )
                }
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

    private fun observeThemeMode() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                settingsRepository.getSettings().collect { settings ->
                    themeMode = settings.themeMode
                }
            }
        }
    }

    companion object {
        private const val STATE_PENDING_PUSH_NOTIFICATION_ID = "pending_push_notification_id"
        internal const val RELEASE_FETCH_INTERVAL_SECONDS = 3600L
    }
}
