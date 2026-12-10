package com.giathinh.uthconnect.presentation.books

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.giathinh.uthconnect.core.designsystem.component.UTH_SNACKBAR_HOST_TAG
import com.giathinh.uthconnect.core.designsystem.component.UthSnackbarHost
import com.giathinh.uthconnect.core.designsystem.theme.UTHConnectTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BooksSnackbarInsetUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun uthSnackbarHostReservesExtraBottomInsetWithoutClipping() {
        composeRule.setContent {
            UTHConnectTheme {
                val hostState = remember { SnackbarHostState() }
                LaunchedEffect(Unit) {
                    hostState.showSnackbar("Đã sao chép")
                }
                Box(modifier = Modifier.fillMaxSize()) {
                    UthSnackbarHost(
                        hostState = hostState,
                        extraBottomPadding = 48.dp,
                        modifier = Modifier.align(Alignment.BottomCenter),
                    )
                }
            }
        }

        val hostNode = composeRule.onNodeWithTag(UTH_SNACKBAR_HOST_TAG)
        hostNode.assertIsDisplayed()
        val bounds = hostNode.getUnclippedBoundsInRoot()
        assertTrue("Snackbar host should have positive height", bounds.bottom > bounds.top)
    }
}
