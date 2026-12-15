package com.giathinh.uthconnect.presentation.incidents

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.theme.UTHConnectTheme
import com.giathinh.uthconnect.domain.model.IncidentCategory
import com.giathinh.uthconnect.domain.model.IncidentReport
import com.giathinh.uthconnect.domain.model.IncidentSeverity
import com.giathinh.uthconnect.domain.model.IncidentStatus
import com.giathinh.uthconnect.domain.model.IncidentSummary
import com.giathinh.uthconnect.domain.validation.IncidentFieldError
import kotlinx.collections.immutable.persistentListOf
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class IncidentsExperienceUiTest {
    @get:Rule val compose = createComposeRule()

    @Test fun formErrorsAreVisibleInSheet() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        compose.setContent {
            UTHConnectTheme {
                IncidentsScreen(
                    uiState = IncidentsUiState(
                        isLoading = false,
                        showCreateSheet = true,
                        error = IncidentErrorCode.UPLOAD_FAILED,
                        form = IncidentFormState(roomError = IncidentFieldError.ROOM_REQUIRED),
                    ),
                    onAction = {},
                    onPickPhotos = {},
                    onNavigateBack = {},
                )
            }
        }
        compose.onNodeWithText(context.getString(R.string.incident_check_fields)).assertIsDisplayed()
        compose.onAllNodesWithText(context.getString(R.string.incident_error_upload))
            .fetchSemanticsNodes()
            .also { assert(it.isNotEmpty()) }
    }

    @Test fun reportPhotosCanBeOpened() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val photoLabel = context.getString(R.string.incident_image_item, 1)
        val report = IncidentReport(
            id = "id",
            code = "SC001",
            campus = "CS1",
            roomCode = "A102",
            locationDetail = null,
            category = IncidentCategory.OTHER,
            severity = IncidentSeverity.MEDIUM,
            title = "Hỏng quạt",
            description = "Quạt không hoạt động",
            imagePaths = listOf("user-1/photo.webp"),
            isAnonymousPublic = false,
            status = IncidentStatus.SUBMITTED,
            createdAt = "2026",
            updatedAt = "2026",
            rowVersion = 1,
        )
        compose.setContent {
            UTHConnectTheme {
                IncidentDetailBottomSheet(
                    report = report,
                    history = emptyList(),
                    isLoadingHistory = false,
                    isTransitioning = false,
                    reopenNote = "",
                    onAction = {},
                )
            }
        }
        compose.onNodeWithContentDescription(photoLabel, useUnmergedTree = true).performScrollTo().performClick()
        compose.onNodeWithText(photoLabel).assertIsDisplayed()
    }

    @Test fun campusListShowsCategoryAndSeverity() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val item = IncidentSummary(
            id = "id",
            code = "SC001",
            campus = "CS2",
            roomCode = "A102",
            category = IncidentCategory.ELECTRICAL,
            severity = IncidentSeverity.HIGH,
            title = "Đèn hỏng",
            status = IncidentStatus.SUBMITTED,
            createdAt = "2026",
            confirmationCount = 2,
        )
        compose.setContent {
            UTHConnectTheme {
                IncidentsScreen(
                    uiState = IncidentsUiState(
                        isLoading = false,
                        selectedTab = IncidentTab.CAMPUS_FEED,
                        openFeed = persistentListOf(item),
                    ),
                    onAction = {},
                    onPickPhotos = {},
                    onNavigateBack = {},
                )
            }
        }
        val categoryAndSeverity = context.getString(R.string.incident_category_electrical) + " · " +
            context.getString(R.string.incident_severity_high)
        compose.onNodeWithText(categoryAndSeverity).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.incident_confirm_count, 2)).assertIsDisplayed()
    }
}
