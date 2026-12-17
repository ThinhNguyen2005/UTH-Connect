package com.giathinh.uthconnect

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class RemoteConfigGateCoordinatorTest {

    private class FakeBackend(
        initialSaved: SavedGate = SavedGate(),
    ) : RemoteConfigGateBackend {
        var firebaseReady = true
        var saved: SavedGate = initialSaved
        var fetchCalls = 0
        var activateOnlyCalls = 0
        val callOrder = mutableListOf<String>()
        val warnings = mutableListOf<Pair<String, Throwable>>()

        var onFetchAndActivate: suspend (Boolean) -> RemoteGateValues = { RemoteGateValues() }
        var onActivateOnly: suspend () -> RemoteGateValues = { RemoteGateValues() }

        override fun isFirebaseReady(): Boolean = firebaseReady
        override fun loadSaved(): SavedGate = saved
        override fun saveSaved(gate: SavedGate) {
            saved = gate
        }

        override suspend fun fetchAndActivate(userInitiated: Boolean): RemoteGateValues {
            fetchCalls++
            callOrder += "fetch($userInitiated)"
            return onFetchAndActivate(userInitiated)
        }

        override suspend fun activateOnly(): RemoteGateValues {
            activateOnlyCalls++
            callOrder += "activateOnly"
            return onActivateOnly()
        }

        override fun onWarning(message: String, throwable: Throwable) {
            warnings += message to throwable
        }
    }

    private fun newCoordinator(
        scope: TestScope,
        backend: FakeBackend,
        currentVersion: String = "1.0.0",
        isDebugBuild: Boolean = false,
    ): RemoteConfigGateCoordinator {
        val dispatcher = StandardTestDispatcher(scope.testScheduler)
        return RemoteConfigGateCoordinator(
            scope = scope,
            backend = backend,
            currentVersion = currentVersion,
            isDebugBuild = isDebugBuild,
            mainDispatcher = dispatcher,
            ioDispatcher = dispatcher,
        )
    }

    @Test
    fun `release assistant visibility requires the production flag`() = runTest {
        val backend = FakeBackend().apply {
            onFetchAndActivate = {
                RemoteGateValues(studentAssistantDebugEnabled = true, studentAssistantProductionEnabled = false)
            }
        }
        val coordinator = newCoordinator(this, backend, isDebugBuild = false)

        coordinator.requestFetch()
        advanceUntilIdle()
        assertFalse(coordinator.state.value.studentAssistantEnabled)

        backend.onFetchAndActivate = {
            RemoteGateValues(studentAssistantDebugEnabled = false, studentAssistantProductionEnabled = true)
        }
        coordinator.requestFetch()
        advanceUntilIdle()

        assertTrue(coordinator.state.value.studentAssistantEnabled)
    }

    @Test
    fun `realtime update during active fetch activates after fetch without extra fetch`() = runTest {
        val fetchGate = CompletableDeferred<RemoteGateValues>()
        val backend = FakeBackend().apply {
            onFetchAndActivate = { fetchGate.await() }
            // Realtime listener delivers updated config turning maintenance OFF
            onActivateOnly = { RemoteGateValues(maintenanceMode = false) }
        }
        val coordinator = newCoordinator(this, backend)

        coordinator.requestFetch(userInitiated = false)
        runCurrent()
        assertEquals(1, backend.fetchCalls)
        assertEquals(0, backend.activateOnlyCalls)
        assertTrue(coordinator.state.value.isChecking)

        // Realtime update arrives while startup fetch is still in flight
        coordinator.requestRealtimeActivation()
        runCurrent()
        assertEquals(1, backend.fetchCalls)
        assertEquals(0, backend.activateOnlyCalls)

        // Startup fetch completes with maintenance = true
        fetchGate.complete(RemoteGateValues(maintenanceMode = true))
        advanceUntilIdle()

        assertEquals(1, backend.fetchCalls)
        assertEquals(1, backend.activateOnlyCalls)
        assertEquals(listOf("fetch(false)", "activateOnly"), backend.callOrder)
        assertEquals(AppAvailability.AVAILABLE, coordinator.state.value.availability)
        assertFalse(backend.saved.maintenanceMode)
        assertFalse(coordinator.state.value.isChecking)
    }

    @Test
    fun `realtime update during ongoing activation runs follow-up activation cleanly`() = runTest {
        val firstActivationGate = CompletableDeferred<RemoteGateValues>()
        var activationAttempt = 0
        val backend = FakeBackend(
            initialSaved = SavedGate(maintenanceMode = true, hasSavedState = true),
        ).apply {
            onActivateOnly = {
                activationAttempt++
                if (activationAttempt == 1) {
                    firstActivationGate.await()
                } else {
                    RemoteGateValues(maintenanceMode = false, updateUrl = "https://uth.edu.vn/app")
                }
            }
        }
        val coordinator = newCoordinator(this, backend)

        coordinator.requestRealtimeActivation()
        runCurrent()
        assertEquals(1, backend.activateOnlyCalls)

        // Newer config arrives while the first activation is mid-flight
        coordinator.requestRealtimeActivation()
        runCurrent()

        firstActivationGate.complete(RemoteGateValues(maintenanceMode = true))
        advanceUntilIdle()

        assertEquals(0, backend.fetchCalls)
        assertEquals(2, backend.activateOnlyCalls)
        assertEquals(AppAvailability.AVAILABLE, coordinator.state.value.availability)
        assertFalse(backend.saved.maintenanceMode)
        assertEquals("https://uth.edu.vn/app", coordinator.state.value.updateUrl)
        assertFalse(coordinator.state.value.isChecking)
    }

    @Test
    fun `realtime activation failure preserves persisted maintenance gate and reports warning`() = runTest {
        val backend = FakeBackend(
            initialSaved = SavedGate(maintenanceMode = true, hasSavedState = true),
        ).apply {
            onActivateOnly = { throw IOException("activation failed") }
        }
        val coordinator = newCoordinator(this, backend)

        coordinator.requestRealtimeActivation()
        advanceUntilIdle()

        assertEquals(AppAvailability.MAINTENANCE, coordinator.state.value.availability)
        assertTrue(backend.saved.maintenanceMode)
        assertEquals(1, backend.warnings.size)
        assertFalse(coordinator.state.value.isChecking)
    }

    @Test
    fun `studentAssistantAiEnabled defaults to true and persists false across realtime update and offline fallback`() = runTest {
        val backend = FakeBackend().apply {
            onFetchAndActivate = { RemoteGateValues(studentAssistantProductionEnabled = true) }
            onActivateOnly = {
                RemoteGateValues(
                    studentAssistantProductionEnabled = true,
                    studentAssistantAiEnabled = false,
                )
            }
        }
        val coordinator = newCoordinator(this, backend)

        assertTrue(coordinator.state.value.studentAssistantAiEnabled)
        coordinator.requestFetch()
        advanceUntilIdle()
        assertTrue(coordinator.state.value.studentAssistantAiEnabled)
        assertTrue(backend.saved.studentAssistantAiEnabled)

        coordinator.requestRealtimeActivation()
        advanceUntilIdle()
        assertFalse(coordinator.state.value.studentAssistantAiEnabled)
        assertFalse(backend.saved.studentAssistantAiEnabled)

        backend.onFetchAndActivate = { throw IOException("offline") }
        coordinator.requestFetch()
        advanceUntilIdle()
        assertFalse(coordinator.state.value.studentAssistantAiEnabled)
    }
}
