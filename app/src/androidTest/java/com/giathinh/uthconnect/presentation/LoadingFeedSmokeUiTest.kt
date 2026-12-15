package com.giathinh.uthconnect.presentation

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.theme.UTHConnectTheme
import com.giathinh.uthconnect.domain.model.Event
import com.giathinh.uthconnect.domain.model.ItemCategory
import com.giathinh.uthconnect.domain.model.ListingKind
import com.giathinh.uthconnect.domain.model.LostFoundListing
import com.giathinh.uthconnect.presentation.events.EventsScreen
import com.giathinh.uthconnect.presentation.events.EventsUiState
import com.giathinh.uthconnect.presentation.lostfound.LostFoundScreen
import com.giathinh.uthconnect.presentation.lostfound.LostFoundUiState
import com.giathinh.uthconnect.presentation.lostfound.UserMessage
import kotlinx.collections.immutable.persistentListOf
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LoadingFeedSmokeUiTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun eventsKeepTheExistingCardDuringRefreshAndAfterAnError() {
        val event = Event(
            id = "fixture-event",
            title = "Fixture campus event",
            description = "",
            orgId = "fixture-organizer",
            location = "Campus",
            campus = "Cơ sở 1",
            startAt = 2_051_222_400_000,
            endAt = 2_051_226_000_000,
            capacity = 20,
        )
        val state = mutableStateOf(EventsUiState(events = listOf(event), loading = false, refreshing = true))
        val error = "Fixture event refresh could not reach the server"
        compose.setContent {
            UTHConnectTheme {
                EventsScreen(
                    state = state.value,
                    onRefresh = {},
                    onSave = { _, _ -> },
                    onSetStatus = { _, _ -> },
                    onOpenAttendance = {},
                )
            }
        }

        compose.onNodeWithText(event.title).assertIsDisplayed()
        compose.onNodeWithContentDescription(label(R.string.common_refreshing)).assertExists()
        compose.runOnIdle { state.value = state.value.copy(refreshing = false, error = error) }
        compose.onNodeWithText(event.title).assertIsDisplayed()
        compose.onNodeWithText(error).assertIsDisplayed()
    }

    @Test
    fun lostFoundKeepsTheExistingCardAndShowsRetryAfterAnError() {
        val item = LostFoundListing(
            id = "fixture-item",
            title = "Fixture lost student card",
            description = "",
            kind = ListingKind.LOST,
            category = ItemCategory.STUDENT_CARD,
            location = "Campus",
            date = "15/12/2026",
            contactName = "Fixture",
            contactPhone = "0000000000",
            userId = "fixture-owner",
        )
        val state = mutableStateOf(LostFoundUiState(listings = persistentListOf(item), isRefreshing = true))
        compose.setContent {
            UTHConnectTheme {
                LostFoundScreen(state.value, onAction = {}, onNavigateBack = {}, onListingClick = {})
            }
        }

        compose.onNodeWithText(item.title).assertIsDisplayed()
        compose.onNodeWithContentDescription(label(R.string.common_refreshing)).assertExists()
        compose.runOnIdle {
            state.value = state.value.copy(isRefreshing = false, userMessage = UserMessage.RefreshFailed)
        }
        compose.onNodeWithText(item.title).assertIsDisplayed()
        compose.onNodeWithText(label(R.string.common_retry), ignoreCase = true).assertIsDisplayed()
    }

    private fun label(id: Int): String = InstrumentationRegistry.getInstrumentation().targetContext.getString(id)
}
