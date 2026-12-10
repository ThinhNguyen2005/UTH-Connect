package com.giathinh.uthconnect.presentation.books

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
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
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BooksOwnerCardNarrowUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun ownerCardActionsRemainAccessibleAt320dpAnd200PercentFontScaleForBothStatuses() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val manageDesc = context.getString(R.string.books_manage_actions)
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
                LocalDensity provides Density(density = baseDensity.density, fontScale = 2.0f),
            ) {
                UTHConnectTheme {
                    Box(
                        modifier = Modifier
                            .width(320.dp)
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

        val manageButtons = composeRule.onAllNodesWithContentDescription(manageDesc)
        manageButtons[0]
            .assertIsDisplayed()
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText(markSoldLabel).assertIsDisplayed()
        composeRule.onNodeWithText(editLabel).assertIsDisplayed()
        composeRule.onNodeWithText(deleteLabel).assertIsDisplayed()
        composeRule.onNodeWithText(markSoldLabel).performClick()
        composeRule.waitForIdle()

        manageButtons[1]
            .assertIsDisplayed()
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText(markAvailableLabel).assertIsDisplayed()
        composeRule.onNodeWithText(editLabel).assertIsDisplayed()
        composeRule.onNodeWithText(deleteLabel).assertIsDisplayed()
        composeRule.onNodeWithText(markAvailableLabel).performClick()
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
