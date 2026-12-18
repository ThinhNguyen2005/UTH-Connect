package com.giathinh.uthconnect.domain.repository

import com.giathinh.uthconnect.domain.model.BookListing
import com.giathinh.uthconnect.domain.model.BookListingStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

data class BookListingsPaginationState(
    val hasMore: Boolean = false,
    val isLoadingMore: Boolean = false,
    val loadMoreFailed: Boolean = false,
    val lastSyncedAtMillis: Long = 0L,
)

interface BookListingRepository {
    fun currentUserId(): String?
    fun observeUserIds(): Flow<String?> = flowOf(currentUserId())
    fun observeListings(): Flow<List<BookListing>>
    fun observePaginationState(): Flow<BookListingsPaginationState> = flowOf(BookListingsPaginationState())
    suspend fun loadNextPage(): Result<Unit> = Result.success(Unit)
    suspend fun saveListing(listing: BookListing): Result<Unit>
    suspend fun updateStatus(id: String, status: BookListingStatus): Result<Unit>
    suspend fun deleteListing(id: String): Result<Unit>
    fun refresh()
    suspend fun clearCache() = Unit
}
