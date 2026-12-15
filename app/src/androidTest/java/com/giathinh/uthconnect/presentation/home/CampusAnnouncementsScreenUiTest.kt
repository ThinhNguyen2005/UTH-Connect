package com.giathinh.uthconnect.presentation.home

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.unit.dp
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.theme.UTHConnectTheme
import com.giathinh.uthconnect.domain.model.Announcement
import com.giathinh.uthconnect.domain.model.AnnouncementCategory
import com.giathinh.uthconnect.domain.model.AnnouncementCursor
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.time.Instant
import java.time.LocalDateTime

class CampusAnnouncementsScreenUiTest {
    @get:Rule val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun theFirstPageStartsAtTheTopAndMoreNewsLoadsAtTheEnd() {
        val state = mutableStateOf(CampusAnnouncementsUiState())
        val firstPage = (1..5).map(::announcement)
        val cursor = AnnouncementCursor(Instant.parse("2026-12-08T08:00:00Z"), firstPage.last().id)
        var loadMoreCalls = 0
        composeRule.setContent {
            UTHConnectTheme {
                Box(Modifier.height(560.dp)) {
                    CampusAnnouncementsScreen(
                        state = state.value,
                        onQueryChange = {},
                        onRetry = {},
                        onLoadMore = {
                            loadMoreCalls++
                            state.value = state.value.copy(
                                items = firstPage + announcement(6),
                                nextCursor = null,
                            )
                        },
                        onOpen = {},
                        onBack = {},
                    )
                }
            }
        }
        composeRule.runOnIdle {
            state.value = CampusAnnouncementsUiState(items = firstPage, nextCursor = cursor, isLoading = false)
        }

        composeRule.onNodeWithText(firstPage.first().title).assertIsDisplayed()
        val list = composeRule.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
        composeRule.runOnIdle { assertEquals(0, loadMoreCalls) }
        list.performScrollToIndex(firstPage.size)
        composeRule.runOnIdle { assertEquals(1, loadMoreCalls) }

        list.performScrollToIndex(firstPage.size)
        composeRule.onNodeWithText(announcement(6).title).assertIsDisplayed()
        composeRule.runOnIdle { assertEquals(1, loadMoreCalls) }
    }

    @Test
    fun aFailedPageWaitsForRetryBeforeLoadingAgain() {
        val firstPage = (1..5).map(::announcement)
        val cursor = AnnouncementCursor(Instant.parse("2026-12-08T08:00:00Z"), firstPage.last().id)
        val state = mutableStateOf(
            CampusAnnouncementsUiState(items = firstPage, nextCursor = cursor, isLoading = false),
        )
        var loadMoreCalls = 0
        composeRule.setContent {
            UTHConnectTheme {
                Box(Modifier.height(560.dp)) {
                    CampusAnnouncementsScreen(
                        state = state.value,
                        onQueryChange = {},
                        onRetry = {
                            state.value = state.value.copy(
                                items = firstPage + announcement(6),
                                nextCursor = null,
                                failed = false,
                            )
                        },
                        onLoadMore = {
                            loadMoreCalls++
                            state.value = state.value.copy(failed = true)
                        },
                        onOpen = {},
                        onBack = {},
                    )
                }
            }
        }

        val list = composeRule.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
        list.performScrollToIndex(firstPage.size)
        val retry = composeRule.onNodeWithText(composeRule.activity.getString(R.string.common_retry))
        retry.assertIsDisplayed()
        composeRule.runOnIdle { assertEquals(1, loadMoreCalls) }

        retry.performClick()
        list.performScrollToIndex(firstPage.size)
        composeRule.onNodeWithText(announcement(6).title).assertIsDisplayed()
        composeRule.runOnIdle { assertEquals(1, loadMoreCalls) }
    }

    private fun announcement(index: Int) = Announcement(
        id = "announcement-$index",
        category = AnnouncementCategory.TRAINING,
        title = "Campus announcement $index",
        summary = "Information about the upcoming semester.",
        publisher = "UTH",
        publishedAt = LocalDateTime.of(2026, 12, 8, 15, 0),
    )
}
