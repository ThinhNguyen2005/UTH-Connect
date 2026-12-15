package com.giathinh.uthconnect.presentation.books

import android.graphics.Bitmap
import android.util.Log
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.click
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.theme.UTHConnectTheme
import com.giathinh.uthconnect.domain.model.BookCondition
import com.giathinh.uthconnect.domain.model.BookDealType
import com.giathinh.uthconnect.domain.model.BookListing
import com.giathinh.uthconnect.domain.model.BookListingStatus
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BooksOwnerCardNarrowUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun pullFromTopShowsIndicatorUntilResultAndKeepsRowsOnFailure() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val book = BookListing(
            "one", "Kotlin", "IT", BookCondition.GOOD, BookDealType.SALE, 1000, "", "Seller", "qa@example.com",
        )
        val state = mutableStateOf(
            BooksUiState(isLoading = false, hasSnapshot = true, currentUserUid = "buyer", listings = listOf(book)),
        )
        val requests = mutableListOf<BooksAction>()
        composeRule.setContent {
            UTHConnectTheme {
                BooksScreen(state.value, { action ->
                    requests.add(action)
                    state.value = state.value.copy(isRefreshing = true, loadFailure = null)
                }, {})
            }
        }
        val indicator = composeRule.onNodeWithContentDescription(context.getString(R.string.books_refreshing))
        indicator.assertDoesNotExist()
        val grid = composeRule.onNodeWithTag(BOOKS_GRID_TAG)
        val visualIndicator = composeRule.onNodeWithTag(BOOKS_REFRESH_INDICATOR_TAG)
        visualIndicator.assertDoesNotExist()
        grid.performTouchInput {
            down(topCenter)
            moveTo(center)
            moveTo(bottomCenter)
        }
        visualIndicator.assertIsDisplayed()
        composeRule.runOnIdle { assertEquals(emptyList<BooksAction>(), requests) }
        grid.performTouchInput { up() }
        indicator.assertIsDisplayed()
        composeRule.onNodeWithText(book.title).assertIsDisplayed()
        composeRule.runOnIdle {
            assertEquals(listOf(BooksAction.Refresh), requests)
            state.value = state.value.copy(isRefreshing = false, loadFailure = BooksFailure.LOAD_FAILED)
        }
        indicator.assertDoesNotExist()
        composeRule.onNodeWithText(book.title).assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.common_retry)).performClick()
        indicator.assertIsDisplayed()
        composeRule.runOnIdle {
            assertEquals(BooksAction.Retry, requests.last())
            state.value = state.value.copy(isRefreshing = false)
        }
        indicator.assertDoesNotExist()
        visualIndicator.assertDoesNotExist()
        composeRule.onNodeWithText(context.getString(R.string.common_retry)).assertDoesNotExist()
    }

    @Test
    fun ownerCardActionsRemainAccessibleInTwoColumnGridAt320dpUnderLargeTextThreshold() {
        verifyOwnerCardActionsAt(widthDp = 320, fontScale = 1.3f)
    }

    @Test
    fun ownerCardActionsRemainAccessibleAt320dpAnd200PercentFontScaleWithScrolling() {
        verifyOwnerCardActionsAt(widthDp = 320, fontScale = 2.0f)
    }

    @Test
    fun skeletonAndContentShareColumnsAtNormalFontSize() = verifyGridTransition(1f, twoColumns = true)

    @Test
    fun skeletonAndContentShareColumnsAtLargeFontSize() = verifyGridTransition(2f, twoColumns = false)

    private fun verifyGridTransition(scale: Float, twoColumns: Boolean) {
        val state = mutableStateOf(BooksUiState())
        val book = BookListing(
            id = "one", title = "Kotlin", subject = "IT", condition = BookCondition.GOOD,
            dealType = BookDealType.SALE, priceVnd = 1000, description = "", sellerName = "Student",
            contact = "student@example.edu",
        )
        composeRule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) {
                UTHConnectTheme {
                    BooksScreen(state.value, {}, {}, modifier = Modifier.width(320.dp))
                }
            }
        }
        fun firstCardWidth() = composeRule.onAllNodesWithTag(BOOK_CARD_TAG, useUnmergedTree = true)[0]
            .fetchSemanticsNode().boundsInRoot.width
        val gridWidth = composeRule.onNodeWithTag(BOOKS_GRID_TAG).fetchSemanticsNode().boundsInRoot.width
        val skeletonWidth = firstCardWidth()
        assertEquals(twoColumns, skeletonWidth < gridWidth / 2)
        composeRule.runOnIdle {
            state.value = BooksUiState(isLoading = false, hasSnapshot = true, listings = listOf(book, book.copy(id = "two")))
        }
        assertEquals(skeletonWidth, firstCardWidth(), 1f)
    }

    private fun verifyOwnerCardActionsAt(widthDp: Int, fontScale: Float) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val markSoldLabel = context.getString(R.string.books_mark_sold)
        val markAvailableLabel = context.getString(R.string.books_mark_available)
        val editLabel = context.getString(R.string.books_edit)
        val deleteLabel = context.getString(R.string.books_delete)

        val availableBook = BookListing(
            id = "mine-available",
            title = "Triết học Mác - Lênin",
            subject = "CNTT",
            condition = BookCondition.GOOD,
            dealType = BookDealType.SALE,
            priceVnd = 79_000L,
            description = "Sách sạch đẹp",
            sellerName = "Sinh viên A",
            contact = "0901234567",
            ownerUid = "owner-1",
            status = BookListingStatus.AVAILABLE,
        )
        val soldBook = availableBook.copy(
            id = "mine-sold",
            title = "Lịch sử Đảng",
            status = BookListingStatus.SOLD,
        )
        val statusChanges = mutableListOf<Pair<String, BookListingStatus>>()

        composeRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density = baseDensity.density, fontScale = fontScale),
            ) {
                UTHConnectTheme {
                    Box(
                        modifier = Modifier
                            .width(widthDp.dp)
                            .fillMaxHeight(),
                    ) {
                        BooksScreen(
                            uiState = BooksUiState(
                                isLoading = false,
                                currentUserUid = "owner-1",
                                onlyMine = true,
                                includeSold = true,
                                listings = listOf(availableBook, soldBook),
                            ),
                            onAction = { action ->
                                if (action is BooksAction.SetStatus) {
                                    statusChanges.add(action.listing.id to action.status)
                                }
                            },
                            onBack = {},
                        )
                    }
                }
            }
        }

        composeRule.waitForIdle()

        composeRule.onNodeWithTag(BOOKS_GRID_TAG).performScrollToKey(availableBook.id)
        composeRule.waitForIdle()
        val manage = composeRule.onNodeWithTag("book_manage_${availableBook.id}")
        manage.performScrollTo().assertIsDisplayed().assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
        val postLabel = context.getString(R.string.books_create)
        val manageLabel = context.getString(R.string.books_manage_actions)
        fun recordState(stage: String) {
            val manageBounds = composeRule.onAllNodesWithTag("book_manage_${availableBook.id}", useUnmergedTree = true)
                .fetchSemanticsNodes().map { it.boundsInWindow }
            val postBounds = composeRule.onAllNodesWithText(postLabel, useUnmergedTree = true)
                .fetchSemanticsNodes().map { it.boundsInWindow }
            val actionBounds = composeRule.onAllNodesWithText(markSoldLabel, useUnmergedTree = true)
                .fetchSemanticsNodes().map { it.boundsInWindow }
            val rootBounds = composeRule.onAllNodes(isRoot(), useUnmergedTree = true)
                .fetchSemanticsNodes().map { it.boundsInWindow }
            val manageTitles = composeRule.onAllNodesWithText(manageLabel, useUnmergedTree = true)
                .fetchSemanticsNodes().size
            Log.i("LoadingOwnerDiag", "$stage manage=$manageBounds post=$postBounds sold=$actionBounds roots=$rootBounds")
            Log.i("LoadingOwnerDiag", "$stage manageTitles=$manageTitles")
            val bitmap = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
            if (bitmap != null) {
                File(context.filesDir, "loading-owner-$stage.png").outputStream().use {
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
                }
            }
        }
        recordState("before")
        manage.performTouchInput { click() }
        composeRule.waitForIdle()
        recordState("touch")
        if (composeRule.onAllNodesWithText(markSoldLabel, useUnmergedTree = true).fetchSemanticsNodes().isEmpty()) {
            manage.performSemanticsAction(SemanticsActions.OnClick) { it() }
            composeRule.waitForIdle()
            recordState("semantic")
        }

        composeRule.onNodeWithText(markSoldLabel).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText(editLabel).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText(deleteLabel).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText(markSoldLabel).performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag(BOOKS_GRID_TAG).performScrollToKey(soldBook.id)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("book_manage_${soldBook.id}")
            .performScrollTo()
            .assertIsDisplayed()
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText(markAvailableLabel).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText(editLabel).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText(deleteLabel).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText(markAvailableLabel).performScrollTo().performClick()
        composeRule.waitForIdle()

        assertEquals(
            listOf(
                availableBook.id to BookListingStatus.SOLD,
                soldBook.id to BookListingStatus.AVAILABLE,
            ),
            statusChanges,
        )
    }
}
