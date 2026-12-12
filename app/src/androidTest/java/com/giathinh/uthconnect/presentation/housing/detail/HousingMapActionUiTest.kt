package com.giathinh.uthconnect.presentation.housing.detail

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.theme.UTHConnectTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class HousingMapActionUiTest {

    @get:Rule
    val rule = createComposeRule()

    @Test
    fun embeddedMapActionExposesLocalizedLabelButtonRoleAndClick() {
        var opened = false
        val expectedLabel = InstrumentationRegistry.getInstrumentation().targetContext
            .getString(R.string.housing_detail_map_preview)

        rule.setContent {
            UTHConnectTheme {
                EmbeddedListingMiniMap(
                    latitude = 10.8313,
                    longitude = 106.6553,
                    addressLabel = "123 Quang Trung",
                    onOpenMap = { opened = true },
                )
            }
        }

        rule.onNodeWithContentDescription(expectedLabel)
            .assertExists()
            .assertHasClickAction()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
            .performClick()

        assertTrue(opened)
    }
}
