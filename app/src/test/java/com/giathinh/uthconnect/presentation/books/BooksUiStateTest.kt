package com.giathinh.uthconnect.presentation.books

import com.giathinh.uthconnect.domain.model.BookCondition
import com.giathinh.uthconnect.domain.model.BookDealType
import com.giathinh.uthconnect.domain.model.BookListing
import com.giathinh.uthconnect.domain.model.BookListingStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BooksUiStateTest {
    @Test
    fun `query and filters hide sold and unrelated listings`() {
        val kotlinBook = listing("Kotlin for Android", BookDealType.SALE)
        val soldBook = listing("Java Basics", BookDealType.SALE, BookListingStatus.SOLD)
        val exchangeBook = listing("Kotlin Notes", BookDealType.EXCHANGE)

        val state = BooksUiState(
            isLoading = false,
            listings = listOf(kotlinBook, soldBook, exchangeBook),
            query = "kotlin",
            filter = BooksFilter.SALE,
        )

        assertEquals(listOf(kotlinBook), state.visibleListings)
    }

    @Test
    fun `price range excludes exchanges without a price`() {
        val cheap = listing("Cheap", BookDealType.SALE).copy(priceVnd = 1000)
        val expensive = listing("Expensive", BookDealType.SALE).copy(priceVnd = 5000)
        val exchange = listing("Exchange", BookDealType.EXCHANGE).copy(priceVnd = null)

        val state = BooksUiState(
            isLoading = false,
            listings = listOf(cheap, expensive, exchange),
            minimumPrice = "900",
            maximumPrice = "2000",
        )

        assertEquals(listOf(cheap), state.visibleListings)
    }

    @Test
    fun `onlyMine filters to listings owned by currentUserUid`() {
        val mine = listing("My Book", BookDealType.SALE).copy(ownerUid = "uid-1")
        val peer = listing("Peer Book", BookDealType.SALE).copy(ownerUid = "uid-2")

        val state = BooksUiState(
            isLoading = false,
            currentUserUid = "uid-1",
            listings = listOf(mine, peer),
            onlyMine = true,
        )

        assertEquals(listOf(mine), state.visibleListings)
    }

    @Test
    fun `activeFilterCount counts active advanced filters`() {
        val base = BooksUiState(isLoading = false)
        assertEquals(0, base.activeFilterCount)

        val filtered = base.copy(
            condition = BookCondition.NEW,
            minimumPrice = "10000",
            sort = BooksSort.PRICE_LOW,
            includeSold = true,
        )
        assertEquals(4, filtered.activeFilterCount)
    }

    @Test
    fun `reconcileOpenDetail keeps visible sold listing open and closes when hidden by filter or removal`() {
        val availableBook = listing("Kotlin", BookDealType.SALE, BookListingStatus.AVAILABLE)
        val soldBook = listing("Calculus", BookDealType.SALE, BookListingStatus.SOLD)

        val showingSold = BooksUiState(
            isLoading = false,
            listings = listOf(availableBook, soldBook),
            includeSold = true,
        )
        assertEquals(soldBook, showingSold.reconcileOpenDetail(soldBook.id))

        val hidingSold = showingSold.copy(includeSold = false)
        assertNull(hidingSold.reconcileOpenDetail(soldBook.id))

        val removedFromFeed = showingSold.copy(listings = listOf(availableBook))
        assertNull(removedFromFeed.reconcileOpenDetail(soldBook.id))
    }

    @Test
    fun `resolveInitialDetail only opens AVAILABLE listings for UTH Buddy deep links`() {
        val availableBook = listing("Kotlin", BookDealType.SALE, BookListingStatus.AVAILABLE)
        val soldBook = listing("Calculus", BookDealType.SALE, BookListingStatus.SOLD)
        val state = BooksUiState(
            isLoading = false,
            listings = listOf(availableBook, soldBook),
            includeSold = true,
        )

        assertEquals(availableBook, state.resolveInitialDetail(availableBook.id))
        assertNull(state.resolveInitialDetail(soldBook.id))
        assertNull(state.resolveInitialDetail("missing-or-hidden-id"))
    }

    private fun listing(title: String, deal: BookDealType, status: BookListingStatus = BookListingStatus.AVAILABLE) = BookListing(
        id = "$title-$deal", title = title, subject = "CS", condition = BookCondition.GOOD,
        dealType = deal, priceVnd = 1000, description = "", sellerName = "Seller",
        contact = "0901234567", status = status,
    )
}
