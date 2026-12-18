package com.giathinh.uthconnect.data.repository

import com.giathinh.uthconnect.domain.model.BookListing
import com.giathinh.uthconnect.domain.repository.BookListingsPaginationState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.util.concurrent.atomic.AtomicLong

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

internal data class BookCacheSnapshot(
    val ownerUserId: String? = null,
    val sessionGeneration: Long = 0L,
    val hasLoaded: Boolean = false,
    val items: List<BookListing> = emptyList(),
    val pagination: BookListingsPaginationState = BookListingsPaginationState(),
)

/**
 * Thread-safe, session-scoped in-memory entity store and single-flight request deduplicator
 * for Book Marketplace listings.
 */
internal class BookListingCacheStore {
    private val mutex = Mutex()
    private val requestGate = Mutex()
    private val mutationCounter = AtomicLong(0L)

    private var ownerUserId: String? = null
    private var sessionGeneration: Long = 0L
    private var snapshotEpoch: Long = 0L
    private var commitCounter: Long = 0L
    private var lastServerCursor: BookKeysetCursor? = null
    private val entities = LinkedHashMap<String, BookListing>()
    private val rawCreatedAtById = LinkedHashMap<String, String>()
    private val appliedMutationSeq = HashMap<String, Long>()
    private val lastCommitSeqById = HashMap<String, Long>()
    private val deletedInSnapshot = HashSet<String>()
    private var hasLoaded = false
    private var hasMore = false
    private var isLoadingMore = false
    private var loadMoreFailed = false
    private var inFlightFirstPage: InFlightPageFetch? = null
    private var inFlightNextPage: InFlightPageFetch? = null

    private val snapshot = MutableStateFlow(BookCacheSnapshot())
    val snapshots: Flow<BookCacheSnapshot> = snapshot.asStateFlow()

    private class InFlightPageFetch(
        val generation: Long,
        val userId: String,
        val deferred: CompletableDeferred<Result<Unit>> = CompletableDeferred(),
    )

    suspend fun ensureSession(userId: String?): Long = mutex.withLock {
        if (ownerUserId != userId) {
            ownerUserId = userId
            sessionGeneration += 1L
            snapshotEpoch += 1L
            lastServerCursor = null
            entities.clear()
            rawCreatedAtById.clear()
            appliedMutationSeq.clear()
            lastCommitSeqById.clear()
            deletedInSnapshot.clear()
            hasLoaded = false
            hasMore = false
            isLoadingMore = false
            loadMoreFailed = false
            publishLocked()
        }
        sessionGeneration
    }

    suspend fun clearSession() = mutex.withLock {
        ownerUserId = null
        sessionGeneration += 1L
        snapshotEpoch += 1L
        lastServerCursor = null
        entities.clear()
        rawCreatedAtById.clear()
        appliedMutationSeq.clear()
        lastCommitSeqById.clear()
        deletedInSnapshot.clear()
        hasLoaded = false
        hasMore = false
        isLoadingMore = false
        loadMoreFailed = false
        publishLocked()
    }

    suspend fun stateFor(userId: String): Pair<Boolean, BookKeysetCursor?> = mutex.withLock {
        if (ownerUserId != userId) return@withLock false to null
        val cursor = if (!hasMore) {
            null
        } else {
            lastServerCursor ?: snapshot.value.items.lastOrNull()?.let { tail ->
                val createdAtIso = rawCreatedAtById[tail.id] ?: Instant.ofEpochMilli(tail.createdAt).toString()
                BookKeysetCursor(createdAtIso = createdAtIso, id = tail.id)
            }
        }
        hasLoaded to cursor
    }

    suspend fun getCached(userId: String, listingId: String): BookListing? = mutex.withLock {
        if (ownerUserId == userId) entities[listingId] else null
    }

    fun allocateMutationSeq(): Long = mutationCounter.incrementAndGet()

    suspend fun singleFlightPage(
        generation: Long,
        userId: String,
        isFirstPage: Boolean,
        block: suspend (BookFetchFence) -> Result<Unit>,
    ): Result<Unit> {
        val (flight, isOwner) = requestGate.withLock {
            val existing = if (isFirstPage) inFlightFirstPage else inFlightNextPage
            if (existing != null && existing.generation == generation && existing.userId == userId) {
                existing to false
            } else {
                val created = InFlightPageFetch(generation, userId)
                if (isFirstPage) inFlightFirstPage = created else inFlightNextPage = created
                created to true
            }
        }
        if (!isOwner) return flight.deferred.await()

        val fence = mutex.withLock {
            val valid = ownerUserId == userId && sessionGeneration == generation
            BookFetchFence(
                generation = if (valid) sessionGeneration else -1L,
                snapshotEpoch = snapshotEpoch,
                baselineCommitSeq = commitCounter,
            )
        }
        val result = block(fence)
        requestGate.withLock {
            if (isFirstPage && inFlightFirstPage === flight) inFlightFirstPage = null
            if (!isFirstPage && inFlightNextPage === flight) inFlightNextPage = null
        }
        flight.deferred.complete(result)
        return result
    }

