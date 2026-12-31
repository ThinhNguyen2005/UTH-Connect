package com.giathinh.uthconnect.qa

import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Actual local Auth + real app repo + Edge + SQL + Android rendering; no external model in this lane. */
class BuddyQaActualRouteTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<BuddyQaActivity>()

    @Test
    fun tuitionEnrollmentAndCohortFollowUp() {
        val args = InstrumentationRegistry.getArguments()
        val email = requireNotNull(args.getString("buddyQaEmail"))
        val password = requireNotNull(args.getString("buddyQaPassword"))
        val secondEmail = requireNotNull(args.getString("buddyQaSecondEmail"))
        val secondPassword = requireNotNull(args.getString("buddyQaSecondPassword"))
        composeRule.runOnUiThread { composeRule.activity.authenticateForQa(email, password) }
        awaitAuthenticated(email)

        composeRule.onNode(hasSetTextAction()).performTextInput("Không đóng tiền học có đăng kí môn mới được không")
        composeRule.onNodeWithTag("student_assistant_search_button").performClick()
        awaitText("Sinh viên chưa hoàn thành việc đóng học phí", "initial_legacy_citation")
        awaitText("Sinh viên chưa hoàn thành nghĩa vụ học phí", "initial_current_citation")
        composeRule.onNodeWithTag("student_assistant_ai_summary").performScrollTo().assertIsDisplayed()
        assertActualContextVisible()
        composeRule.onNodeWithText("Quyết định 260918-06/QĐ-UTH-ĐT", substring = true)
            .performScrollTo()
            .performClick()
        composeRule.runOnIdle {
            assertEquals(
                "https://daotao.ut.edu.vn/wp-content/uploads/2026/12/2026.09.18-Quy-che-dao-tao-trinh-do-dai-hoc-UTH.pdf",
                composeRule.activity.lastOpenedSource,
            )
        }

        composeRule.onNode(hasSetTextAction()).performTextInput("K2026")
        assertTrue(hasText("Sinh viên chưa hoàn thành nghĩa vụ học phí"))
        composeRule.onNodeWithTag("student_assistant_search_button").performClick()
        awaitText("01 ngày làm việc", "scoped_follow_up")
        assertFalse("Must not show local login failure", hasTag("buddy_qa_login_failed"))

        composeRule.runOnUiThread { composeRule.activity.switchAccountForQa(secondEmail, secondPassword) }
        awaitAuthenticated(secondEmail)
        assertFalse("Prior answer must not leak to another account", hasText("Sinh viên chưa hoàn thành nghĩa vụ học phí"))
        assertFalse("Prior context must not leak to another account", hasTag("student_assistant_active_context_bar"))
    }

    private fun assertActualContextVisible() {
        val tag = "student_assistant_active_context_bar"
        try {
            composeRule.waitUntil(timeoutMillis = 5_000) {
                hasTag(tag) && composeRule.onNodeWithTag(tag).isDisplayed()
            }
            composeRule.onNodeWithTag(tag).assertIsDisplayed()
        } catch (failure: ComposeTimeoutException) {
            val state = composeRule.runOnIdle { composeRule.activity.categoricalBuddyState() }
            throw AssertionError("Isolated Buddy QA active context tagPresent=${hasTag(tag)}; $state", failure)
        }
    }

    private fun awaitAuthenticated(email: String) {
        composeRule.waitForIdle()
        composeRule.waitUntil(timeoutMillis = 30_000) {
            composeRule.runOnIdle { composeRule.activity.hasActiveQaSession(email) } ||
                hasTag("buddy_qa_login_failed")
        }
        composeRule.runOnIdle {
            assertTrue("Actual verified session must match the requested synthetic account", composeRule.activity.hasActiveQaSession(email))
        }
        composeRule.onNode(hasSetTextAction()).assertExists()
    }

    private fun awaitText(value: String, stage: String) {
        try {
            composeRule.waitUntil(timeoutMillis = 15_000) { hasText(value) }
        } catch (failure: ComposeTimeoutException) {
            val state = composeRule.runOnIdle { composeRule.activity.categoricalBuddyState() }
            throw AssertionError("Isolated Buddy QA stage=$stage; $state", failure)
        }
    }

    private fun hasText(value: String): Boolean = composeRule.onAllNodesWithText(value, substring = true).fetchSemanticsNodes().isNotEmpty()

    private fun hasTag(value: String): Boolean = composeRule.onAllNodesWithTag(value).fetchSemanticsNodes().isNotEmpty()
}
