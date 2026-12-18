package com.giathinh.uthconnect.presentation.books

import com.giathinh.uthconnect.domain.model.BookCondition
import com.giathinh.uthconnect.domain.model.BookDealType
import com.giathinh.uthconnect.domain.model.BookListing
import com.giathinh.uthconnect.domain.model.BookListingStatus
import com.giathinh.uthconnect.domain.repository.BookListingsQuery
import com.giathinh.uthconnect.domain.repository.BookListingsSortOrder

enum class BooksFailure {
    LOAD_FAILED,
    LOAD_NETWORK,
    LOAD_UNAUTHENTICATED,
    LOAD_FORBIDDEN,
    LOAD_SERVER,
    SAVE_FAILED,
    DELETE_FAILED,
    UPDATE_STATUS_FAILED,
}

data class BooksUiState(
    val isLoading: Boolean = true,
    val hasSnapshot: Boolean = false,
    val isRefreshing: Boolean = false,
    val hasMore: Boolean = false,
    val isLoadingMore: Boolean = false,
    val loadMoreFailed: Boolean = false,
    val isSaving: Boolean = false,
    val mutatingIds: Set<String> = emptySet(),
    val currentUserUid: String? = null,
    val listings: List<BookListing> = emptyList(),
    val query: String = "",
    val filter: BooksFilter = BooksFilter.ALL,
    val condition: BookCondition? = null,
    val minimumPrice: String = "",
    val maximumPrice: String = "",
    val sort: BooksSort = BooksSort.NEWEST,
    val includeSold: Boolean = false,
    val onlyMine: Boolean = false,
    val refreshSucceeded: Boolean = false,
    val loadFailure: BooksFailure? = null,
    val saveFailure: BooksFailure? = null,
    val lastSavedId: String? = null,
    val deepLinkDetail: BookListing? = null,
) {
    /** Backwards-compatibility property for existing code and tests. */
    val failure: BooksFailure? get() = loadFailure ?: saveFailure

    val activeFilterCount: Int
        get() = listOf(
            condition != null,
            minimumPrice.isNotBlank(),
            maximumPrice.isNotBlank(),
            sort != BooksSort.NEWEST,
            includeSold,
        ).count { it }

    val showPaginationFooter: Boolean
        get() = hasSnapshot && (hasMore || isLoadingMore || loadMoreFailed)

    val visibleListings: List<BookListing>
        get() = listings.filter { listing ->
            (!onlyMine || (currentUserUid != null && listing.ownerUid == currentUserUid)) &&
                (includeSold || listing.status == BookListingStatus.AVAILABLE) &&
                (
                    filter == BooksFilter.ALL || (filter == BooksFilter.SALE && listing.dealType == BookDealType.SALE) ||
                        (filter == BooksFilter.EXCHANGE && listing.dealType == BookDealType.EXCHANGE)
                    ) &&
                (condition == null || listing.condition == condition) &&
                (minimumPrice.toLongOrNull()?.let { minimum -> listing.priceVnd?.let { it >= minimum } ?: false } != false) &&
                (maximumPrice.toLongOrNull()?.let { maximum -> listing.priceVnd?.let { it <= maximum } ?: false } != false) &&
                (
                    query.isBlank() || listOf(listing.title, listing.subject, listing.description)
                        .any { it.contains(query.trim(), ignoreCase = true) }
                    )
        }.let { matches ->
            when (sort) {
                BooksSort.NEWEST -> matches.sortedWith(
                    compareByDescending<BookListing> { it.createdAt }.thenBy { it.id },
                )

                BooksSort.PRICE_LOW -> matches.sortedWith(
                    compareBy<BookListing> { it.priceVnd ?: Long.MAX_VALUE }.thenBy { it.id },
                )

                BooksSort.PRICE_HIGH -> matches.sortedWith(
                    compareByDescending<BookListing> { it.priceVnd ?: Long.MIN_VALUE }.thenBy { it.id },
                )
            }
        }

    fun resolveInitialDetail(initialListingId: String): BookListing? = listings.firstOrNull {
        it.id == initialListingId && it.status == BookListingStatus.AVAILABLE
    }

    fun reconcileOpenDetail(
        openListingId: String,
        visible: List<BookListing> = visibleListings,
    ): BookListing? = visible.firstOrNull { it.id == openListingId }
        ?: deepLinkDetail?.takeIf { it.id == openListingId }

    fun toQuery(): BookListingsQuery = BookListingsQuery(
        searchQuery = query.trim(),
        dealType = when (filter) {
            BooksFilter.ALL -> null
            BooksFilter.SALE -> BookDealType.SALE
            BooksFilter.EXCHANGE -> BookDealType.EXCHANGE
        },
        condition = condition,
        minPriceVnd = minimumPrice.trim().toLongOrNull(),
        maxPriceVnd = maximumPrice.trim().toLongOrNull(),
        sortOrder = when (sort) {
            BooksSort.NEWEST -> BookListingsSortOrder.NEWEST
            BooksSort.PRICE_LOW -> BookListingsSortOrder.PRICE_LOW
            BooksSort.PRICE_HIGH -> BookListingsSortOrder.PRICE_HIGH
        },
        includeSold = includeSold,
        onlyMine = onlyMine,
    )
}
