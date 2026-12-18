package com.giathinh.uthconnect.data.repository

import com.giathinh.uthconnect.domain.analytics.NoopAnalyticsTracker
import com.giathinh.uthconnect.domain.model.BookCondition
import com.giathinh.uthconnect.domain.model.BookDealType
import com.giathinh.uthconnect.domain.model.BookListing
import com.giathinh.uthconnect.domain.model.BookListingStatus
import com.giathinh.uthconnect.domain.repository.BookListingsPaginationState
import com.giathinh.uthconnect.domain.repository.BookListingsQuery
import com.giathinh.uthconnect.domain.repository.BookListingsSortOrder
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger

class SupabaseBookListingCacheTest {

    @Test
    fun `cached edit updates only target id via PATCH return representation with zero extra GETs`() = runTest {
        val requests = CopyOnWriteArrayList<String>()
        val client = authenticatedClient(USER_A) { request ->
            requests.add("${request.method} ${request.path}")
            when {
                request.method == "GET" && request.path.startsWith("/rest/v1/book_listings") -> {
                    RawHttpResponse(
                        200,
                        """[
                            ${rowJson(LISTING_1, USER_A, "Cấu trúc dữ liệu", 45_000, "2026-12-18T10:00:00Z")},
                            ${rowJson(LISTING_2, USER_A, "Giải tích 1", 30_000, "2026-12-18T09:00:00Z")}
                        ]""",
                    )
                }

                request.method == "PATCH" && request.path.startsWith("/rest/v1/book_listings") -> {
                    RawHttpResponse(
                        200,
                        """[
                            ${rowJson(
                            LISTING_1,
                            USER_A,
                            "Cấu trúc dữ liệu (Bản mới)",
                            45_000,
                            "2026-12-18T10:00:00Z",
                            "2026-12-18T11:00:00Z",
                        )}
                        ]""",
                    )
                }

                else -> RawHttpResponse(404, "{}")
            }
        }
        val repo = createRepo(client)

        val initial = repo.observeListings().first()
        assertEquals(2, initial.size)
        requests.clear()

        val saveResult = repo.saveListing(initial.first().copy(title = "Cấu trúc dữ liệu (Bản mới)"))
        assertTrue(saveResult.isSuccess)
        val afterSave = repo.observeListings().first()

        assertEquals(listOf("PATCH /rest/v1/book_listings?id=eq.$LISTING_1"), requests.toList())
        assertEquals("Cấu trúc dữ liệu (Bản mới)", afterSave.first { it.id == LISTING_1 }.title)
        assertEquals("Giải tích 1", afterSave.first { it.id == LISTING_2 }.title)
    }

    @Test
    fun `status update and delete without photo update cache with zero follow-up GETs`() = runTest {
        val requests = CopyOnWriteArrayList<String>()
        val client = authenticatedClient(USER_A) { request ->
            requests.add("${request.method} ${request.path}")
            when {
                request.method == "GET" -> RawHttpResponse(
                    200,
                    """[
                        ${rowJson(LISTING_1, USER_A, "Book 1", 50_000, "2026-12-18T10:00:00Z")},
                        ${rowJson(LISTING_2, USER_A, "Book 2", 60_000, "2026-12-18T09:00:00Z")}
                    ]""",
                )

                request.method == "PATCH" -> RawHttpResponse(
                    200,
                    """[${rowJson(LISTING_1, USER_A, "Book 1", 50_000, "2026-12-18T10:00:00Z", status = "SOLD")}]""",
                )

                request.method == "DELETE" -> RawHttpResponse(200, "[]")

                else -> RawHttpResponse(404, "{}")
            }
        }
        val repo = createRepo(client)

        repo.observeListings().first()
        requests.clear()

        assertTrue(repo.updateStatus(LISTING_1, BookListingStatus.SOLD).isSuccess)
        assertEquals(BookListingStatus.SOLD, repo.observeListings().first().first { it.id == LISTING_1 }.status)
        assertEquals(1, requests.size)
        assertTrue(requests.none { it.startsWith("GET") })

        requests.clear()
        assertTrue(repo.deleteListing(LISTING_1).isSuccess)
        val remaining = repo.observeListings().first()
        assertEquals(listOf(LISTING_2), remaining.map { it.id })
        assertEquals(1, requests.size)
        assertTrue(requests.none { it.startsWith("GET") })
    }

