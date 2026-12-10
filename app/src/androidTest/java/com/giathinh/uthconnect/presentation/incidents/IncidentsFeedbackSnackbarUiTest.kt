package com.giathinh.uthconnect.presentation.incidents

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.theme.UTHConnectTheme
import com.giathinh.uthconnect.domain.model.IncidentCategory
import com.giathinh.uthconnect.domain.model.IncidentReport
import com.giathinh.uthconnect.domain.model.IncidentSeverity
import com.giathinh.uthconnect.domain.model.IncidentStatus
import org.junit.Assert.assertEquals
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

    @Test
    fun createSheetShowsUploadErrorInFixedFooterWithoutScrolling() {
        val uploadErrorText = InstrumentationRegistry.getInstrumentation()
            .targetContext
            .getString(IncidentErrorCode.UPLOAD_FAILED.messageRes())

        composeRule.setContent {
            UTHConnectTheme {
                IncidentCreateBottomSheet(
                    form = IncidentFormState(),
                    error = IncidentErrorCode.UPLOAD_FAILED,
                    onAction = {},
                    onPickPhotos = {},
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithText(uploadErrorText).assertIsDisplayed()
    }

    @Test
    fun detailSheetShowsErrorBannerAndDispatchesRetryAction() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val detailErrorText = context.getString(IncidentErrorCode.DETAIL_LOAD_FAILED.messageRes())
        val retryLabel = context.getString(R.string.incident_retry_action)
        val retriedIds = mutableListOf<String>()
        val report = IncidentReport(
            id = "inc-detail-1",
            code = "INC-2026-000171",
            campus = "CS1",
            roomCode = "B204",
            locationDetail = null,
            category = IncidentCategory.DOOR_LOCK,
            severity = IncidentSeverity.MEDIUM,
            title = "Hỏng khóa cửa",
            description = "Khóa cửa chính bị kẹt",
            imagePaths = emptyList(),
            isAnonymousPublic = false,
            status = IncidentStatus.SUBMITTED,
            createdAt = "2026-12-10T00:00:00Z",
            updatedAt = "2026-12-10T00:00:00Z",
            rowVersion = 1L,
        )

        composeRule.setContent {
            UTHConnectTheme {
                IncidentDetailBottomSheet(
                    report = report,
                    history = emptyList(),
                    isLoadingHistory = false,
                    detailError = IncidentErrorCode.DETAIL_LOAD_FAILED,
                    isTransitioning = false,
                    reopenNote = "",
                    onAction = { action ->
                        if (action is IncidentsAction.OpenDetail) {
                            retriedIds.add(action.reportId)
                        }
                    },
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithText(detailErrorText).assertIsDisplayed()
        composeRule.onNodeWithText(retryLabel).assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals(listOf(report.id), retriedIds)
    }
}
