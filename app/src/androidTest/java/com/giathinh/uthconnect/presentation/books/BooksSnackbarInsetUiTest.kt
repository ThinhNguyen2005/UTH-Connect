package com.giathinh.uthconnect.presentation.books

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.component.UTH_SNACKBAR_HOST_TAG
import com.giathinh.uthconnect.core.designsystem.theme.UTHConnectTheme
import com.giathinh.uthconnect.domain.model.BookCondition
import com.giathinh.uthconnect.domain.model.BookDealType
import com.giathinh.uthconnect.domain.model.BookListing
import com.giathinh.uthconnect.domain.model.BookListingStatus
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BooksSnackbarInsetUiTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun booksScreenCopiedSnackbarClearsRealSystemNavigationBar() {
        val sampleBook = BookListing(
            id = "book-inset-test-1",
            title = "Giải tích 1",
            subject = "Toán đại cương",
            condition = BookCondition.GOOD,
            dealType = BookDealType.SALE,
            priceVnd = 45_000L,
            description = "Sách còn mới, không ghi chú",
            sellerName = "Sinh viên UTH",
            contact = "0901234567",
            ownerUid = "owner-1",
            status = BookListingStatus.AVAILABLE,
        )
        val copyLabel = composeRule.activity.getString(R.string.books_copy_contact)
        val closeLabel = composeRule.activity.getString(R.string.books_close)
        val copiedMessage = composeRule.activity.getString(R.string.books_contact_copied)

        composeRule.runOnUiThread {
            WindowCompat.setDecorFitsSystemWindows(composeRule.activity.window, false)
        }

        composeRule.setContent {
            UTHConnectTheme {
                BooksScreen(
                    uiState = BooksUiState(
                        isLoading = false,
                        currentUserUid = "viewer-2",
                        listings = listOf(sampleBook),
                    ),
                    onAction = {},
                    onBack = {},
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithText(sampleBook.title).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText(copyLabel).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText(closeLabel).performClick()
        composeRule.waitForIdle()

        val hostNode = composeRule.onNodeWithTag(UTH_SNACKBAR_HOST_TAG)
        val snackbarTextNode = composeRule.onNodeWithText(copiedMessage)
        hostNode.assertIsDisplayed()
        snackbarTextNode.assertIsDisplayed()

        var navBarBottomPx = 0
        var imeBottomPx = 0
        var windowHeightPx = 0
        composeRule.runOnUiThread {
            val decorView = composeRule.activity.window.decorView
            windowHeightPx = decorView.height
            val insets = ViewCompat.getRootWindowInsets(decorView)
            navBarBottomPx = insets?.getInsets(WindowInsetsCompat.Type.navigationBars())?.bottom ?: 0
            imeBottomPx = insets?.getInsets(WindowInsetsCompat.Type.ime())?.bottom ?: 0
        }

        assertTrue(
            "Device/emulator should expose a real bottom navigation bar inset (> 0px), actual=$navBarBottomPx",
            navBarBottomPx > 0,
        )

        val systemBottomInsetPx = maxOf(navBarBottomPx, imeBottomPx)
        val systemBottomBarTopPx = windowHeightPx - systemBottomInsetPx
        val snackbarBottomPx = snackbarTextNode.fetchSemanticsNode().boundsInWindow.bottom
        val hostBottomPx = hostNode.fetchSemanticsNode().boundsInWindow.bottom

        val snackbarAssertionMessage =
            "Snackbar bottom ($snackbarBottomPx) must stay above system bar top " +
                "($systemBottomBarTopPx, nav=$navBarBottomPx, ime=$imeBottomPx)"
        assertTrue(snackbarAssertionMessage, snackbarBottomPx <= systemBottomBarTopPx + 1f)
        assertTrue(
            "Snackbar host bottom ($hostBottomPx) must stay above system bar top ($systemBottomBarTopPx)",
            hostBottomPx <= systemBottomBarTopPx + 1f,
        )
    }
}
