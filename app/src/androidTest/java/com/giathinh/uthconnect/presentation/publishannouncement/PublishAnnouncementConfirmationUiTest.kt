package com.giathinh.uthconnect.presentation.publishannouncement

import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.theme.UTHConnectTheme
import com.giathinh.uthconnect.domain.model.AnnouncementRecipient
import com.giathinh.uthconnect.domain.model.NotificationCategory
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class PublishAnnouncementConfirmationUiTest {
    @get:Rule val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun bothScopesUseTheSameConfirmationFieldsAndActions() {
        val state = mutableStateOf(
            PublishAnnouncementUiState(access = PublishAnnouncementAccess.ALLOWED, showConfirmation = true),
        )
        val actions = mutableListOf<PublishAnnouncementAction>()
        composeRule.setContent {
            UTHConnectTheme {
                PublishAnnouncementScreen(
                    state = state.value,
                    onAction = { action -> actions.add(action) },
                    onBack = {},
                )
            }
        }

        assertConfirmation(
            scopeLabel = text(R.string.notification_tab_general),
            recipientLabel = text(R.string.publish_announcement_confirm_campus),
        )
        dialogText(text(R.string.notification_cancel)).performClick()
        composeRule.runOnIdle {
            state.value = state.value.copy(
                scope = PublishAnnouncementScope.PERSONAL,
                recipient = AnnouncementRecipient("test-recipient", "Recipient Example", "SV001"),
            )
        }

        assertConfirmation(
            scopeLabel = text(R.string.notification_tab_personal),
            recipientLabel = "Recipient Example · SV001",
        )
        dialogText(text(R.string.publish_announcement_submit)).performClick()
        composeRule.runOnIdle {
            assertEquals(listOf(PublishAnnouncementAction.CloseConfirmation, PublishAnnouncementAction.Confirm), actions)
        }
    }

    @Test
    fun categoryMenuSelectsAnOption() {
        val state = mutableStateOf(PublishAnnouncementUiState(access = PublishAnnouncementAccess.ALLOWED))
        composeRule.setContent {
            UTHConnectTheme {
                PublishAnnouncementScreen(
                    state = state.value,
                    onAction = { action ->
                        if (action is PublishAnnouncementAction.SelectCategory) {
                            state.value = state.value.copy(category = action.category)
                        }
                    },
                    onBack = {},
                )
            }
        }
        composeRule.onNode(hasText(text(R.string.publish_announcement_category))).performScrollTo().performClick()
        composeRule.onNode(hasText(text(R.string.publish_announcement_category_exam))).performClick()
        composeRule.runOnIdle { assertEquals(NotificationCategory.EXAMINATION, state.value.category) }
    }

    private fun assertConfirmation(scopeLabel: String, recipientLabel: String) {
        dialogText(text(R.string.publish_announcement_confirm_title)).assertIsDisplayed()
        dialogText(composeRule.activity.getString(R.string.publish_announcement_confirm_scope, scopeLabel))
            .assertIsDisplayed()
        dialogText(composeRule.activity.getString(R.string.publish_announcement_recipient_selected, recipientLabel))
            .assertIsDisplayed()
        dialogText(text(R.string.notification_cancel)).assertIsDisplayed()
        dialogText(text(R.string.publish_announcement_submit)).assertIsDisplayed()
    }

    private fun text(resourceId: Int): String = composeRule.activity.getString(resourceId)

    private fun dialogText(text: String) = composeRule.onNode(hasText(text) and hasAnyAncestor(isDialog()))
}