    @Test
    fun `keyset pagination keeps tie-break order and deduplicates concurrent loadMore with delete`() = runTest {
        val requests = CopyOnWriteArrayList<String>()
        val page1Rows = (1..26).map { index ->
            val id = "00000000-0000-0000-0000-${index.toString().padStart(12, '0')}"
            rowJson(id, USER_A, "Book $index", 40_000L + index, "2026-12-18T10:00:00Z")
        }
        val page2Rows = (26..30).map { index ->
            val id = "00000000-0000-0000-0000-${index.toString().padStart(12, '0')}"
            rowJson(id, USER_A, "Book $index", 40_000L + index, "2026-12-18T10:00:00Z")
        }
        val page2Gate = CompletableDeferred<Unit>()
        val page2Started = CompletableDeferred<Unit>()

        val client = authenticatedClient(USER_A) { request ->
            requests.add("${request.method} ${request.path}")
            when {
                request.method == "GET" && request.path.contains("or=(") -> {
                    page2Started.complete(Unit)
                    page2Gate.await()
                    RawHttpResponse(200, "[${page2Rows.joinToString(",")}]")
                }

                request.method == "GET" -> RawHttpResponse(200, "[${page1Rows.joinToString(",")}]")

                request.method == "DELETE" -> RawHttpResponse(200, "[]")

                else -> RawHttpResponse(404, "{}")
            }
        }
        val repo = createRepo(client)

        val firstPage = repo.observeListings().first()
        assertEquals(25, firstPage.size)
        val page1State = repo.observePaginationState().first()
        assertEquals(BookListingsPaginationState(hasMore = true), page1State.copy(lastSyncedAtMillis = 0L))
        assertTrue(page1State.lastSyncedAtMillis > 0L)

        val loadMoreJob1 = async { repo.loadNextPage() }
        page2Started.await()
        val loadMoreJob2 = async { repo.loadNextPage() }
        val deletedId = "00000000-0000-0000-0000-000000000005"
        assertTrue(repo.deleteListing(deletedId).isSuccess)
        page2Gate.complete(Unit)

        assertTrue(loadMoreJob1.await().isSuccess)
        assertTrue(loadMoreJob2.await().isSuccess)

        val merged = repo.observeListings().first()
        assertEquals(29, merged.size)
        assertEquals(29, merged.map { it.id }.distinct().size)
        assertFalse(merged.any { it.id == deletedId })
        assertFalse(repo.observePaginationState().first().hasMore)
        assertEquals(2, requests.count { it.startsWith("GET ") })
    }

    @Test
    fun `out-of-order mutations do not overwrite newer state`() = runTest {
        val patch1Gate = CompletableDeferred<Unit>()
        val patch1Started = CompletableDeferred<Unit>()
        val client = authenticatedClient(USER_A) { request ->
            when {
                request.method == "GET" -> RawHttpResponse(
                    200,
                    """[${rowJson(LISTING_1, USER_A, "Initial", 50_000, "2026-12-18T10:00:00Z")}]""",
                )

                request.method == "PATCH" &&
                    request.body?.get("title")?.toString()?.contains("First") == true -> {
                    patch1Started.complete(Unit)
                    patch1Gate.await()
                    val firstRow = rowJson(LISTING_1, USER_A, "First", 50_000, "2026-12-18T10:00:00Z")
                    RawHttpResponse(200, "[$firstRow]")
                }

                request.method == "PATCH" -> {
                    val secondRow = rowJson(LISTING_1, USER_A, "Second", 75_000, "2026-12-18T10:00:00Z")
                    RawHttpResponse(200, "[$secondRow]")
                }

                else -> RawHttpResponse(404, "{}")
            }
        }
        val repo = createRepo(client)
        val initial = repo.observeListings().first().single()

        val firstJob = async { repo.saveListing(initial.copy(title = "First")) }
        patch1Started.await()
        val secondJob = async { repo.saveListing(initial.copy(title = "Second", priceVnd = 75_000L)) }
        secondJob.await()
        patch1Gate.complete(Unit)
        firstJob.await()

        val finalItem = repo.observeListings().first().single()
        assertEquals("Second", finalItem.title)
        assertEquals(75_000L, finalItem.priceVnd)
    }

