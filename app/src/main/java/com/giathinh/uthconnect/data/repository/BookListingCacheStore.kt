package com.giathinh.uthconnect.data.repository

import com.giathinh.uthconnect.domain.model.BookListing
import com.giathinh.uthconnect.domain.repository.BookListingsPaginationState
import com.giathinh.uthconnect.domain.repository.BookListingsQuery
import com.giathinh.uthconnect.domain.repository.BookListingsSortOrder
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.Instant
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.cancellation.CancellationException

internal data class BookKeysetCursor(
    val createdAtIso: String,
    val id: String,
)

internal data class CachedBookPageItem(
    val listing: BookListing,
    val rawCreatedAtIso: String,
)

internal data class BookFetchFence(
    val generation: Long,
    val snapshotEpoch: Long,
    val baselineCommitSeq: Long,
)

internal data class BookQuerySliceSnapshot(
    val hasLoaded: Boolean = false,
    val items: List<BookListing> = emptyList(),
    val pagination: BookListingsPaginationState = BookListingsPaginationState(),
    val cursor: BookKeysetCursor? = null,
    val loadedServerRows: Int = 0,
)

internal data class BookCacheSnapshot(
    val ownerUserId: String? = null,
    val sessionGeneration: Long = 0L,
    val slices: Map<BookListingsQuery, BookQuerySliceSnapshot> = emptyMap(),
) {
    fun sliceFor(query: BookListingsQuery): BookQuerySliceSnapshot = slices[query] ?: BookQuerySliceSnapshot()
}

private const val MAX_QUERY_SLICES = 8

/**
 * Thread-safe, session-scoped in-memory entity store (`entitiesById`), query-slice cache,
 * and cancellation-safe single-flight request deduplicator for Book Marketplace listings.
 */
