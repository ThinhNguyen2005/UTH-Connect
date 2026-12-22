package com.giathinh.uthconnect

import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.giathinh.uthconnect.core.designsystem.component.STARTUP_SPLASH_TAG
import com.giathinh.uthconnect.core.designsystem.component.StartupSplashPhase
import com.giathinh.uthconnect.core.designsystem.component.StartupSplashPhaseKey
import com.giathinh.uthconnect.core.designsystem.theme.UTHConnectTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class StartupGateUiTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun skippedSplashRendersDestinationImmediately() {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            UTHConnectTheme(darkTheme = false) {
                StartupGateContent(
                    gateUiState = RemoteGateUiState(availability = AppAvailability.AVAILABLE),
                    isAuthRestoring = false,
                    showSplashOverlay = false,
                    onRetry = {},
                    availableContent = { Text("App ready") },
                )
            }
        }
        compose.mainClock.advanceTimeByFrame()

        compose.onNodeWithTag(STARTUP_SPLASH_TAG).assertDoesNotExist()
        compose.onNodeWithText("App ready").assertIsDisplayed()
    }

    @Test
    fun animationsDisabledDismissesSplashImmediatelyWhenReady() {
        compose.mainClock.autoAdvance = false
        val showSplash = mutableStateOf(true)
        compose.setContent {
            UTHConnectTheme(darkTheme = false) {
                StartupGateContent(
                    gateUiState = RemoteGateUiState(availability = AppAvailability.AVAILABLE),
                    isAuthRestoring = false,
                    showSplashOverlay = showSplash.value,
                    onSplashFinished = { showSplash.value = false },
                    onRetry = {},
                    animationsEnabled = false,
                    availableContent = { Text("App ready") },
                )
            }
        }
        compose.mainClock.advanceTimeBy(100L)

        compose.onNodeWithTag(STARTUP_SPLASH_TAG).assertDoesNotExist()
        compose.onNodeWithText("App ready").assertIsDisplayed()
    }

    @Test
    fun fastLoadPlaysIntroAndExitsSmoothlyToContent() {
        compose.mainClock.autoAdvance = false
        val state = mutableStateOf(RemoteGateUiState(availability = null))
        val isAuthRestoring = mutableStateOf(true)
        val showSplash = mutableStateOf(true)
        compose.setContent {
            UTHConnectTheme(darkTheme = false) {
                StartupGateContent(
                    gateUiState = state.value,
                    isAuthRestoring = isAuthRestoring.value,
                    showSplashOverlay = showSplash.value,
                    onSplashFinished = { showSplash.value = false },
                    onRetry = {},
                    animationsEnabled = true,
                    availableContent = { Text("App ready") },
                )
            }
        }

        compose.mainClock.advanceTimeBy(200L)
        compose.onNodeWithTag(STARTUP_SPLASH_TAG)
            .assertIsDisplayed()
            .assert(SemanticsMatcher.expectValue(StartupSplashPhaseKey, StartupSplashPhase.ENTERING))

        compose.runOnUiThread {
            state.value = RemoteGateUiState(availability = AppAvailability.AVAILABLE)
            isAuthRestoring.value = false
        }
        compose.mainClock.advanceTimeBy(1_500L)

        compose.onNodeWithTag(STARTUP_SPLASH_TAG).assertDoesNotExist()
        compose.onNodeWithText("App ready").assertIsDisplayed()
    }

    @Test
    fun slowLoadHoldsSplashUntilAppReadyThenExits() {
        compose.mainClock.autoAdvance = false
        val state = mutableStateOf(RemoteGateUiState(availability = null))
        val showSplash = mutableStateOf(true)
        compose.setContent {
            UTHConnectTheme(darkTheme = false) {
                StartupGateContent(
                    gateUiState = state.value,
                    isAuthRestoring = true,
                    showSplashOverlay = showSplash.value,
                    onSplashFinished = { showSplash.value = false },
                    onRetry = {},
                    animationsEnabled = true,
                    availableContent = { Text("App ready") },
                )
            }
        }

        compose.mainClock.advanceTimeBy(1_400L)
        compose.onNodeWithTag(STARTUP_SPLASH_TAG)
            .assertIsDisplayed()
            .assert(SemanticsMatcher.expectValue(StartupSplashPhaseKey, StartupSplashPhase.HOLDING))

        compose.runOnUiThread {
            state.value = RemoteGateUiState(availability = AppAvailability.MAINTENANCE)
        }
        compose.mainClock.advanceTimeBy(600L)

        compose.onNodeWithTag(STARTUP_SPLASH_TAG).assertDoesNotExist()
        compose.onNodeWithText(label(R.string.maintenance_title)).assertIsDisplayed()
    }

    @Test
    fun splashTransitionsCleanlyToUpdateRequired() {
        compose.mainClock.autoAdvance = false
        val showSplash = mutableStateOf(true)
        compose.setContent {
            UTHConnectTheme(darkTheme = false) {
                StartupGateContent(
                    gateUiState = RemoteGateUiState(
                        availability = AppAvailability.UPDATE_REQUIRED,
                        updateUrl = "https://play.google.com/store/apps/details?id=com.giathinh.uthconnect",
                    ),
                    isAuthRestoring = false,
                    showSplashOverlay = showSplash.value,
                    onSplashFinished = { showSplash.value = false },
                    onRetry = {},
                    animationsEnabled = true,
                    availableContent = { Text("App ready") },
                )
            }
        }

        compose.mainClock.advanceTimeBy(1_600L)

        compose.onNodeWithTag(STARTUP_SPLASH_TAG).assertDoesNotExist()
        compose.onNodeWithText(label(R.string.update_required_title)).assertIsDisplayed()
    }

    private fun label(id: Int): String = InstrumentationRegistry.getInstrumentation().targetContext.getString(id)
}
