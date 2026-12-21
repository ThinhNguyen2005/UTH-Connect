package com.giathinh.uthconnect.presentation.profile

import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.theme.UTHConnectTheme
import com.giathinh.uthconnect.domain.model.StudentProfile
import com.giathinh.uthconnect.domain.model.UserRole
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ProfileScreenUiTest {
    @get:Rule val rule = createComposeRule()
    private val demo = StudentProfile(
        "2023040123",
        "demo@ut.edu.vn",
        "Nguyễn Minh Anh",
        "CN23A",
        "Công nghệ thông tin",
        "Khoa Công nghệ thông tin",
    )

    @Test fun passwordSettingsCanBeOpenedFromProfile() {
        val actions = mutableListOf<ProfileAction>()
        rule.setContent { UTHConnectTheme { ProfileScreen(ProfileUiState(false, demo), onAction = { actions.add(it) }) } }
        rule.onNodeWithTag("profile_change_password").performScrollTo().performClick()
        rule.runOnIdle { assertTrue(actions.contains(ProfileAction.OpenPassword)) }
    }

    @Test fun contactEditCanBeOpenedFromProfile() {
        val actions = mutableListOf<ProfileAction>()
        rule.setContent { UTHConnectTheme { ProfileScreen(ProfileUiState(false, demo), onAction = { actions.add(it) }) } }
        rule.onNodeWithTag("profile_edit_contact").performScrollTo().performClick()
        rule.runOnIdle { assertTrue(actions.contains(ProfileAction.OpenContact)) }
    }

    @Test fun contactEditPageSubmitsViaSaveAndImeDone() {
        val actions = mutableListOf<ProfileAction>()
        val state = ProfileUiState(
            isLoading = false,
            student = demo,
            page = ProfilePage.EditContact,
            contactForm = ContactForm(
                phone = "0912345678",
                email = "student@gmail.com",
                address = "123 Vo Oanh",
            ),
        )
        rule.setContent { UTHConnectTheme { ProfileScreen(state, onAction = { actions.add(it) }) } }
        rule.onNodeWithTag("contact_major").performScrollTo().performTextInput("Logistics")
        rule.runOnIdle { assertTrue(actions.contains(ProfileAction.MajorChanged("Logistics"))) }
        rule.onNodeWithTag("contact_phone").performScrollTo().assertExists()
        rule.onNodeWithTag("contact_email").performScrollTo().assertExists()
        rule.onNodeWithTag("contact_address").performScrollTo().performImeAction()
        rule.runOnIdle { assertTrue(actions.contains(ProfileAction.SubmitContact)) }

        actions.clear()
        rule.onNodeWithTag("contact_save").performScrollTo().performClick()
        rule.runOnIdle { assertTrue(actions.contains(ProfileAction.SubmitContact)) }
    }

    @Test fun contactEditPageDisablesNavigationAndInputsWhileSaving() {
        val state = ProfileUiState(
            isLoading = false,
            student = demo,
            page = ProfilePage.EditContact,
            isSaving = true,
        )
        rule.setContent { UTHConnectTheme { ProfileScreen(state, onAction = {}) } }
        val navBack = InstrumentationRegistry.getInstrumentation().targetContext.getString(R.string.nav_back)
        rule.onNodeWithContentDescription(navBack).assertIsNotEnabled()
        rule.onNodeWithTag("contact_major").performScrollTo().assertIsNotEnabled()
        rule.onNodeWithTag("contact_phone").performScrollTo().assertIsNotEnabled()
        rule.onNodeWithTag("contact_save").performScrollTo().assertIsNotEnabled()
    }

    @Test fun passwordChangePageSubmitsOnImeDoneAndDisablesBackWhileSaving() {
        val actions = mutableListOf<ProfileAction>()
        val editableState = ProfileUiState(
            isLoading = false,
            student = demo,
            page = ProfilePage.ChangePassword,
        )
        rule.setContent { UTHConnectTheme { ProfileScreen(editableState, onAction = { actions.add(it) }) } }
        rule.onNodeWithTag("password_confirm").performScrollTo().performImeAction()
        rule.runOnIdle { assertTrue(actions.contains(ProfileAction.SubmitPassword)) }
    }

    @Test fun passwordChangePageDisablesBackWhileSaving() {
        val savingState = ProfileUiState(
            isLoading = false,
            student = demo,
            page = ProfilePage.ChangePassword,
            isSaving = true,
        )
        rule.setContent { UTHConnectTheme { ProfileScreen(savingState, onAction = {}) } }
        val navBack = InstrumentationRegistry.getInstrumentation().targetContext.getString(R.string.nav_back)
        rule.onNodeWithContentDescription(navBack).assertIsNotEnabled()
        rule.onNodeWithTag("password_save").performScrollTo().assertIsNotEnabled()
    }

    @Test fun logoutButtonIsDisabledWhileLoggingOut() {
        rule.setContent {
            UTHConnectTheme {
                ProfileScreen(
                    ProfileUiState(isLoading = false, student = demo, isLoggingOut = true),
                    onAction = {},
                )
            }
        }
        rule.onNodeWithTag("logout_button").performScrollTo().assertIsNotEnabled()
    }

    @Test fun logoutRequiresExplicitConfirmation() {
        val actions = mutableListOf<ProfileAction>()
        rule.setContent {
            UTHConnectTheme {
                ProfileScreen(ProfileUiState(false, demo, confirmLogout = true), onAction = { actions.add(it) })
            }
        }
        val title = InstrumentationRegistry.getInstrumentation().targetContext.getString(R.string.auth_logout_confirm_title)
        rule.onNodeWithText(title).assertExists()
        // No side-effect happens while the dialog is merely displayed.
        rule.runOnIdle { assertTrue(actions.isEmpty()) }
    }

    @Test fun organizerAndVerifiedDemoBadgesAppearOnProfile() {
        val organizer = demo.copy(role = UserRole.ORGANIZER, uthVerified = true)
        rule.setContent {
            UTHConnectTheme {
                ProfileScreen(ProfileUiState(false, organizer), onAction = {})
            }
        }
        rule.onNodeWithTag("profile_verified_badge").assertExists()
        rule.onNodeWithTag("profile_organizer_badge").assertExists()
    }

    @Test fun failedLogoutDialogShowsRetryAction() {
        val actions = mutableListOf<ProfileAction>()
        rule.setContent {
            UTHConnectTheme {
                ProfileScreen(
                    ProfileUiState(false, demo, failure = ProfileFailure.LogoutFailed, confirmLogout = true),
                    onAction = { actions.add(it) },
                )
            }
        }
        rule.onNodeWithTag("logout_retry_error").assertExists()
        rule.onNodeWithTag("logout_retry_or_confirm").performClick()
        rule.runOnIdle { assertTrue(actions.contains(ProfileAction.RetryLogout)) }
    }
}
