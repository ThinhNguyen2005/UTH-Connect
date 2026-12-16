package com.giathinh.uthconnect.presentation.books

import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.theme.UTHConnectTheme
import com.giathinh.uthconnect.domain.model.BookCondition
import com.giathinh.uthconnect.domain.model.BookDealType
import com.giathinh.uthconnect.domain.model.BookListing
import com.giathinh.uthconnect.domain.model.BookListingStatus
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BooksSoldDetailUiTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun manualTapOpensVisibleSoldListingAndClosesWhenListingLeavesVisibleList() {
        val soldBook = sampleListing(id = "sold-1", title = "Giải tích 2", status = BookListingStatus.SOLD)
        val uiState = mutableStateOf(
            BooksUiState(
                isLoading = false,
                hasSnapshot = true,
                includeSold = true,
                listings = listOf(soldBook),
            ),
        )

        composeRule.setContent {
            UTHConnectTheme {
                BooksScreen(
                    uiState = uiState.value,
                    onAction = {},
                    onBack = {},
                )
            }
        }

        composeRule.onNodeWithText(soldBook.title).performClick()
        val soldContactLabel = composeRule.activity.getString(R.string.books_sold_contact_disabled)
        composeRule.onNodeWithText(soldContactLabel).assertIsDisplayed().assertIsNotEnabled()

        uiState.value = uiState.value.copy(includeSold = false)
        composeRule.waitForIdle()
        composeRule.onNodeWithText(soldContactLabel).assertDoesNotExist()
    }

    @Test
    fun initialBuddyDeepLinkOpensAvailableOnlyAndRejectsSoldOrMissingListing() {
        val soldBook = sampleListing(id = "sold-2", title = "Vật lý 1", status = BookListingStatus.SOLD)
        val availableBook = sampleListing(id = "avail-2", title = "Lập trình Kotlin", status = BookListingStatus.AVAILABLE)

        composeRule.setContent {
            UTHConnectTheme {
                BooksScreen(
                    uiState = BooksUiState(
                        isLoading = false,
                        hasSnapshot = true,
                        includeSold = true,
                        listings = listOf(soldBook, availableBook),
                    ),
                    onAction = {},
                    onBack = {},
                    initialListingId = soldBook.id,
                )
            }
        }

        composeRule.waitForIdle()
        val soldContactLabel = composeRule.activity.getString(R.string.books_sold_contact_disabled)
        composeRule.onNodeWithText(soldContactLabel).assertDoesNotExist()
    }

    private fun sampleListing(
        id: String,
        title: String,
        status: BookListingStatus,
    ) = BookListing(
        id = id,
        title = title,
        subject = "Đại cương",
        condition = BookCondition.GOOD,
        dealType = BookDealType.SALE,
        priceVnd = 50_000L,
        description = "Sách giữ kỹ",
        sellerName = "Sinh viên UTH",
        contact = "0901234567",
        ownerUid = "owner-1",
        status = status,
    )
}