    @Test
    fun `account switch and late response from previous session cannot pollute new account cache`() = runTest {
        val accountAGate = CompletableDeferred<Unit>()
        val accountAGetStarted = CompletableDeferred<Unit>()
        var failWithForbidden = false

        lateinit var client: SupabaseRestClient
        client = SupabaseRestClient(clockMillis = { 1_000L }) { request ->
            when {
                failWithForbidden -> RawHttpResponse(403, """{"message":"Revoked"}""")

                request.bearer == "token-a" && request.method == "GET" -> {
                    accountAGetStarted.complete(Unit)
                    accountAGate.await()
                    val rowA = rowJson(LISTING_1, USER_A, "Secret A Book", 40_000, "2026-12-18T10:00:00Z")
                    RawHttpResponse(200, "[$rowA]")
                }

                request.bearer == "token-b" && request.method == "GET" -> {
                    val rowB = rowJson(LISTING_2, USER_B, "Book B", 65_000, "2026-12-18T10:00:00Z")
                    RawHttpResponse(200, "[$rowB]")
                }

                else -> RawHttpResponse(404, "{}")
            }
        }.apply {
            attachSession(USER_A, "token-a", "refresh-a", 3600L)
        }
        val repo = createRepo(client)

        val accountALoad = launch {
            runCatching { repo.observeListings().first() }
        }
        accountAGetStarted.await()

        client.attachSession(USER_B, "token-b", "refresh-b", 3600L)
        repo.clearCache()
        accountAGate.complete(Unit)
        accountALoad.join()

        val visibleForB = repo.observeListings().first()
        assertEquals(listOf(LISTING_2), visibleForB.map { it.id })
        assertFalse(visibleForB.any { it.id == LISTING_1 })

        // Permission revocation (403) during refresh clears snapshot
        failWithForbidden = true
        repo.refresh()
        val revokedError = runCatching { repo.observeListings().first() }.exceptionOrNull()
        assertTrue(revokedError is SupabaseHttpException)
        failWithForbidden = false
        // Wait until next fetch: cache must have been cleared by 403
        val reloaded = repo.observeListings().first()
        assertEquals(listOf(LISTING_2), reloaded.map { it.id })
    }

    @Test
    fun `refresh IO failure preserves cached listings and concurrent cold loads deduplicate`() = runTest {
        val getCount = AtomicInteger(0)
        val releaseFirst = CompletableDeferred<Unit>()
        var failNetwork = false

        val client = authenticatedClient(USER_A) { request ->
            if (request.method == "GET") {
                if (failNetwork) throw IOException("No network")
                val call = getCount.incrementAndGet()
                if (call == 1) releaseFirst.await()
                val cachedRow = rowJson(LISTING_1, USER_A, "Offline Cached", 55_000, "2026-12-18T10:00:00Z")
                RawHttpResponse(200, "[$cachedRow]")
            } else {
                RawHttpResponse(404, "{}")
            }
        }
        val repo = createRepo(client)

        val cold1 = async { repo.observeListings().first() }
        val cold2 = async { repo.observeListings().first() }
        releaseFirst.complete(Unit)
        val results = awaitAll(cold1, cold2)
        assertEquals(1, getCount.get())
        assertEquals(results[0], results[1])

        // Refresh fails with IOException -> cached items remain available on next cache observation
        failNetwork = true
        repo.refresh()
        val failure = runCatching { repo.observeListings().first() }.exceptionOrNull()
        assertTrue(failure is IOException)
        assertEquals(listOf(LISTING_1), repo.observeListings().first().map { it.id })
    }

