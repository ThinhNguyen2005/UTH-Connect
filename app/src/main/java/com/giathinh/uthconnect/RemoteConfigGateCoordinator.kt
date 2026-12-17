package com.giathinh.uthconnect

import android.content.Context
import com.giathinh.uthconnect.core.util.AppErrorReporter
import com.giathinh.uthconnect.data.repository.CrashIdentity
import com.google.firebase.FirebaseApp
import com.google.firebase.remoteconfig.FirebaseRemoteConfig
import com.google.firebase.remoteconfig.FirebaseRemoteConfigSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

internal data class RemoteGateValues(
    val maintenanceMode: Boolean = false,
    val forceUpdateMinVersion: String = "1.0.0",
    val updateUrl: String = "",
    val studentAssistantDebugEnabled: Boolean = false,
    val studentAssistantProductionEnabled: Boolean = false,
    val studentAssistantAiEnabled: Boolean = true,
)

internal data class RemoteGateUiState(
    val availability: AppAvailability? = null,
    val updateUrl: String = "",
    val isChecking: Boolean = false,
    val studentAssistantEnabled: Boolean = false,
    val studentAssistantAiEnabled: Boolean = true,
)

internal interface RemoteConfigGateBackend {
    fun isFirebaseReady(): Boolean
    fun loadSaved(): SavedGate
    fun saveSaved(gate: SavedGate)
    suspend fun fetchAndActivate(userInitiated: Boolean): RemoteGateValues
    suspend fun activateOnly(): RemoteGateValues
    fun onWarning(message: String, throwable: Throwable) = Unit
}

/**
 * Serializes startup/manual Remote Config fetches and SDK realtime [ConfigUpdate] activations so
 * an incoming realtime update while a fetch is in flight is never dropped and never triggers a
 * redundant network fetch.
 */
internal class RemoteConfigGateCoordinator(
    private val scope: CoroutineScope,
    private val backend: RemoteConfigGateBackend,
    private val currentVersion: String,
    private val isDebugBuild: Boolean = false,
    private val mainDispatcher: CoroutineDispatcher = Dispatchers.Main.immediate,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    private val _state = MutableStateFlow(RemoteGateUiState())
    val state: StateFlow<RemoteGateUiState> = _state.asStateFlow()

    private val stateLock = Any()
    private var workerRunning = false
    private var pendingFetchUserInitiated: Boolean? = null
    private var pendingRealtimeActivate = false

    fun requestFetch(userInitiated: Boolean = false) {
        val shouldLaunch = synchronized(stateLock) {
            pendingFetchUserInitiated = (pendingFetchUserInitiated ?: false) || userInitiated
            if (workerRunning) {
                false
            } else {
                workerRunning = true
                true
            }
        }
        if (shouldLaunch) launchWorker()
    }

    fun requestRealtimeActivation() {
        val shouldLaunch = synchronized(stateLock) {
            pendingRealtimeActivate = true
            if (workerRunning) {
                false
            } else {
                workerRunning = true
                true
            }
        }
        if (shouldLaunch) launchWorker()
    }

    private fun launchWorker() {
        scope.launch(mainDispatcher) {
            drainQueue()
        }
    }

    private suspend fun drainQueue() {
        var exitedCleanly = false
        try {
            if (!backend.isFirebaseReady()) {
                synchronized(stateLock) {
                    pendingFetchUserInitiated = null
                    pendingRealtimeActivate = false
                    workerRunning = false
                    exitedCleanly = true
                }
                _state.value = RemoteGateUiState(availability = AppAvailability.AVAILABLE)
                return
            }

            _state.update { it.copy(isChecking = true) }

            while (true) {
                val task = takeNextTask()
                if (task == null) {
                    exitedCleanly = true
                    break
                }
                when (task) {
                    is GateTask.Fetch -> runFetchStep(task.userInitiated)
                    GateTask.RealtimeActivate -> runRealtimeActivationStep()
                }
            }
        } finally {
            if (!exitedCleanly) {
                synchronized(stateLock) {
                    workerRunning = false
                }
            }
            _state.update { it.copy(isChecking = false) }
        }
    }

    private fun takeNextTask(): GateTask? = synchronized(stateLock) {
        val fetchUserInitiated = pendingFetchUserInitiated
        when {
            fetchUserInitiated != null -> {
                pendingFetchUserInitiated = null
                GateTask.Fetch(fetchUserInitiated)
            }

            pendingRealtimeActivate -> {
                pendingRealtimeActivate = false
                GateTask.RealtimeActivate
            }

            else -> {
                workerRunning = false
                null
            }
        }
    }

    @Suppress("TooGenericExceptionCaught")
    private suspend fun runFetchStep(userInitiated: Boolean) {
        val saved = withContext(ioDispatcher) { backend.loadSaved() }
        val (initialAvailability, _) = resolveGate(
            saved = saved,
            fetchSucceeded = false,
            remoteMaintenance = false,
            remoteMinVersion = "1.0.0",
            remoteUpdateUrl = "",
            currentVersion = currentVersion,
        )
        _state.update { current ->
            if (current.availability == null) {
                current.copy(
                    availability = initialAvailability,
                    updateUrl = saved.updateUrl,
                    studentAssistantAiEnabled = saved.studentAssistantAiEnabled,
                )
            } else {
                current
            }
        }

        val remote = try {
            withContext(ioDispatcher) { backend.fetchAndActivate(userInitiated) }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            backend.onWarning("Remote Config fetch failed", error)
            null
        }
        applyResolvedGate(saved, remote)
    }

    @Suppress("TooGenericExceptionCaught")
    private suspend fun runRealtimeActivationStep() {
        val saved = withContext(ioDispatcher) { backend.loadSaved() }
        val remote = try {
            withContext(ioDispatcher) { backend.activateOnly() }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            backend.onWarning("Remote Config realtime activation failed", error)
            null
        }
        applyResolvedGate(saved, remote)
    }

    private suspend fun applyResolvedGate(saved: SavedGate, remote: RemoteGateValues?) {
        val (newState, newSaved) = resolveGate(
            saved = saved,
            fetchSucceeded = remote != null,
            remoteMaintenance = remote?.maintenanceMode ?: false,
            remoteMinVersion = remote?.forceUpdateMinVersion ?: "1.0.0",
            remoteUpdateUrl = remote?.updateUrl.orEmpty(),
            remoteStudentAssistantAiEnabled = remote?.studentAssistantAiEnabled ?: true,
            currentVersion = currentVersion,
        )
        withContext(ioDispatcher) { backend.saveSaved(newSaved) }
        _state.update {
            it.copy(
                availability = newState,
                updateUrl = newSaved.updateUrl,
                studentAssistantEnabled = remote?.let { values ->
                    studentAssistantVisibilityGate(
                        isDebugBuild,
                        values.studentAssistantDebugEnabled,
                        values.studentAssistantProductionEnabled,
                    )
                } == true,
                studentAssistantAiEnabled = newSaved.studentAssistantAiEnabled,
            )
        }
    }

    private sealed interface GateTask {
        data class Fetch(val userInitiated: Boolean) : GateTask
        data object RealtimeActivate : GateTask
    }
}

