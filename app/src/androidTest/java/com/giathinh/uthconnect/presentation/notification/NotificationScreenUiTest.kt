package com.giathinh.uthconnect.presentation.notification

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.unit.Density
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.theme.UTHConnectTheme
import com.giathinh.uthconnect.domain.model.NotificationAudience
import com.giathinh.uthconnect.domain.model.NotificationCategory
import com.giathinh.uthconnect.domain.model.PostNotification
import org.junit.Rule
import org.junit.Test
import java.time.Duration

class NotificationScreenUiTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val uiState = mutableStateOf(NotificationUiState())

    @Test
    fun todaysNotificationsAreVisibleWhenTheyLoadAfterAnOlderInbox() {
        val older = olderNotifications(NotificationAudience.GENERAL)
        showInbox(older)
        val previousSection = composeRule.activity.getString(R.string.notification_section_previous).uppercase()
        composeRule.onNodeWithText(previousSection).assertIsDisplayed()

        composeRule.runOnIdle {
            uiState.value = uiState.value.copy(
                notifications = listOf(notification("Newest", NotificationAudience.GENERAL)) + older,
            )
        }

        composeRule.onNodeWithText("Newest").assertIsDisplayed()
    }

    @Test
    fun switchingTabsOpensEachInboxAtTheTop() {
        val newestGeneral = notification("Newest general", NotificationAudience.GENERAL)
        val newestPersonal = notification("Newest personal", NotificationAudience.PERSONAL)
        showInbox(
            listOf(newestGeneral, newestPersonal) +
                olderNotifications(NotificationAudience.GENERAL) +
                olderNotifications(NotificationAudience.PERSONAL),
        )

        scrollToOlderNotifications()
        selectTab(R.string.notification_tab_personal)
        composeRule.onNodeWithText(newestPersonal.title).assertIsDisplayed()

        scrollToOlderNotifications()
        selectTab(R.string.notification_tab_general)
        composeRule.onNodeWithText(newestGeneral.title).assertIsDisplayed()
    }

    @Test
    fun scrollingLoadsMoreFromEachTabAndReturningStartsAtTheTop() {
        val general = olderNotifications(NotificationAudience.GENERAL)
        val personal = olderNotifications(NotificationAudience.PERSONAL)
        showInbox(general + personal)

        composeRule.onNodeWithText(general[0].title).assertIsDisplayed()
        list().performScrollToIndex(6)
        composeRule.onNodeWithText(general[5].title).assertIsDisplayed()

        selectTab(R.string.notification_tab_personal)
        composeRule.onNodeWithText(personal[0].title).assertIsDisplayed()
        list().performScrollToIndex(6)
        composeRule.onNodeWithText(personal[5].title).assertIsDisplayed()

        selectTab(R.string.notification_tab_general)
        composeRule.onNodeWithText(general[0].title).assertIsDisplayed()
    }

    @Test
    fun openingAnOlderPushTargetRevealsItBeyondTheFirstPage() {
        val general = olderNotifications(NotificationAudience.GENERAL)
        val target = general[11]
        showInbox(general, focusedNotificationId = target.id)

        composeRule.onNodeWithText(target.title).assertIsDisplayed()
    }

    @Test
    fun refreshKeepsTheScrolledRowAndExposesPoliteFeedbackAtLargeFont() {
        val rows = olderNotifications(NotificationAudience.GENERAL)
        uiState.value = NotificationUiState(notifications = rows)
        composeRule.setContent {
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density, fontScale = 2f)) {
                UTHConnectTheme { NotificationScreen(uiState = uiState.value, onAction = {}) }
            }
        }
        list().performScrollToIndex(6)
        val row = composeRule.onNodeWithText(rows[5].title)
        row.assertIsDisplayed()
        composeRule.runOnIdle { uiState.value = uiState.value.copy(isRefreshing = true) }
        composeRule.onNodeWithContentDescription(composeRule.activity.getString(R.string.common_refreshing))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
        row.assertIsDisplayed()
        composeRule.runOnIdle { uiState.value = uiState.value.copy(isRefreshing = false) }
        row.assertIsDisplayed()
    }

    private fun showInbox(notifications: List<PostNotification>, focusedNotificationId: String? = null) {
        uiState.value = NotificationUiState(notifications = notifications)
        composeRule.setContent {
            UTHConnectTheme {
                NotificationScreen(
                    uiState = uiState.value,
                    onAction = { action ->
                        if (action is NotificationAction.SelectTab) {
                            uiState.value = uiState.value.copy(selectedTab = action.tab)
                        }
                    },
                    focusedNotificationId = focusedNotificationId,
                )
            }
        }
    }

    private fun scrollToOlderNotifications() {
        list().performScrollToIndex(5)
    }

    private fun list() = composeRule.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))

    private fun selectTab(resourceId: Int) {
        composeRule.onNodeWithText(composeRule.activity.getString(resourceId)).performClick()
    }

    private fun olderNotifications(audience: NotificationAudience): List<PostNotification> = List(20) { index ->
        notification("Older ${audience.name} $index", audience, Duration.ofDays(2 + index.toLong()))
    }

    private fun notification(
        title: String,
        audience: NotificationAudience,
        age: Duration = Duration.ZERO,
    ) = PostNotification(
        id = title,
        title = title,
        summary = "Notification summary",
        content = "Notification content",
        category = NotificationCategory.GENERAL,
        author = "",
        publishedAt = System.currentTimeMillis() - age.toMillis(),
        sourceAudience = audience,
    )
}