    @Test
    fun `stale refresh response does not overwrite newer edit create or delete`() = runTest {
        val refreshStarted = CompletableDeferred<Unit>()
        val releaseRefresh = CompletableDeferred<Unit>()
        val getCall = AtomicInteger(0)

        val staleRow1 = rowJson(LISTING_1, USER_A, "Title V1", 40_000, "2026-12-18T10:00:00Z")
        val staleRow2 = rowJson(LISTING_2, USER_A, "Delete Me", 60_000, "2026-12-18T09:00:00Z")
        val editedRow1 = rowJson(LISTING_1, USER_A, "Title V2", 42_000, "2026-12-18T10:00:00Z")
        val createdRow3 = rowJson(
            "33333333-3333-4333-8333-333333333333",
            USER_A,
            "Created Offline-Safe",
            80_000,
            "2026-12-18T11:00:00Z",
        )

        val client = authenticatedClient(USER_A) { request ->
            when {
                request.method == "GET" && request.path.contains("owner_user_id,image_path") ->
                    RawHttpResponse(200, "[]")

                request.method == "GET" && getCall.incrementAndGet() == 1 ->
                    RawHttpResponse(200, "[$staleRow1,$staleRow2]")

                request.method == "GET" -> {
                    refreshStarted.complete(Unit)
                    releaseRefresh.await()
                    RawHttpResponse(200, "[$staleRow1,$staleRow2]")
                }

                request.method == "PATCH" -> RawHttpResponse(200, "[$editedRow1]")

                request.method == "POST" -> RawHttpResponse(201, "[$createdRow3]")

                request.method == "DELETE" -> RawHttpResponse(204, "")

                else -> RawHttpResponse(404, "{}")
            }
        }
        val repo = createRepo(client)

        assertEquals(listOf(LISTING_1, LISTING_2), repo.observeListings().first().map { it.id })

        repo.refresh()
        val refreshJob = async { repo.observeListings().first() }
        refreshStarted.await()

        val initial1 = repo.observeListings().first().first { it.id == LISTING_1 }
        assertTrue(repo.saveListing(initial1.copy(title = "Title V2", priceVnd = 42_000)).isSuccess)
        assertTrue(repo.saveListing(sampleNewListing("33333333-3333-4333-8333-333333333333")).isSuccess)
        assertTrue(repo.deleteListing(LISTING_2).isSuccess)

        releaseRefresh.complete(Unit)
        refreshJob.await()

        val items = repo.observeListings().first()
        assertEquals(listOf("33333333-3333-4333-8333-333333333333", LISTING_1), items.map { it.id })
        assertEquals("Title V2", items.first { it.id == LISTING_1 }.title)
    }

    private fun sampleNewListing(id: String) = BookListing(
        id = id,
        ownerUid = USER_A,
        title = "Created Offline-Safe",
        subject = "CNTT",
        condition = BookCondition.GOOD,
        dealType = BookDealType.SALE,
        priceVnd = 80_000,
        description = "Desc",
        sellerName = "Seller",
        contact = "0900000000",
        status = BookListingStatus.AVAILABLE,
        createdAt = 1_797_591_600_000L,
    )

    @Test
    fun `loadNextPage stale response is dropped after refresh and cursor survives local deletions`() = runTest {
        val page1Rows = (1..26).map { index ->
            val hex = index.toString().padStart(12, '0')
            val id = "00000000-0000-4000-8000-$hex"
            val minute = (59 - index).toString().padStart(2, '0')
            rowJson(id, USER_A, "Book $index", 50_000L, "2026-12-18T10:$minute:00Z")
        }
        val extraRow = rowJson(LISTING_2, USER_A, "Page 2 Only", 30_000L, "2026-12-18T08:00:00Z")

        val loadMoreStarted = CompletableDeferred<Unit>()
        val releaseLoadMore = CompletableDeferred<Unit>()
        var failOrDelayLoadMore = true

        val client = authenticatedClient(USER_A) { request ->
            when {
                request.method == "GET" && !request.path.contains("created_at.lt") ->
                    RawHttpResponse(200, "[${page1Rows.joinToString(",")}]")

                request.method == "GET" && failOrDelayLoadMore -> {
                    loadMoreStarted.complete(Unit)
                    releaseLoadMore.await()
                    RawHttpResponse(200, "[$extraRow]")
                }

                request.method == "GET" -> RawHttpResponse(200, "[$extraRow]")

                request.method == "DELETE" -> RawHttpResponse(204, "")

                else -> RawHttpResponse(404, "{}")
            }
        }
        val repo = createRepo(client)

        val firstPage = repo.observeListings().first()
        assertEquals(25, firstPage.size)

        val loadMoreJob = async { repo.loadNextPage() }
        loadMoreStarted.await()
        repo.refresh()
        assertEquals(25, repo.observeListings().first().size)
        releaseLoadMore.complete(Unit)
        loadMoreJob.await()

        // Stale loadMore from pre-refresh snapshot epoch must be dropped
        assertFalse(repo.observeListings().first().any { it.id == LISTING_2 })

        // Deleting all 25 loaded items locally still preserves server tail cursor for page 2
        failOrDelayLoadMore = false
        for (item in repo.observeListings().first()) {
            assertTrue(repo.deleteListing(item.id).isSuccess)
        }
        assertTrue(repo.observeListings().first().isEmpty())
        assertTrue(repo.loadNextPage().isSuccess)
        assertEquals(listOf(LISTING_2), repo.observeListings().first().map { it.id })
    }

