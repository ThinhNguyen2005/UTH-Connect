package com.giathinh.uthconnect.presentation.utilities.settings

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.giathinh.uthconnect.core.designsystem.theme.UTHConnectTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SettingsScreenUiTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun themeChoicesAreHiddenWhileLanguageSettingsRemainAvailable() {
        rule.setContent {
            UTHConnectTheme(darkTheme = false) {
                SettingsScreen(onBack = {})
            }
        }

        rule.onAllNodesWithText("English").assertCountEquals(1)
        rule.onAllNodesWithText("Giao diện").assertCountEquals(0)
        rule.onAllNodesWithText("Tối").assertCountEquals(0)
        rule.onAllNodesWithText("Hệ thống").assertCountEquals(0)
    }
}