internal class FirebaseRemoteConfigGateBackend(
    private val context: Context,
    private val isDebugBuild: Boolean,
) : RemoteConfigGateBackend {
    private var defaultsConfigured = false

    override fun isFirebaseReady(): Boolean = FirebaseApp.getApps(context).isNotEmpty()

    override fun loadSaved(): SavedGate = loadSavedGate(context)

    override fun saveSaved(gate: SavedGate) {
        saveGate(context, gate)
    }

    override suspend fun fetchAndActivate(userInitiated: Boolean): RemoteGateValues {
        val config = FirebaseRemoteConfig.getInstance()
        val fetchIntervalSeconds = remoteConfigFetchIntervalSeconds(isDebugBuild, userInitiated)
        val settings = FirebaseRemoteConfigSettings.Builder()
            .setMinimumFetchIntervalInSeconds(fetchIntervalSeconds)
            .build()
        config.setConfigSettingsAsync(settings).await()
        ensureDefaults(config)
        config.fetchAndActivate().await()
        return readValues(config, breadcrumbAction = "activated")
    }

    override suspend fun activateOnly(): RemoteGateValues {
        val config = FirebaseRemoteConfig.getInstance()
        ensureDefaults(config)
        config.activate().await()
        return readValues(config, breadcrumbAction = "realtime_activated")
    }

    override fun onWarning(message: String, throwable: Throwable) {
        AppErrorReporter.warn(TAG, message, throwable)
    }

    private suspend fun ensureDefaults(config: FirebaseRemoteConfig) {
        if (defaultsConfigured) return
        config.setDefaultsAsync(DEFAULT_VALUES).await()
        defaultsConfigured = true
    }

    private fun readValues(config: FirebaseRemoteConfig, breadcrumbAction: String): RemoteGateValues {
        val values = RemoteGateValues(
            maintenanceMode = config.getBoolean("maintenance_mode"),
            forceUpdateMinVersion = config.getString("force_update_min_version"),
            updateUrl = config.getString("update_url"),
            studentAssistantDebugEnabled = config.getBoolean("student_assistant_enabled"),
            studentAssistantProductionEnabled = config.getBoolean("student_assistant_production_enabled"),
            studentAssistantAiEnabled = config.getBoolean("student_assistant_ai_enabled"),
        )
        CrashIdentity.recordBreadcrumb(
            "remote_config",
            "$breadcrumbAction maint=${values.maintenanceMode} minVer=${values.forceUpdateMinVersion}",
        )
        return values
    }

    private companion object {
        const val TAG = "MainActivity"
        val DEFAULT_VALUES: Map<String, Any> = mapOf(
            "force_update_min_version" to "1.0.0",
            "maintenance_mode" to false,
            "update_url" to "",
            "student_assistant_enabled" to false,
            "student_assistant_production_enabled" to false,
            "student_assistant_ai_enabled" to true,
        )
    }
}

internal fun studentAssistantGate(isDebugBuild: Boolean, remoteFlag: Boolean): Boolean = isDebugBuild && remoteFlag

internal fun studentAssistantVisibilityGate(
    isDebugBuild: Boolean,
    debugRemoteFlag: Boolean,
    productionRemoteFlag: Boolean,
): Boolean = if (isDebugBuild) studentAssistantGate(isDebugBuild, debugRemoteFlag) else productionRemoteFlag