    @Test
    fun `singleFlightPage owner cancellation cleans inFlight and lets waiter take over cleanly`() = runTest {
        val ownerStarted = CompletableDeferred<Unit>()
        val releaseOwner = CompletableDeferred<Unit>()
        val calls = AtomicInteger(0)
        val row = rowJson(LISTING_1, USER_A, "Recovered Book", 45_000, "2026-12-18T10:00:00Z")

        val client = authenticatedClient(USER_A) {
            if (calls.incrementAndGet() == 1) {
                ownerStarted.complete(Unit)
                releaseOwner.await()
            }
            RawHttpResponse(200, "[$row]")
        }
        val repo = createRepo(client)

        val ownerJob = launch { repo.observeListings().first() }
        ownerStarted.await()
        val waiterJob = async { repo.observeListings().first() }
        testScheduler.runCurrent()

        ownerJob.cancel()
        releaseOwner.complete(Unit)
        ownerJob.join()

        val recovered = waiterJob.await()
        assertEquals(listOf(LISTING_1), recovered.map { it.id })
        assertEquals(2, calls.get())

        repo.refresh()
        assertEquals(listOf(LISTING_1), repo.observeListings().first().map { it.id })
    }

    @Test
    fun `singleFlightPage clears inFlight on unexpected failure and tracks lastSyncedAtMillis`() = runTest {
        var now = 10_000L
        val calls = AtomicInteger(0)
        val row = rowJson(LISTING_1, USER_A, "Timed Book", 50_000, "2026-12-18T10:00:00Z")

        val client = authenticatedClient(USER_A) {
            if (calls.incrementAndGet() == 1) error("boom")
            RawHttpResponse(200, "[$row]")
        }
        val repo = SupabaseBookListingRepository(
            client = client,
            analytics = NoopAnalyticsTracker,
            imageReader = { ByteArray(12) to "image/jpeg" },
            clockMillis = { now },
        )

        val failure = runCatching { repo.observeListings().first() }.exceptionOrNull()
        assertTrue(failure is IllegalStateException)

        now = 45_000L
        assertEquals(listOf(LISTING_1), repo.observeListings().first().map { it.id })
        assertEquals(45_000L, repo.observePaginationState().first().lastSyncedAtMillis)

        repo.clearCache()
        assertEquals(0L, repo.observePaginationState().first().lastSyncedAtMillis)
    }

    @Test
    fun `server query sorts all 500 listings globally by lowest price and scopes search slices`() = runTest {
        val requests = CopyOnWriteArrayList<String>()
        val itemNewestTop = rowJson(LISTING_1, USER_A, "Sách mới đắt", 90_000, "2026-12-18T12:00:00Z")
        val itemRank400Cheap = rowJson(LISTING_2, USER_A, "Giáo trình Toan Giải tích", 10_000, "2026-12-01T08:00:00Z")

        val client = authenticatedClient(USER_A) { request ->
            requests.add("${request.method} ${request.path}")
            when {
                request.path.contains("order=price_vnd.asc.nullslast") -> {
                    RawHttpResponse(200, "[$itemRank400Cheap,$itemNewestTop]")
                }

                request.path.contains("title.ilike.*Toan*") && request.path.contains("owner_user_id=eq.$USER_A") -> {
                    RawHttpResponse(200, "[$itemRank400Cheap]")
                }

                else -> RawHttpResponse(200, "[$itemNewestTop]")
            }
        }
        val repo = createRepo(client)

        val defaultPage = repo.observeListings(BookListingsQuery()).first()
        assertEquals(listOf(LISTING_1), defaultPage.map { it.id })

        val priceSorted = repo.observeListings(
            BookListingsQuery(sortOrder = BookListingsSortOrder.PRICE_LOW),
        ).first()
        assertEquals(listOf(LISTING_2, LISTING_1), priceSorted.map { it.id })

        val filtered = repo.observeListings(
            BookListingsQuery(
                searchQuery = "Toan",
                onlyMine = true,
                minPriceVnd = 5_000L,
                dealType = BookDealType.SALE,
            ),
        ).first()
        assertEquals(listOf(LISTING_2), filtered.map { it.id })
        assertTrue(requests.any { it.contains("order=price_vnd.asc.nullslast") })
        assertTrue(requests.any { it.contains("deal_type=eq.SALE") && it.contains("price_vnd=gte.5000") })
    }

