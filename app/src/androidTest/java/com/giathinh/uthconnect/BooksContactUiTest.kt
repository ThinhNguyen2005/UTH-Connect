package com.giathinh.uthconnect

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.test.platform.app.InstrumentationRegistry
import com.giathinh.uthconnect.domain.model.BookCondition
import com.giathinh.uthconnect.domain.model.BookDealType
import com.giathinh.uthconnect.domain.model.BookListing
import com.giathinh.uthconnect.presentation.books.BooksAction
import com.giathinh.uthconnect.presentation.books.BooksFailure
import com.giathinh.uthconnect.presentation.books.BooksScreen
import com.giathinh.uthconnect.presentation.books.BooksUiState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class BooksContactUiTest {
    @get:Rule val compose = createComposeRule()

    @Test fun contactFailureShowsError() {
        var opened = ""
        val handler = object : UriHandler {
            override fun openUri(uri: String) {
                opened = uri
                throw IllegalStateException("No handler")
            }
        }
        val listing = BookListing(
            "qa", "QA contact book", "QA", BookCondition.GOOD,
            BookDealType.SALE, 1000, "", "Seller", "qa@example.com", ownerUid = "seller",
        )
        compose.setContent {
            CompositionLocalProvider(LocalUriHandler provides handler) {
                BooksScreen(BooksUiState(isLoading = false, currentUserUid = "buyer", listings = listOf(listing)), {}, {})
            }
        }
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        compose.onAllNodes(hasScrollAction())[0].performScrollToNode(hasText(listing.title))
        compose.onNodeWithText(listing.title).performClick()
        compose.onNodeWithText(context.getString(R.string.books_contact_seller)).performClick()
        compose.onNodeWithText(context.getString(R.string.books_contact_failed_title)).assertExists()
        compose.runOnIdle { assertEquals("mailto:qa%40example.com", opened) }
    }

    @Test fun failedSaveKeepsFormAndShowsError() {
        var submissions = 0
        var state by mutableStateOf(BooksUiState(isLoading = false, currentUserUid = "owner"))
        compose.setContent {
            BooksScreen(state, { action ->
                if (action is BooksAction.Save) {
                    submissions++
                    state = state.copy(isSaving = true)
                }
            }, {})
        }
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        fun label(id: Int) = context.getString(id)
        compose.onNodeWithText(label(R.string.books_create), ignoreCase = true, useUnmergedTree = true)
            .performTouchInput { click() }
        listOf(
            R.string.books_book_title to "Offline book",
            R.string.books_subject to "QA",
            R.string.books_price to "1000",
            R.string.books_seller to "Seller",
            R.string.books_contact to "qa@example.com",
        ).forEach { (id, value) ->
            compose.onNodeWithText(label(id)).performScrollTo().performTextInput(value)
        }
        val save = compose.onNodeWithText(label(R.string.books_save), ignoreCase = true)
        save.performClick()
        save.assertIsNotEnabled()
        compose.runOnIdle {
            assertEquals(1, submissions)
            state = state.copy(isSaving = false, saveFailure = BooksFailure.SAVE_FAILED)
        }
        compose.onNodeWithText(label(R.string.books_save_error)).assertExists()
        compose.onNodeWithText("Offline book").assertExists()
    }
}
