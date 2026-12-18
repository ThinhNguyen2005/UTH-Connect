package com.giathinh.uthconnect.domain.repository

import com.giathinh.uthconnect.domain.model.BookCondition
import com.giathinh.uthconnect.domain.model.BookDealType
import com.giathinh.uthconnect.domain.model.BookListing
import com.giathinh.uthconnect.domain.model.BookListingStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

enum class BookListingsSortOrder { NEWEST, PRICE_LOW, PRICE_HIGH }

data class BookListingsQuery(
    val searchQuery: String = "",
    val dealType: BookDealType? = null,
    val condition: BookCondition? = null,
    val minPriceVnd: Long? = null,
    val maxPriceVnd: Long? = null,
    val sortOrder: BookListingsSortOrder = BookListingsSortOrder.NEWEST,
    val includeSold: Boolean = true,
    val onlyMine: Boolean = false,
)

data class BookListingsPaginationState(
    val hasMore: Boolean = false,
    val isLoadingMore: Boolean = false,
    val loadMoreFailed: Boolean = false,
    val lastSyncedAtMillis: Long = 0L,
)

// Cohesive repository contract preserves zero-arg defaults alongside query-scoped & detail-by-ID reads.
@Suppress("TooManyFunctions")
interface BookListingRepository {
    fun currentUserId(): String?
    fun observeUserIds(): Flow<String?> = flowOf(currentUserId())
    fun observeListings(): Flow<List<BookListing>>
    fun observeListings(query: BookListingsQuery): Flow<List<BookListing>> = observeListings()
    fun observePaginationState(): Flow<BookListingsPaginationState> = flowOf(BookListingsPaginationState())
    fun observePaginationState(query: BookListingsQuery): Flow<BookListingsPaginationState> = observePaginationState()
    suspend fun loadNextPage(): Result<Unit> = Result.success(Unit)
    suspend fun loadNextPage(query: BookListingsQuery): Result<Unit> = loadNextPage()
    suspend fun getListingById(id: String): Result<BookListing?> = Result.success(null)
    suspend fun saveListing(listing: BookListing): Result<Unit>
    suspend fun updateStatus(id: String, status: BookListingStatus): Result<Unit>
    suspend fun deleteListing(id: String): Result<Unit>
    fun refresh()
    suspend fun clearCache() = Unit
}
