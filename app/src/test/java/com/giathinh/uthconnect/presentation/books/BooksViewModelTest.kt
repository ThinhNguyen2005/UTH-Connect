package com.giathinh.uthconnect.presentation.books

import com.giathinh.uthconnect.data.network.NetworkMonitor
import com.giathinh.uthconnect.domain.model.BookCondition
import com.giathinh.uthconnect.domain.model.BookDealType
import com.giathinh.uthconnect.domain.model.BookListing
import com.giathinh.uthconnect.domain.model.BookListingStatus
import com.giathinh.uthconnect.domain.repository.BookListingRepository
import com.giathinh.uthconnect.domain.repository.BookListingsPaginationState
import com.giathinh.uthconnect.domain.repository.BookListingsQuery
import com.giathinh.uthconnect.domain.repository.BookListingsSortOrder
import com.giathinh.uthconnect.domain.repository.HttpStatusError
import com.giathinh.uthconnect.domain.usecase.BookListingUseCases
import com.giathinh.uthconnect.testing.MainDispatcherRule
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.net.UnknownHostException

class BooksViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun `refresh failure preserves filtered snapshot and retry replaces it once`() {
        val book = fixtureBook()
        val gate = CompletableDeferred<Unit>()
        var calls = 0
        val repository = object : FailingSaveRepository() {
            override fun observeListings() = flow {
                when (++calls) {
                    1 -> emit(listOf(book))

                    2 -> {
                        gate.await()
                        throw UnknownHostException("offline")
                    }

                    else -> emit(emptyList())
                }
            }
        }
        val model = BooksViewModel(BookListingUseCases(repository))
        model.onAction(BooksAction.Search("Kotlin"))
        model.onAction(BooksAction.Refresh)
        model.onAction(BooksAction.Refresh)
        assertTrue(model.uiState.value.isRefreshing)
        assertEquals(listOf(book), model.uiState.value.visibleListings)
        gate.complete(Unit)
        assertEquals(BooksFailure.LOAD_NETWORK, model.uiState.value.loadFailure)
        assertFalse(model.uiState.value.refreshSucceeded)
        assertEquals(listOf(book), model.uiState.value.listings)
        model.onAction(BooksAction.Retry)
        assertEquals(3, calls)
        assertEquals("Kotlin", model.uiState.value.query)
        assertTrue(model.uiState.value.hasSnapshot)
        assertTrue(model.uiState.value.listings.isEmpty())
        assertNull(model.uiState.value.loadFailure)
        assertTrue(model.uiState.value.refreshSucceeded)
        model.consumeRefreshSuccess()
        assertFalse(model.uiState.value.refreshSucceeded)
    }

    @Test
    fun `unauthorized response with cached UID reports expired session and clears snapshot`() {
        val book = fixtureBook()
        val repository = object : FailingSaveRepository() {
            override fun currentUserId() = "student-1"
            override fun observeListings() = flow {
                emit(listOf(book))
                throw httpStatus(401)
            }
        }

        val model = BooksViewModel(BookListingUseCases(repository))

        assertEquals("student-1", model.uiState.value.currentUserUid)
        assertEquals(BooksFailure.LOAD_UNAUTHENTICATED, model.uiState.value.loadFailure)
        assertFalse(model.uiState.value.hasSnapshot)
        assertTrue(model.uiState.value.listings.isEmpty())
    }

    @Test
    fun `forbidden response with valid UID reports permission failure and clears snapshot`() {
        val book = fixtureBook()
        val repository = object : FailingSaveRepository() {
            override fun currentUserId() = "student-1"
            override fun observeListings() = flow {
                emit(listOf(book))
                throw httpStatus(403)
            }
        }

        val model = BooksViewModel(BookListingUseCases(repository))

        assertEquals("student-1", model.uiState.value.currentUserUid)
        assertEquals(BooksFailure.LOAD_FORBIDDEN, model.uiState.value.loadFailure)
        assertFalse(model.uiState.value.hasSnapshot)
        assertTrue(model.uiState.value.listings.isEmpty())
    }

    @Test
    fun `pending save is submitted once and logout clears snapshot`() {
        val gate = CompletableDeferred<Unit>()
        val uid = MutableStateFlow<String?>("student-1")
        var saves = 0
        val book = fixtureBook()
        val repository = object : FailingSaveRepository() {
            override fun currentUserId() = uid.value
            override fun observeUserIds() = uid
            override fun observeListings() = flowOf(listOf(book))
            override suspend fun saveListing(listing: BookListing): Result<Unit> {
                saves++
                gate.await()
                return Result.success(Unit)
            }
        }
        val model = BooksViewModel(BookListingUseCases(repository))
        repeat(2) { model.onAction(BooksAction.Save(book)) }
        assertEquals(1, saves)
        assertTrue(model.uiState.value.isSaving)
        uid.value = null
        gate.complete(Unit)
        assertFalse(model.uiState.value.hasSnapshot)
        assertTrue(model.uiState.value.listings.isEmpty())
        assertNull(model.uiState.value.lastSavedId)
    }

    @Test
    fun `account switch discards old rows before next load finishes`() {
        val uid = MutableStateFlow<String?>("first")
        val gate = CompletableDeferred<Unit>()
        val repository = object : FailingSaveRepository() {
            override fun currentUserId() = uid.value
            override fun observeUserIds() = uid
            override fun observeListings() = flow {
                val owner = uid.value.orEmpty()
                if (owner == "second") gate.await()
                emit(listOf(fixtureBook().copy(ownerUid = owner)))
            }
        }
        val model = BooksViewModel(BookListingUseCases(repository))
        assertEquals("first", model.uiState.value.listings.single().ownerUid)
        uid.value = "second"
        assertTrue(model.uiState.value.isLoading)
        assertTrue(model.uiState.value.listings.isEmpty())
        gate.complete(Unit)
        assertEquals("second", model.uiState.value.listings.single().ownerUid)
    }

    @Test
    fun `identical refresh result is announced once and background updates are silent`() {
        val rows = MutableStateFlow(listOf(fixtureBook()))
        val repository = object : FailingSaveRepository() {
            override fun observeListings() = rows
        }
        val model = BooksViewModel(BookListingUseCases(repository))
        assertFalse(model.uiState.value.refreshSucceeded)
        model.onAction(BooksAction.Refresh)
        assertTrue(model.uiState.value.refreshSucceeded)
        model.consumeRefreshSuccess()
        rows.value = listOf(fixtureBook().copy(title = "New title"))
        assertFalse(model.uiState.value.refreshSucceeded)
    }

    private fun fixtureBook() = BookListing(
        id = "book-1", title = "Kotlin", subject = "IT", condition = BookCondition.GOOD,
        dealType = BookDealType.SALE, priceVnd = 1000, description = "", sellerName = "Student",
        contact = "student@example.edu",
    )

    @Test
    fun `failed save reports error and clears saving state`() {
        val viewModel = BooksViewModel(BookListingUseCases(FailingSaveRepository()))

        viewModel.onAction(
            BooksAction.Save(
                BookListing(
                    id = "book-1", title = "Kotlin", subject = "Programming", condition = BookCondition.GOOD,
                    dealType = BookDealType.SALE, priceVnd = 1000, description = "", sellerName = "Student",
                    contact = "student@example.edu",
                ),
            ),
        )

        assertFalse(viewModel.uiState.value.isSaving)
        assertEquals(BooksFailure.SAVE_FAILED, viewModel.uiState.value.saveFailure)
        assertEquals(BooksFailure.SAVE_FAILED, viewModel.uiState.value.failure)
    }

    @Test
    fun `load update does not clear save failure`() {
        val stream = MutableStateFlow<List<BookListing>>(emptyList())
        val repository = object : BookListingRepository {
            override fun currentUserId() = "student-1"
            override fun observeListings(): Flow<List<BookListing>> = stream
            override suspend fun saveListing(listing: BookListing) = Result.failure<Unit>(IllegalStateException("offline"))
            override suspend fun updateStatus(id: String, status: BookListingStatus) = Result.success(Unit)
            override suspend fun deleteListing(id: String) = Result.success(Unit)
            override fun refresh() = Unit
        }
        val viewModel = BooksViewModel(BookListingUseCases(repository))

        viewModel.onAction(
            BooksAction.Save(
                BookListing(
                    id = "book-1", title = "Kotlin", subject = "Programming", condition = BookCondition.GOOD,
                    dealType = BookDealType.SALE, priceVnd = 1000, description = "", sellerName = "Student",
                    contact = "student@example.edu",
                ),
            ),
        )

        assertEquals(BooksFailure.SAVE_FAILED, viewModel.uiState.value.saveFailure)

        // New snapshot from stream should update listings but NOT wipe out saveFailure
        val newListing = BookListing(
            id = "book-2", title = "Algorithms", subject = "CS", condition = BookCondition.NEW,
            dealType = BookDealType.EXCHANGE, priceVnd = null, description = "", sellerName = "Peer",
            contact = "0901234567",
        )
        stream.value = listOf(newListing)

        assertEquals(1, viewModel.uiState.value.listings.size)
        assertEquals(BooksFailure.SAVE_FAILED, viewModel.uiState.value.saveFailure)
    }

    @Test
    fun `setStatus updates status via dedicated call without resending full listing`() {
        var updatedId: String? = null
        var updatedStatus: BookListingStatus? = null

        val repository = object : BookListingRepository {
            override fun currentUserId() = "student-1"
            override fun observeListings(): Flow<List<BookListing>> = flowOf(emptyList())
            override suspend fun saveListing(listing: BookListing) = Result.success(Unit)
            override suspend fun updateStatus(id: String, status: BookListingStatus): Result<Unit> {
                updatedId = id
                updatedStatus = status
                return Result.success(Unit)
            }
            override suspend fun deleteListing(id: String) = Result.success(Unit)
            override fun refresh() = Unit
        }

        val viewModel = BooksViewModel(BookListingUseCases(repository))
        val sample = BookListing(
            id = "book-42", title = "Network", subject = "IT", condition = BookCondition.GOOD,
            dealType = BookDealType.SALE, priceVnd = 50000, description = "desc", sellerName = "Me",
            contact = "0912345678", status = BookListingStatus.AVAILABLE,
        )

        viewModel.onAction(BooksAction.SetStatus(sample, BookListingStatus.SOLD))

        assertEquals("book-42", updatedId)
        assertEquals(BookListingStatus.SOLD, updatedStatus)
        assertTrue(viewModel.uiState.value.mutatingIds.isEmpty())
        assertNull(viewModel.uiState.value.saveFailure)
    }

    @Test
    fun `DismissError clears saveFailure`() {
        val viewModel = BooksViewModel(BookListingUseCases(FailingSaveRepository()))

        viewModel.onAction(
            BooksAction.Save(
                BookListing(
                    id = "book-1", title = "Kotlin", subject = "Programming", condition = BookCondition.GOOD,
                    dealType = BookDealType.SALE, priceVnd = 1000, description = "", sellerName = "Student",
                    contact = "student@example.edu",
                ),
            ),
        )

        assertEquals(BooksFailure.SAVE_FAILED, viewModel.uiState.value.saveFailure)

        viewModel.onAction(BooksAction.DismissError)

        assertNull(viewModel.uiState.value.saveFailure)
    }

    @Test
    fun `failed setStatus reports UPDATE_STATUS_FAILED and clears mutating state`() {
        val repository = object : BookListingRepository {
            override fun currentUserId() = "student-1"
            override fun observeListings(): Flow<List<BookListing>> = flowOf(emptyList())
            override suspend fun saveListing(listing: BookListing) = Result.success(Unit)
            override suspend fun updateStatus(id: String, status: BookListingStatus) = Result.failure<Unit>(IllegalStateException("network error"))
            override suspend fun deleteListing(id: String) = Result.success(Unit)
            override fun refresh() = Unit
        }

        val viewModel = BooksViewModel(BookListingUseCases(repository))
        val sample = BookListing(
            id = "book-42", title = "Network", subject = "IT", condition = BookCondition.GOOD,
            dealType = BookDealType.SALE, priceVnd = 50000, description = "desc", sellerName = "Me",
            contact = "0912345678", status = BookListingStatus.AVAILABLE,
        )

        viewModel.onAction(BooksAction.SetStatus(sample, BookListingStatus.SOLD))

        assertEquals(BooksFailure.UPDATE_STATUS_FAILED, viewModel.uiState.value.saveFailure)
        assertTrue(viewModel.uiState.value.mutatingIds.isEmpty())
    }

    @Test
    fun `failed delete reports DELETE_FAILED and clears mutating state`() {
        val repository = object : BookListingRepository {
            override fun currentUserId() = "student-1"
            override fun observeListings(): Flow<List<BookListing>> = flowOf(emptyList())
            override suspend fun saveListing(listing: BookListing) = Result.success(Unit)
            override suspend fun updateStatus(id: String, status: BookListingStatus) = Result.success(Unit)
            override suspend fun deleteListing(id: String) = Result.failure<Unit>(IllegalStateException("network error"))
            override fun refresh() = Unit
        }

        val viewModel = BooksViewModel(BookListingUseCases(repository))

        viewModel.onAction(BooksAction.Delete("book-99"))

        assertEquals(BooksFailure.DELETE_FAILED, viewModel.uiState.value.saveFailure)
        assertTrue(viewModel.uiState.value.mutatingIds.isEmpty())
    }

    @Test
    fun `setOnlyMine and resetFilters update filter state`() {
        val viewModel = BooksViewModel(BookListingUseCases(FailingSaveRepository()))

        viewModel.onAction(BooksAction.SetOnlyMine(true))
        viewModel.onAction(BooksAction.SetCondition(BookCondition.NEW))
        assertTrue(viewModel.uiState.value.onlyMine)
        assertEquals(1, viewModel.uiState.value.activeFilterCount)

        viewModel.onAction(BooksAction.ResetFilters)
        assertFalse(viewModel.uiState.value.onlyMine)
        assertEquals(0, viewModel.uiState.value.activeFilterCount)
    }

    @Test
    fun `loadMore deduplicates rapid clicks and preserves cached snapshot on failure`() {
        val gate = CompletableDeferred<Unit>()
        var loadMoreCalls = 0
        val book = fixtureBook()
        val pagination = MutableStateFlow(BookListingsPaginationState(hasMore = true))
        val repository = object : FailingSaveRepository() {
            override fun observeListings() = flowOf(listOf(book))
            override fun observePaginationState() = pagination
            override suspend fun loadNextPage(): Result<Unit> {
                loadMoreCalls++
                gate.await()
                pagination.value = BookListingsPaginationState(
                    hasMore = true,
                    isLoadingMore = false,
                    loadMoreFailed = true,
                )
                return Result.failure(UnknownHostException("offline"))
            }
        }
        val model = BooksViewModel(BookListingUseCases(repository))

        repeat(3) { model.onAction(BooksAction.LoadMore) }
        assertEquals(1, loadMoreCalls)
        assertTrue(model.uiState.value.isLoadingMore)

        gate.complete(Unit)
        assertFalse(model.uiState.value.isLoadingMore)
        assertTrue(model.uiState.value.loadMoreFailed)
        assertEquals(listOf(book), model.uiState.value.listings)
    }

    @Test
    fun `visibleListings applies deterministic id tie-breaker when createdAt or priceVnd matches`() {
        val state = BooksUiState(
            isLoading = false,
            listings = listOf(
                fixtureBook().copy(id = "book-b", priceVnd = 50_000, createdAt = 100L),
                fixtureBook().copy(id = "book-a", priceVnd = 50_000, createdAt = 100L),
            ),
            sort = BooksSort.PRICE_LOW,
        )
        assertEquals(listOf("book-a", "book-b"), state.visibleListings.map { it.id })
    }

    @Test
    fun `resumed action respects 30s staleness TTL and performs silent refresh only when stale`() {
        var now = 1_000L
        var observeCalls = 0
        var refreshCalls = 0
        val book = fixtureBook()
        val pagination = MutableStateFlow(BookListingsPaginationState())
        val repository = object : FailingSaveRepository() {
            override fun observePaginationState(): Flow<BookListingsPaginationState> = pagination
            override fun observeListings() = flow {
                observeCalls++
                pagination.value = BookListingsPaginationState(lastSyncedAtMillis = now)
                emit(listOf(book.copy(title = "Sync $observeCalls")))
            }
            override fun refresh() {
                refreshCalls++
            }
        }
        val online = MutableStateFlow(true)
        val model = BooksViewModel(
            listings = BookListingUseCases(repository),
            networkMonitor = object : NetworkMonitor {
                override val isOnline = online
            },
            clockMillis = { now },
        )

        assertEquals(1, observeCalls)
        assertEquals(0, refreshCalls)

        // Warm fresh cache within 30s stays fresh on both first and subsequent ON_RESUME
        model.onAction(BooksAction.Resumed)
        now = 25_000L
        model.onAction(BooksAction.Resumed)
        assertEquals(1, observeCalls)
        assertEquals(0, refreshCalls)

        // Elapsed >= 30s triggers silent background refresh (no refreshSucceeded toast)
        now = 32_000L
        model.onAction(BooksAction.Resumed)
        assertEquals(2, observeCalls)
        assertEquals(1, refreshCalls)
        assertEquals("Sync 2", model.uiState.value.listings.first().title)
        assertFalse(model.uiState.value.refreshSucceeded)
    }

    @Test
    fun `first resume refreshes immediately when new ViewModel mounts over stale warm cache`() {
        var now = 40_000L
        var observeCalls = 0
        var refreshCalls = 0
        val book = fixtureBook()
        val pagination = MutableStateFlow(BookListingsPaginationState(lastSyncedAtMillis = 5_000L))
        val repository = object : FailingSaveRepository() {
            override fun observePaginationState(): Flow<BookListingsPaginationState> = pagination
            override fun observeListings() = flow {
                observeCalls++
                if (observeCalls > 1) {
                    pagination.value = BookListingsPaginationState(lastSyncedAtMillis = now)
                }
                emit(listOf(book.copy(title = "Warm $observeCalls")))
            }
            override fun refresh() {
                refreshCalls++
            }
        }
        val model = BooksViewModel(
            listings = BookListingUseCases(repository),
            networkMonitor = object : NetworkMonitor {
                override val isOnline = MutableStateFlow(true)
            },
            clockMillis = { now },
        )

        assertEquals(1, observeCalls)
        model.onAction(BooksAction.Resumed)
        assertEquals(2, observeCalls)
        assertEquals(1, refreshCalls)
        assertEquals("Warm 2", model.uiState.value.listings.first().title)
    }

    @Test
    fun `local cache emit without server sync does not advance lastSyncedAtMillis`() {
        var now = 1_000L
        var observeCalls = 0
        val cacheStream = MutableStateFlow(listOf(fixtureBook().copy(title = "Cached 1")))
        val pagination = MutableStateFlow(BookListingsPaginationState(lastSyncedAtMillis = 1_000L))
        val repository = object : FailingSaveRepository() {
            override fun observePaginationState(): Flow<BookListingsPaginationState> = pagination
            override fun observeListings() = flow {
                observeCalls++
                cacheStream.collect { emit(it) }
            }
        }
        val model = BooksViewModel(
            listings = BookListingUseCases(repository),
            networkMonitor = object : NetworkMonitor {
                override val isOnline = MutableStateFlow(true)
            },
            clockMillis = { now },
        )

        now = 40_000L
        cacheStream.value = listOf(fixtureBook().copy(title = "Local Patch"))
        model.onAction(BooksAction.Resumed)
        assertEquals(2, observeCalls)
    }

    @Test
    fun `open deep link resolves page 2 listing via getById and ignores sold listing`() {
        val page1 = fixtureBook().copy(id = "book-1", title = "Trang 1")
        val page2Available = fixtureBook().copy(
            id = "book-p2",
            title = "Trang 2",
            status = BookListingStatus.AVAILABLE,
        )
        val page2Sold = fixtureBook().copy(
            id = "book-sold",
            title = "Đã bán",
            status = BookListingStatus.SOLD,
        )
        val repository = object : FailingSaveRepository() {
            override fun observeListings() = flowOf(listOf(page1))
            override suspend fun getListingById(id: String): Result<BookListing?> = when (id) {
                "book-p2" -> Result.success(page2Available)
                "book-sold" -> Result.success(page2Sold)
                else -> Result.success(null)
            }
        }
        val model = BooksViewModel(
            listings = BookListingUseCases(repository),
            networkMonitor = object : NetworkMonitor {
                override val isOnline = MutableStateFlow(true)
            },
            clockMillis = { 1_000L },
        )

        model.onAction(BooksAction.OpenDeepLink("book-p2"))
        assertEquals(page2Available, model.uiState.value.deepLinkDetail)

        model.onAction(BooksAction.ClearDeepLink)
        assertNull(model.uiState.value.deepLinkDetail)

        model.onAction(BooksAction.OpenDeepLink("book-sold"))
        assertNull(model.uiState.value.deepLinkDetail)
    }

    @Test
    fun `discrete sort and filter actions pass updated BookListingsQuery to repository`() {
        val queries = mutableListOf<BookListingsQuery>()
        val repository = object : FailingSaveRepository() {
            override fun observeListings(query: BookListingsQuery): Flow<List<BookListing>> {
                queries += query
                return flowOf(emptyList())
            }
        }
        val model = BooksViewModel(
            listings = BookListingUseCases(repository),
            networkMonitor = object : NetworkMonitor {
                override val isOnline = MutableStateFlow(true)
            },
            clockMillis = { 1_000L },
        )

        model.onAction(BooksAction.SetSort(BooksSort.PRICE_LOW))
        model.onAction(BooksAction.SetFilter(BooksFilter.SALE))
        assertEquals(3, queries.size)
        assertEquals(BookListingsSortOrder.PRICE_LOW, queries[1].sortOrder)
        assertEquals(BookDealType.SALE, queries[2].dealType)
    }

    @Test
    fun `paginated slice invalidation triggers silent background refresh`() {
        var observeCalls = 0
        var refreshCalls = 0
        val book = fixtureBook()
        val pagination = MutableStateFlow(BookListingsPaginationState(hasMore = true, lastSyncedAtMillis = 1_000L))
        val repository = object : FailingSaveRepository() {
            override fun observePaginationState(query: BookListingsQuery) = pagination
            override fun observeListings(query: BookListingsQuery) = flow {
                observeCalls++
                if (observeCalls > 1) {
                    pagination.value = BookListingsPaginationState(hasMore = true, lastSyncedAtMillis = 2_000L)
                }
                emit(listOf(book.copy(title = "Sync $observeCalls")))
            }
            override fun refresh() {
                refreshCalls++
            }
        }
        val model = BooksViewModel(
            listings = BookListingUseCases(repository),
            networkMonitor = object : NetworkMonitor {
                override val isOnline = MutableStateFlow(true)
            },
            clockMillis = { 1_000L },
        )

        assertEquals(1, observeCalls)
        // Cross-page mutation invalidates paginated slice (lastSyncedAtMillis -> 0L)
        pagination.value = BookListingsPaginationState(hasMore = true, lastSyncedAtMillis = 0L)
        assertEquals(2, observeCalls)
        assertEquals(1, refreshCalls)
        assertFalse(model.uiState.value.refreshSucceeded)
    }

    @Test
    fun `network recovery triggers silent refresh while preserving cached listings`() {
        var observeCalls = 0
        var refreshCalls = 0
        val book = fixtureBook()
        val repository = object : FailingSaveRepository() {
            override fun observeListings() = flow {
                observeCalls++
                emit(listOf(book.copy(title = "Net $observeCalls")))
            }
            override fun refresh() {
                refreshCalls++
            }
        }
        val online = MutableStateFlow(true)
        val model = BooksViewModel(
            listings = BookListingUseCases(repository),
            networkMonitor = object : NetworkMonitor {
                override val isOnline = online
            },
            clockMillis = { 1_000L },
        )
        assertEquals(1, observeCalls)

        online.value = false
        assertEquals(listOf("Net 1"), model.uiState.value.listings.map { it.title })

        online.value = true
        assertEquals(2, observeCalls)
        assertEquals(1, refreshCalls)
        assertEquals("Net 2", model.uiState.value.listings.first().title)
        assertFalse(model.uiState.value.refreshSucceeded)
    }

    private open class FailingSaveRepository : BookListingRepository {
        override fun currentUserId(): String? = "student-1"
        override fun observeListings(): Flow<List<BookListing>> = flowOf(emptyList())
        override suspend fun saveListing(listing: BookListing) = Result.failure<Unit>(IllegalStateException("offline"))
        override suspend fun updateStatus(id: String, status: BookListingStatus) = Result.success(Unit)
        override suspend fun deleteListing(id: String) = Result.success(Unit)
        override fun refresh() = Unit
    }
}

private fun httpStatus(statusCode: Int) = object : RuntimeException("status $statusCode"), HttpStatusError {
    override val status = statusCode
    override val errorCode = "test"
}
