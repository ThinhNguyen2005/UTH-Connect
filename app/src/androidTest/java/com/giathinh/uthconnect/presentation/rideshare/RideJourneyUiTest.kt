package com.giathinh.uthconnect.presentation.rideshare

import androidx.activity.ComponentActivity
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.theme.UTHConnectTheme
import com.giathinh.uthconnect.domain.model.GeoPoint
import com.giathinh.uthconnect.domain.model.RideAuthorSummary
import com.giathinh.uthconnect.domain.model.RideCandidate
import com.giathinh.uthconnect.domain.model.RideCost
import com.giathinh.uthconnect.domain.model.RideDirection
import com.giathinh.uthconnect.domain.model.RideMatchStatus
import com.giathinh.uthconnect.domain.model.RideMatchSummary
import com.giathinh.uthconnect.domain.model.RideMessage
import com.giathinh.uthconnect.domain.model.RidePostSummary
import com.giathinh.uthconnect.domain.model.RideRole
import com.giathinh.uthconnect.presentation.rideshare.create.CreateRidePostScreen
import com.giathinh.uthconnect.presentation.rideshare.create.CreateRidePostUiState
import com.giathinh.uthconnect.presentation.rideshare.map.RideShareMapAction
import com.giathinh.uthconnect.presentation.rideshare.map.RideShareMapLoadState
import com.giathinh.uthconnect.presentation.rideshare.map.RideShareMapScreen
import com.giathinh.uthconnect.presentation.rideshare.map.RideShareMapUiState
import com.giathinh.uthconnect.presentation.rideshare.match.RideMatchScreen
import com.giathinh.uthconnect.presentation.rideshare.match.RideMatchUiState
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.time.Instant

class RideJourneyUiTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val match = RideMatchSummary(
        id = "pair",
        targetPostId = "car",
        requesterId = "other",
        counterpartName = "An",
        areaLabel = "Hàng Xanh",
        targetRole = RideRole.DRIVER,
        isTargetAuthor = true,
        status = RideMatchStatus.CONFIRMED,
    )

    private fun text(id: Int) = rule.onNodeWithText(rule.activity.getString(id), ignoreCase = true)

    @Test
    fun tripAndChatOpenAtDifferentPositions() {
        val history = List(18) {
            RideMessage("msg-$it", match.id, "other", "Message $it", createdAt = Instant.EPOCH.plusSeconds(it.toLong()))
        }
        val state = mutableStateOf(
            RideMatchUiState(isLoading = false, match = match, isChatClosed = false, messages = history.toImmutableList()),
        )
        rule.setContent {
            UTHConnectTheme {
                RideMatchScreen(state.value, {}, {}, remember { SnackbarHostState() })
            }
        }
        text(R.string.rt_title).assertIsDisplayed()
        rule.runOnIdle { state.value = state.value.copy(openChat = true) }
        rule.onNodeWithText(history.last().content).assertIsDisplayed()
    }

    @Test
    fun nearbySuggestionOpensTheSuggestedPassenger() {
        val car = RidePostSummary(
            id = "car",
            role = RideRole.DRIVER,
            direction = RideDirection.TO_CAMPUS,
            publicLocation = GeoPoint(10.8, 106.7),
            author = RideAuthorSummary("a", "An"),
            areaLabel = "Hàng Xanh",
            departureAt = Instant.parse("2027-01-01T07:00:00Z"),
            seatsLeft = 1,
            cost = RideCost.FREE,
        )
        val person = RideCandidate(
            car.copy(id = "passenger", role = RideRole.PASSENGER, author = RideAuthorSummary("b", "Bình")),
        )
        val state = RideShareMapUiState(
            loadState = RideShareMapLoadState.Content,
            myOpenPost = car,
            candidates = persistentListOf(person),
            suggestion = person,
        )
        var selected: RideShareMapAction? = null
        rule.setContent { UTHConnectTheme { RideShareMapScreen(state, { selected = it }, {}) } }
        text(R.string.ride_suggest).assertIsDisplayed()
        text(R.string.ride_view_person).performClick()
        assertEquals(RideShareMapAction.SelectPin(person.post.id), selected)
    }

    @Test
    fun requestDialogOffersReviewAndDoesNotAcceptAutomatically() {
        var opened = false
        val request = match.copy(status = RideMatchStatus.PENDING)
        rule.setContent { UTHConnectTheme { RideAlertDialog(request, {}, { opened = true }) } }
        text(R.string.ride_incoming).assertIsDisplayed()
        assertEquals(false, opened)
        text(R.string.ride_inspect).performClick()
        assertEquals(true, opened)
    }

    @Test
    fun driverAndPassengerStartWithDifferentFields() {
        val role = mutableStateOf(RideRole.DRIVER)
        rule.setContent {
            UTHConnectTheme {
                CreateRidePostScreen(CreateRidePostUiState(role = role.value), {}, {}, {})
            }
        }
        text(R.string.ride_your_vehicle).assertIsDisplayed()
        text(R.string.ride_offer_seats).assertIsDisplayed()
        rule.runOnIdle { role.value = RideRole.PASSENGER }
        text(R.string.ride_party).assertIsDisplayed()
        text(R.string.ride_seek_driver).assertIsDisplayed()
        text(R.string.ride_your_vehicle).assertDoesNotExist()
    }

    @Test
    fun confirmedReplacesSearchWithTripAndChatThenShowsHistory() {
        val state = mutableStateOf(RideShareMapUiState(loadState = RideShareMapLoadState.Content))
        var lastAction: RideShareMapAction? = null
        rule.setContent {
            UTHConnectTheme { RideShareMapScreen(state.value, { lastAction = it }, {}) }
        }
        text(R.string.ride_post_passenger).assertIsDisplayed().performClick()
        assertEquals(RideShareMapAction.OpenCreatePost(RideRole.PASSENGER), lastAction)
        rule.runOnIdle { state.value = state.value.copy(matches = persistentListOf(match), activeMatch = match) }
        text(R.string.ride_post_driver).assertDoesNotExist()
        text(R.string.ride_post_passenger).assertDoesNotExist()
        text(R.string.ride_connected).assertIsDisplayed()
        text(R.string.ride_chat).assertIsDisplayed().performClick()
        assertEquals(RideShareMapAction.OpenChat(match.id), lastAction)
        rule.runOnIdle {
            state.value = state.value.copy(
                matches = persistentListOf(match.copy(status = RideMatchStatus.COMPLETED)),
                activeMatch = null,
            )
        }
        text(R.string.ride_recent).assertIsDisplayed()
        rule.onNodeWithContentDescription(rule.activity.getString(R.string.ride_chats)).performClick()
        text(R.string.ride_wait_chat).assertIsDisplayed()
    }

    @Test
    fun chatComposerExistsOnlyDuringConfirmedRide() {
        val pending = match.copy(status = RideMatchStatus.PENDING)
        val state = mutableStateOf(RideMatchUiState(isLoading = false, match = pending))
        rule.setContent {
            UTHConnectTheme {
                RideMatchScreen(state.value, {}, {}, remember { SnackbarHostState() })
            }
        }
        text(R.string.ride_wait_chat).assertIsDisplayed()
        text(R.string.rideshare_match_chat_placeholder).assertDoesNotExist()
        rule.runOnIdle { state.value = state.value.copy(match = match, isChatClosed = false) }
        text(R.string.rideshare_match_chat_placeholder).assertIsDisplayed()
        rule.runOnIdle {
            state.value = state.value.copy(match = match.copy(status = RideMatchStatus.COMPLETED), isChatClosed = true)
        }
        text(R.string.rideshare_match_chat_placeholder).assertDoesNotExist()
        text(R.string.rideshare_match_chat_closed_banner).assertIsDisplayed()
    }
}