@Suppress("TooManyFunctions") // Cohesive store owns session resets, slice caching, single-flight, and mutations.
internal class BookListingCacheStore(
    private val clockMillis: () -> Long = System::currentTimeMillis,
) {
    private val mutex = Mutex()
    private val requestGate = Mutex()
    private val mutationCounter = AtomicLong(0L)

    private var ownerUserId: String? = null
    private var sessionGeneration: Long = 0L
    private var commitCounter: Long = 0L
    private val entitiesById = LinkedHashMap<String, BookListing>()
    private val rawCreatedAtById = LinkedHashMap<String, String>()
    private val appliedMutationSeq = HashMap<String, Long>()
    private val lastCommitSeqById = HashMap<String, Long>()
    private val deletedInSnapshot = HashSet<String>()
    private val querySlices = LinkedHashMap<BookListingsQuery, MutableQuerySlice>()
    private val inFlightPages = HashMap<Pair<BookListingsQuery, Boolean>, InFlightPageFetch>()

    private val snapshot = MutableStateFlow(BookCacheSnapshot())
    val snapshots: Flow<BookCacheSnapshot> = snapshot.asStateFlow()

    private class MutableQuerySlice(val query: BookListingsQuery) {
        val ids = LinkedHashSet<String>()
        var snapshotEpoch: Long = 0L
        var lastSyncedAtMillis: Long = 0L
        var hasLoaded: Boolean = false
        var hasMore: Boolean = false
        var isLoadingMore: Boolean = false
        var loadMoreFailed: Boolean = false
        var lastServerCursor: BookKeysetCursor? = null
        var loadedServerRows: Int = 0
    }

    private class InFlightPageFetch(
        val generation: Long,
        val userId: String,
        val deferred: CompletableDeferred<Result<Unit>?> = CompletableDeferred(),
    )

    suspend fun ensureSession(userId: String?): Long = mutex.withLock {
        if (ownerUserId != userId) {
            ownerUserId = userId
            resetSessionLocked()
        }
        sessionGeneration
    }

    suspend fun clearSession() = mutex.withLock {
        ownerUserId = null
        resetSessionLocked()
    }

    private fun resetSessionLocked() {
        sessionGeneration += 1L
        commitCounter = 0L
        entitiesById.clear()
        rawCreatedAtById.clear()
        appliedMutationSeq.clear()
        lastCommitSeqById.clear()
        deletedInSnapshot.clear()
        querySlices.clear()
        publishLocked()
    }

    suspend fun sliceStateFor(userId: String, query: BookListingsQuery): BookQuerySliceSnapshot = mutex.withLock {
        if (ownerUserId != userId) return@withLock BookQuerySliceSnapshot()
        snapshot.value.sliceFor(query)
    }

    suspend fun getCached(userId: String, listingId: String): BookListing? = mutex.withLock {
        if (ownerUserId == userId) entitiesById[listingId] else null
    }

    fun allocateMutationSeq(): Long = mutationCounter.incrementAndGet()

    suspend fun singleFlightPage(
        generation: Long,
        userId: String,
        query: BookListingsQuery,
        isFirstPage: Boolean,
        block: suspend (BookFetchFence) -> Result<Unit>,
    ): Result<Unit> {
        val slotKey = query to isFirstPage
        while (true) {
            val (flight, isOwner) = acquireFlightSlot(slotKey, generation, userId)
            if (!isOwner) {
                val shared = flight.deferred.await()
                if (shared != null) return shared
                currentCoroutineContext().ensureActive()
                continue
            }

            var terminalResult: Result<Unit>? =
                Result.failure(IllegalStateException("In-flight page request aborted"))
            try {
                val fence = captureFetchFence(generation, userId, query)
                return block(fence).also { terminalResult = it }
            } catch (cancelled: CancellationException) {
                terminalResult = null
                throw cancelled
            } finally {
                withContext(NonCancellable) {
                    requestGate.withLock {
                        if (inFlightPages[slotKey] === flight) inFlightPages.remove(slotKey)
                    }
                }
                flight.deferred.complete(terminalResult)
            }
        }
    }

    private suspend fun acquireFlightSlot(
        slotKey: Pair<BookListingsQuery, Boolean>,
        generation: Long,
        userId: String,
    ): Pair<InFlightPageFetch, Boolean> = requestGate.withLock {
        val existing = inFlightPages[slotKey]
        if (existing != null && existing.generation == generation && existing.userId == userId) {
            existing to false
        } else {
            InFlightPageFetch(generation, userId).also { inFlightPages[slotKey] = it } to true
        }
    }

    private suspend fun captureFetchFence(
        generation: Long,
        userId: String,
        query: BookListingsQuery,
    ): BookFetchFence = mutex.withLock {
        val activeGen =
            if (ownerUserId == userId && sessionGeneration == generation) sessionGeneration else -1L
        val sliceEpoch = querySlices[query]?.snapshotEpoch ?: 0L
        BookFetchFence(activeGen, sliceEpoch, commitCounter)
    }

    // Slice application requires fence, owner, query key, rows, hasMore flag, and replace mode.
    @Suppress("LongParameterList")
    suspend fun applyPage(
        fence: BookFetchFence,
        userId: String,
        query: BookListingsQuery,
        rows: List<CachedBookPageItem>,
        nextHasMore: Boolean,
        replace: Boolean,
    ): Boolean = mutex.withLock {
        if (ownerUserId != userId || sessionGeneration != fence.generation) return@withLock false
        val slice = getOrCreateSliceLocked(query)
        if (!replace && slice.snapshotEpoch != fence.snapshotEpoch) return@withLock false

        if (replace) {
            prepareReplacedSliceLocked(slice, fence.baselineCommitSeq, userId)
            slice.loadedServerRows = rows.size
        } else {
            slice.loadedServerRows += rows.size
        }

        mergePageRowsLocked(slice, rows, fence.baselineCommitSeq, userId)
        rows.lastOrNull()?.let { tail ->
            val createdAtIso = tail.rawCreatedAtIso.ifBlank { Instant.ofEpochMilli(tail.listing.createdAt).toString() }
            slice.lastServerCursor = BookKeysetCursor(createdAtIso = createdAtIso, id = tail.listing.id)
        }
        slice.hasMore = nextHasMore
        slice.isLoadingMore = false
        slice.loadMoreFailed = false
        publishLocked()
        true
    }

    private fun prepareReplacedSliceLocked(
        slice: MutableQuerySlice,
        baselineCommitSeq: Long,
        userId: String,
    ) {
        slice.snapshotEpoch += 1L
        slice.lastSyncedAtMillis = clockMillis()
        val preserved = slice.ids.filter { id ->
            val committedNewer = (lastCommitSeqById[id] ?: 0L) > baselineCommitSeq
            committedNewer && entitiesById[id]?.let {
                BookListingQueryBuilder.matchesQuery(it, slice.query, userId)
            } == true
        }
        slice.ids.clear()
        slice.ids.addAll(preserved)
        deletedInSnapshot.retainAll { (lastCommitSeqById[it] ?: 0L) > baselineCommitSeq }
        slice.lastServerCursor = null
        slice.hasLoaded = true
    }

    private fun mergePageRowsLocked(
        slice: MutableQuerySlice,
        rows: List<CachedBookPageItem>,
        baselineCommitSeq: Long,
        userId: String,
    ) {
        for (item in rows) {
            val id = item.listing.id
            val committedNewer = (lastCommitSeqById[id] ?: 0L) > baselineCommitSeq
            val locallyDeleted = committedNewer && id in deletedInSnapshot
            val locallyUpdated = committedNewer && id in entitiesById
            if (!locallyDeleted && !locallyUpdated) {
                entitiesById[id] = item.listing
                rawCreatedAtById[id] = item.rawCreatedAtIso
            }
            val current = entitiesById[id]
            val matches = current != null && BookListingQueryBuilder.matchesQuery(current, slice.query, userId)
            if (!locallyDeleted && matches) {
                slice.ids.add(id)
            }
        }
    }

    suspend fun setLoadingMore(
        generation: Long,
        userId: String,
        query: BookListingsQuery,
        loading: Boolean,
        failed: Boolean,
    ) = mutex.withLock {
        if (ownerUserId != userId || sessionGeneration != generation) return@withLock
        val slice = querySlices[query] ?: return@withLock
        slice.isLoadingMore = loading
        slice.loadMoreFailed = failed
        publishLocked()
    }

    // Mutation reconciliation tracks fence, owner, sequence, optional entity/delete, timestamp, and detail mode.
    @Suppress("LongParameterList")
    suspend fun reconcileMutation(
        generation: Long,
        userId: String,
        mutationSeq: Long,
        listing: BookListing? = null,
        deleteId: String? = null,
        rawCreatedAtIso: String? = null,
        detailOnly: Boolean = false,
    ): Boolean = mutex.withLock {
        val targetId = listing?.id ?: deleteId
        if (targetId == null || ownerUserId != userId || sessionGeneration != generation) {
            return@withLock false
        }
        val lastApplied = appliedMutationSeq[targetId] ?: 0L
        if (mutationSeq <= lastApplied) return@withLock false

        appliedMutationSeq[targetId] = mutationSeq
        commitCounter += 1L
        lastCommitSeqById[targetId] = commitCounter
        if (listing != null) {
            applyEntityUpdateLocked(targetId, listing, rawCreatedAtIso, userId, detailOnly)
        } else {
            applyEntityDeleteLocked(targetId, detailOnly)
        }
        publishLocked()
        true
    }

    private fun applyEntityUpdateLocked(
        targetId: String,
        listing: BookListing,
        rawCreatedAtIso: String?,
        userId: String,
        detailOnly: Boolean,
    ) {
        val previous = entitiesById[targetId]
        entitiesById[targetId] = listing
        deletedInSnapshot.remove(targetId)
        if (!rawCreatedAtIso.isNullOrBlank()) {
            rawCreatedAtById[targetId] = rawCreatedAtIso
        }
        if (!detailOnly) {
            querySlices.values.forEach { slice ->
                reconcileSliceOnSaveLocked(slice, targetId, previous, listing, userId)
            }
        }
    }

    private fun applyEntityDeleteLocked(targetId: String, detailOnly: Boolean) {
        entitiesById.remove(targetId)
        rawCreatedAtById.remove(targetId)
        deletedInSnapshot.add(targetId)
        if (!detailOnly) {
            querySlices.values.forEach { slice ->
                if (slice.ids.remove(targetId) && slice.hasMore) {
                    slice.lastSyncedAtMillis = 0L
                }
            }
        }
    }

    private fun reconcileSliceOnSaveLocked(
        slice: MutableQuerySlice,
        targetId: String,
        previous: BookListing?,
        updated: BookListing,
        userId: String,
    ) {
        val matchesNow = BookListingQueryBuilder.matchesQuery(updated, slice.query, userId)
        val inSlice = targetId in slice.ids
        if (!matchesNow) {
            if (inSlice) {
                slice.ids.remove(targetId)
                if (slice.hasMore) slice.lastSyncedAtMillis = 0L
            }
            return
        }
        val orderChanged = previous == null || sortKeyChanged(slice.query.sortOrder, previous, updated)
        if (!inSlice || orderChanged) {
            if (!slice.hasMore || inSlice || slice.query.sortOrder == BookListingsSortOrder.NEWEST) {
                slice.ids.add(targetId)
            }
            if (slice.hasMore && (slice.query.sortOrder != BookListingsSortOrder.NEWEST || !inSlice)) {
                slice.lastSyncedAtMillis = 0L
            }
        }
    }

    private fun sortKeyChanged(
        sortOrder: BookListingsSortOrder,
        previous: BookListing,
        updated: BookListing,
    ): Boolean = when (sortOrder) {
        BookListingsSortOrder.NEWEST -> previous.createdAt != updated.createdAt
        BookListingsSortOrder.PRICE_LOW, BookListingsSortOrder.PRICE_HIGH -> previous.priceVnd != updated.priceVnd
    }

    private fun getOrCreateSliceLocked(query: BookListingsQuery): MutableQuerySlice {
        querySlices[query]?.let { return it }
        if (querySlices.size >= MAX_QUERY_SLICES) {
            val eldestKey = querySlices.keys.firstOrNull()
            if (eldestKey != null) querySlices.remove(eldestKey)
        }
        return MutableQuerySlice(query).also { querySlices[query] = it }
    }

    private fun publishLocked() {
        val publishedSlices = querySlices.mapValues { (query, slice) ->
            val items = slice.ids.mapNotNull { entitiesById[it] }
                .sortedWith(BookListingQueryBuilder.comparatorFor(query.sortOrder))
            val cursor = if (!slice.hasMore) {
                null
            } else {
                slice.lastServerCursor ?: items.lastOrNull()?.let { tail ->
                    val createdAtIso = rawCreatedAtById[tail.id] ?: Instant.ofEpochMilli(tail.createdAt).toString()
                    BookKeysetCursor(createdAtIso = createdAtIso, id = tail.id)
                }
            }
            BookQuerySliceSnapshot(
                hasLoaded = slice.hasLoaded,
                items = items,
                pagination = BookListingsPaginationState(
                    hasMore = slice.hasMore,
                    isLoadingMore = slice.isLoadingMore,
                    loadMoreFailed = slice.loadMoreFailed,
                    lastSyncedAtMillis = slice.lastSyncedAtMillis,
                ),
                cursor = cursor,
                loadedServerRows = slice.loadedServerRows,
            )
        }
        snapshot.value = BookCacheSnapshot(
            ownerUserId = ownerUserId,
            sessionGeneration = sessionGeneration,
            slices = publishedSlices,
        )
    }

    internal companion object {
        const val DEFAULT_STALE_TTL_MS = 30_000L
    }
}