    suspend fun applyPage(
        fence: BookFetchFence,
        userId: String,
        rows: List<CachedBookPageItem>,
        nextHasMore: Boolean,
        replace: Boolean,
    ): Boolean = mutex.withLock {
        if (ownerUserId != userId || sessionGeneration != fence.generation) return@withLock false
        if (!replace && snapshotEpoch != fence.snapshotEpoch) return@withLock false
        if (replace) {
            snapshotEpoch += 1L
            val preservedEntities = entities.filterKeys {
                (lastCommitSeqById[it] ?: 0L) > fence.baselineCommitSeq
            }
            val preservedCreatedAt = rawCreatedAtById.filterKeys { it in preservedEntities }
            entities.clear()
            entities.putAll(preservedEntities)
            rawCreatedAtById.clear()
            rawCreatedAtById.putAll(preservedCreatedAt)
            deletedInSnapshot.retainAll { (lastCommitSeqById[it] ?: 0L) > fence.baselineCommitSeq }
            lastServerCursor = null
            hasLoaded = true
        }
        for (item in rows) {
            val id = item.listing.id
            val committedAfterFetch = (lastCommitSeqById[id] ?: 0L) > fence.baselineCommitSeq
            val protectedLocally = committedAfterFetch && (id in deletedInSnapshot || id in entities)
            if (!protectedLocally) {
                entities[id] = item.listing
                rawCreatedAtById[id] = item.rawCreatedAtIso
            }
        }
        rows.lastOrNull()?.let { tail ->
            val createdAtIso = tail.rawCreatedAtIso.ifBlank { Instant.ofEpochMilli(tail.listing.createdAt).toString() }
            lastServerCursor = BookKeysetCursor(createdAtIso = createdAtIso, id = tail.listing.id)
        }
        hasMore = nextHasMore
        isLoadingMore = false
        loadMoreFailed = false
        publishLocked()
        true
    }

    suspend fun setLoadingMore(
        generation: Long,
        userId: String,
        loading: Boolean,
        failed: Boolean,
    ) = mutex.withLock {
        if (ownerUserId != userId || sessionGeneration != generation) return@withLock
        isLoadingMore = loading
        loadMoreFailed = failed
        publishLocked()
    }

    suspend fun reconcileMutation(
        generation: Long,
        userId: String,
        mutationSeq: Long,
        listing: BookListing? = null,
        deleteId: String? = null,
        rawCreatedAtIso: String? = null,
    ): Boolean = mutex.withLock {
        val targetId = listing?.id ?: deleteId ?: return@withLock false
        if (ownerUserId != userId || sessionGeneration != generation) return@withLock false
        val lastApplied = appliedMutationSeq[targetId] ?: 0L
        if (mutationSeq <= lastApplied) return@withLock false

        appliedMutationSeq[targetId] = mutationSeq
        commitCounter += 1L
        lastCommitSeqById[targetId] = commitCounter
        if (listing != null) {
            entities[targetId] = listing
            deletedInSnapshot.remove(targetId)
            if (!rawCreatedAtIso.isNullOrBlank()) {
                rawCreatedAtById[targetId] = rawCreatedAtIso
            }
            hasLoaded = true
        } else {
            entities.remove(targetId)
            rawCreatedAtById.remove(targetId)
            deletedInSnapshot.add(targetId)
        }
        publishLocked()
        true
    }

    private fun publishLocked() {
        val sorted = entities.values.sortedWith(LISTING_ORDER)
        snapshot.value = BookCacheSnapshot(
            ownerUserId = ownerUserId,
            sessionGeneration = sessionGeneration,
            hasLoaded = hasLoaded,
            items = sorted,
            pagination = BookListingsPaginationState(
                hasMore = hasMore,
                isLoadingMore = isLoadingMore,
                loadMoreFailed = loadMoreFailed,
            ),
        )
    }

    private companion object {
        val LISTING_ORDER: Comparator<BookListing> =
            compareByDescending<BookListing> { it.createdAt }.thenBy { it.id }
    }
}
