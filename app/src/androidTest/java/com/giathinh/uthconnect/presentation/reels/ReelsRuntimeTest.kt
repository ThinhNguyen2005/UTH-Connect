package com.giathinh.uthconnect.presentation.reels

import android.graphics.Bitmap
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.lifecycle.Lifecycle
import androidx.test.platform.app.InstrumentationRegistry
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.theme.UTHConnectTheme
import com.giathinh.uthconnect.domain.model.ReelVideo
import com.giathinh.uthconnect.presentation.home.HomeAction
import com.giathinh.uthconnect.presentation.home.HomeSegments
import com.giathinh.uthconnect.presentation.home.HomeUiState
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.views.YouTubePlayerView
import kotlinx.collections.immutable.toPersistentList
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.time.Instant

/** Real emulator UI with explicit in-memory fixtures; not a Supabase end-to-end test. */
class ReelsRuntimeTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val reel = ReelVideo(
        "local-fixture", "M7lc1UVf-VE", "YouTube player demo (test fixture)",
        "Public Google for Developers video; not UTH content.", "Google for Developers", null,
        "16:9", 0, Instant.EPOCH, 0, false,
    )

    @Test fun loadingEmptyErrorAndRetry() {
        var state by mutableStateOf(ReelsUiState())
        var retries = 0
        compose.setContent { UTHConnectTheme { ReelsScreen(state, { retries++ }) } }
        capture("01-loading")
        compose.runOnIdle { state = ReelsUiState(isLoading = false) }
        compose.onNodeWithText(text(R.string.reels_empty)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.reels_retry), ignoreCase = true).performClick()
        assertEquals(1, retries)
        capture("02-empty")
        compose.runOnIdle { state = state.copy(failed = true) }
        compose.onNodeWithText(text(R.string.reels_error)).assertIsDisplayed()
        capture("03-feed-error")
    }

    @Test fun invalidVideoFallbackDoesNotCreatePlayer() {
        compose.setContent {
            UTHConnectTheme {
                ReelsScreen(ReelsUiState(isLoading = false, videos = listOf(reel.copy(youtubeVideoId = "invalid")).toPersistentList()), {})
            }
        }
        compose.onNodeWithText(text(R.string.reels_player_error)).assertIsDisplayed()
        assertEquals(0, players())
        capture("04-invalid-video-fallback")
    }

    @Test fun copyMuteAndServerDrivenLike() {
        var state by mutableStateOf(ReelsUiState(isLoading = false, videos = listOf(reel).toPersistentList()))
        compose.setContent {
            UTHConnectTheme {
                ReelsScreen(state, { action ->
                    state = when (action) {
                        ReelsAction.ToggleMute -> state.copy(muted = !state.muted)
                        is ReelsAction.ToggleLike -> state.copy(videos = listOf(reel.copy(isLiked = true, likeCount = 1)).toPersistentList())
                        else -> state
                    }
                })
            }
        }
        compose.onNodeWithText(text(R.string.reels_unmute)).performClick()
        compose.onNodeWithText(text(R.string.reels_mute)).assertIsDisplayed()
        compose.onNodeWithContentDescription(compose.activity.getString(R.string.reels_like, 0L)).performClick()
        compose.onNodeWithContentDescription(compose.activity.getString(R.string.reels_liked, 1L)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.reels_copy)).performClick()
        compose.onNodeWithText(text(R.string.reels_copied)).assertIsDisplayed()
        capture("05-copy-like-mute-fixture")
    }

    @Test fun activePlayerIsReleasedWhenBackgroundedAndRemoved() {
        var state by mutableStateOf(ReelsUiState(isLoading = false, videos = listOf(reel).toPersistentList()))
        compose.setContent { UTHConnectTheme { ReelsScreen(state, {}) } }
        compose.waitUntil(10_000) { players() == 1 }
        // Record actual embed outcome; a network fallback is not a playback PASS.
        Thread.sleep(12_000)
        capture("06-embed-outcome")
        assertTrue(players() <= 1)
        compose.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        compose.waitUntil(5_000) { players() == 0 }
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        compose.runOnIdle { state = ReelsUiState(isLoading = false) }
        compose.waitUntil(5_000) { players() == 0 }
        capture("07-after-player-disposal")
    }

    @Test fun rapidSwipeKeepsAtMostOnePlayer() {
        val videos = (0 until 10).map { reel.copy(id = "fixture-$it", title = "Test video $it") }
        compose.setContent {
            UTHConnectTheme { ReelsScreen(ReelsUiState(isLoading = false, videos = videos.toPersistentList()), {}) }
        }
        repeat(8) { index ->
            // Begin on the caption, outside YouTube controls and the system gesture area.
            compose.onNodeWithText("Test video $index").performTouchInput {
                swipe(start = center, end = Offset(center.x, center.y - 1200f), durationMillis = 180)
            }
            compose.onNodeWithText("Test video ${index + 1}").assertIsDisplayed()
            assertTrue(players() <= 1)
        }
        capture("10-after-eight-swipes")
    }

    @Test fun homeAndCommunitySegmentsUseExistingContent() {
        compose.setContent { UTHConnectTheme { HomeSegments(HomeUiState(isLoading = false), {}) } }
        compose.onNodeWithText(text(R.string.reels_segment_news)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.reels_segment_reels)).assertIsDisplayed()
        compose.onAllNodesWithText(text(R.string.home_community_housing_title)).assertCountEquals(0)
        capture("08-home-segments")
        compose.onNodeWithText(text(R.string.reels_segment_community)).performClick()
        compose.onAllNodesWithText(text(R.string.home_community_housing_title)).assertCountEquals(1)
        capture("09-community")
        compose.onNodeWithText(text(R.string.reels_segment_news)).performClick()
        compose.onNodeWithText(text(R.string.reels_segment_news)).assertIsDisplayed()
    }

    @Test fun notificationBadgeTracksCountAcrossCommunityRoundTrip() {
        var unread by mutableStateOf(7)
        var opened = 0
        compose.setContent {
            UTHConnectTheme {
                HomeSegments(
                    HomeUiState(isLoading = false),
                    { if (it == HomeAction.OpenNotifications) opened++ },
                    unreadNotificationCount = unread,
                )
            }
        }
        compose.onNodeWithContentDescription(compose.activity.getString(R.string.home_notifications_unread, 7))
            .assertIsDisplayed().performClick()
        assertEquals(1, opened)
        capture("11-notification-badge-seven")
        compose.onNodeWithText(text(R.string.reels_segment_community)).performClick()
        compose.runOnIdle { unread = 3 }
        compose.onNodeWithText(text(R.string.reels_segment_news)).performClick()
        compose.onNodeWithContentDescription(compose.activity.getString(R.string.home_notifications_unread, 3))
            .assertIsDisplayed()
        capture("12-notification-badge-after-community")
        compose.runOnIdle { unread = 0 }
        compose.onNodeWithContentDescription(text(R.string.home_notifications)).assertIsDisplayed()
    }

    private fun text(resource: Int) = compose.activity.getString(resource)

    private fun players(): Int {
        var count = 0
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            count = countPlayers(compose.activity.window.decorView)
        }
        return count
    }

    private fun countPlayers(view: View): Int {
        if (view is YouTubePlayerView) return 1
        if (view !is ViewGroup) return 0
        return (0 until view.childCount).sumOf { countPlayers(view.getChildAt(it)) }
    }

    private fun capture(name: String) {
        compose.waitForIdle()
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val directory = File(instrumentation.targetContext.getExternalFilesDir(null), "reels-audit").apply { mkdirs() }
        val screenshot = requireNotNull(instrumentation.uiAutomation.takeScreenshot())
        File(directory, "$name.png").outputStream().use { screenshot.compress(Bitmap.CompressFormat.PNG, 100, it) }
        screenshot.recycle()
    }
}
