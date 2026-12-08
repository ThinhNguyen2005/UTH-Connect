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
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class IncidentsExperienceUiTest {
    @get:Rule val compose = createComposeRule()

    @Test fun formErrorsAreVisibleInDialog() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        compose.setContent {
            UTHConnectTheme {
                IncidentsScreen(
                    uiState = IncidentsUiState(isLoading = false, showCreateSheet = true, error = IncidentErrorCode.UPLOAD_FAILED, form = IncidentFormState(roomError = IncidentFieldError.ROOM_REQUIRED)),
                    onAction = {},
                    onPickPhotos = {},
                    onNavigateBack = {},
                )
            }
        }
        compose.onNodeWithText(context.getString(R.string.incident_check_fields)).assertIsDisplayed()
        compose.onAllNodesWithText(context.getString(R.string.incident_error_upload)).fetchSemanticsNodes().also { assert(it.isNotEmpty()) }
    }

    @Test fun reportPhotosCanBeOpened() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val photoLabel = context.getString(R.string.incident_image_item, 1)
        val report = IncidentReport("id", "SC001", "CS1", "A102", null, IncidentCategory.OTHER, IncidentSeverity.MEDIUM, "Hỏng quạt", "Quạt không hoạt động", listOf("user/photo.webp"), false, IncidentStatus.SUBMITTED, "2026", "2026", 1)
        compose.setContent {
            UTHConnectTheme {
                IncidentDetailDialog(report, emptyList(), false, false, "", null, {})
            }
        }
        compose.onNodeWithContentDescription(photoLabel, useUnmergedTree = true).performScrollTo().performClick()
        compose.onNodeWithText(photoLabel).assertIsDisplayed()
    }

    @Test fun campusListShowsCategoryAndSeverity() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val item = IncidentSummary("id", "SC001", "CS2", "A102", IncidentCategory.ELECTRICAL, IncidentSeverity.HIGH, "Đèn hỏng", IncidentStatus.SUBMITTED, "2026", 2)
        compose.setContent {
            UTHConnectTheme {
                IncidentsScreen(uiState = IncidentsUiState(isLoading = false, selectedTab = IncidentTab.CAMPUS_FEED, openFeed = listOf(item)), onAction = {}, onPickPhotos = {}, onNavigateBack = {})
            }
        }
        val categoryAndSeverity = context.getString(R.string.incident_category_electrical) + " · " +
            context.getString(R.string.incident_severity_high)
        compose.onNodeWithText(categoryAndSeverity).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.incident_confirm_count, 2)).assertIsDisplayed()
    }
}