    @Test
    fun `getListingById serves cached item without GET and fetches page 2 deep link directly`() = runTest {
        val requests = CopyOnWriteArrayList<String>()
        val page1Row = rowJson(LISTING_1, USER_A, "Trang 1", 40_000, "2026-12-18T10:00:00Z")
        val page2Row = rowJson(LISTING_2, USER_B, "Trang 2 Deep Link", 15_000, "2026-12-18T08:00:00Z")

        val client = authenticatedClient(USER_A) { request ->
            requests.add(request.path)
            when {
                request.path.contains("id=eq.$LISTING_2") -> RawHttpResponse(200, "[$page2Row]")
                else -> RawHttpResponse(200, "[$page1Row]")
            }
        }
        val repo = createRepo(client)

        repo.observeListings(BookListingsQuery()).first()
        assertEquals(1, requests.size)

        val warmHit = repo.getListingById(LISTING_1).getOrThrow()
        assertEquals(LISTING_1, warmHit?.id)
        assertEquals(1, requests.size)

        val remoteDeepLink = repo.getListingById(LISTING_2).getOrThrow()
        assertEquals(LISTING_2, remoteDeepLink?.id)
        assertEquals("Trang 2 Deep Link", remoteDeepLink?.title)
        assertEquals(2, requests.size)
        assertTrue(requests[1].contains("id=eq.$LISTING_2"))

        client.attachSession(USER_B, "t2", "r2", 3600L)
        repo.clearCache()
        assertNull(repo.observeListings(BookListingsQuery()).first().firstOrNull { it.id == LISTING_2 })
    }

    @Test
    fun `failed refresh after warm stale TTL does not advance lastSyncedAtMillis`() = runTest {
        var now = 1_000L
        val calls = AtomicInteger(0)
        val row = rowJson(LISTING_1, USER_A, "Cached Book", 50_000, "2026-12-18T10:00:00Z")

        val client = authenticatedClient(USER_A) {
            if (calls.incrementAndGet() == 1) {
                RawHttpResponse(200, "[$row]")
            } else {
                RawHttpResponse(503, """{"message":"unavailable"}""")
            }
        }
        val repo = SupabaseBookListingRepository(
            client = client,
            analytics = NoopAnalyticsTracker,
            imageReader = { ByteArray(12) to "image/jpeg" },
            clockMillis = { now },
        )

        repo.observeListings(BookListingsQuery()).first()
        assertEquals(1_000L, repo.observePaginationState(BookListingsQuery()).first().lastSyncedAtMillis)

        now = 45_000L
        val result = runCatching {
            repo.refresh()
            repo.observeListings(BookListingsQuery()).first()
        }
        // Failed background refresh throws explicit HTTP error and preserves old lastSyncedAtMillis
        assertTrue(result.exceptionOrNull() is SupabaseHttpException)
        assertEquals(1_000L, repo.observePaginationState(BookListingsQuery()).first().lastSyncedAtMillis)
    }

    private suspend fun authenticatedClient(
        uid: String,
        executor: suspend (SupabaseRestClient.RestRequest) -> RawHttpResponse,
    ): SupabaseRestClient = SupabaseRestClient(clockMillis = { 1_000L }, executor = executor).apply {
        attachSession(
            userId = uid,
            accessToken = "token",
            refreshToken = "refresh",
            expiresInSeconds = 3600L,
        )
    }

    private fun createRepo(client: SupabaseRestClient) = SupabaseBookListingRepository(
        client = client,
        analytics = NoopAnalyticsTracker,
        imageReader = { ByteArray(12) to "image/jpeg" },
    )

    private companion object {
        const val USER_A = "00000000-0000-0000-0000-00000000000a"
        const val USER_B = "00000000-0000-0000-0000-00000000000b"
        const val LISTING_1 = "11111111-1111-4111-8111-111111111111"
        const val LISTING_2 = "22222222-2222-4222-8222-222222222222"

        fun rowJson(
            id: String,
            ownerUid: String,
            title: String,
            priceVnd: Long,
            createdAt: String,
            updatedAt: String = createdAt,
            status: String = "AVAILABLE",
        ): String = """{
            "id":"$id",
            "owner_user_id":"$ownerUid",
            "title":"$title",
            "subject":"CNTT",
            "condition":"GOOD",
            "deal_type":"SALE",
            "price_vnd":$priceVnd,
            "description":"Sách UTH",
            "seller_name":"SV UTH",
            "contact":"0901234567",
            "image_path":null,
            "status":"$status",
            "created_at":"$createdAt",
            "updated_at":"$updatedAt"
        }"""
    }
}
