package com.giathinh.uthconnect.presentation.incidents

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.giathinh.uthconnect.core.designsystem.theme.UTHConnectTheme
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class IncidentsFeedbackSnackbarUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun createReportSuccessSnackbarRemainsVisibleAfterConsumeAndRecomposition() {
        val expectedMessage = InstrumentationRegistry.getInstrumentation()
            .targetContext
            .getString(IncidentFeedbackKind.REPORT_SUBMITTED.messageRes())
        var uiState by mutableStateOf(
            IncidentsUiState(
                isLoading = false,
                myReportsLoaded = true,
            ),
        )

        composeRule.setContent {
            UTHConnectTheme {
                val snackbarHostState = remember { SnackbarHostState() }
                IncidentsFeedbackEffect(
                    feedbackEvent = uiState.feedbackEvent,
                    snackbarHostState = snackbarHostState,
                    onConsume = { consumedId ->
                        if (uiState.feedbackEvent?.id == consumedId) {
                            uiState = uiState.copy(feedbackEvent = null)
                        }
                    },
                )
                IncidentsScreen(
                    uiState = uiState,
                    onAction = {},
                    onPickPhotos = {},
                    onNavigateBack = {},
                    snackbarHostState = snackbarHostState,
                )
            }
        }

        composeRule.runOnIdle {
            uiState = uiState.copy(
                feedbackEvent = IncidentFeedbackEvent(
                    id = 1L,
                    kind = IncidentFeedbackKind.REPORT_SUBMITTED,
                ),
            )
        }
        composeRule.waitForIdle()

        assertNull("Feedback event should be consumed immediately", uiState.feedbackEvent)
        composeRule.onNodeWithText(expectedMessage).assertIsDisplayed()

        // Force an extra recomposition and confirm snackbar is not cancelled
        composeRule.runOnIdle {
            uiState = uiState.copy(campusFilter = "CS1")
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText(expectedMessage).assertIsDisplayed()
    }
}
