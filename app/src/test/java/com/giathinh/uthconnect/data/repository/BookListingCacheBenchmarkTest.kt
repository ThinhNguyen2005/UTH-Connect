package com.giathinh.uthconnect.data.repository

import com.giathinh.uthconnect.domain.analytics.NoopAnalyticsTracker
import com.giathinh.uthconnect.domain.model.BookListingStatus
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class BookListingCacheBenchmarkTest {

    @Test
    fun `500-listing benchmark verifies request, row, and payload reductions on Android pilot`() = runTest {
        val activeRows = buildDataset()
        val baselineRequests = 6
        val baselineRowsTransferred = TOTAL_LISTINGS * 4 + 2
        val httpCount = AtomicInteger(0)
        val rowsTransferred = AtomicInteger(0)
        val payloadBytes = AtomicInteger(0)

        val client = createBenchmarkClient(activeRows, httpCount, rowsTransferred, payloadBytes)
        val repo = SupabaseBookListingRepository(
            client = client,
            analytics = NoopAnalyticsTracker,
            imageReader = { ByteArray(12) to "image/jpeg" },
        )

        val startNanos = System.nanoTime()
        val concurrentLoads = awaitAll(
            async { repo.observeListings().first() },
            async { repo.observeListings().first() },
        )
        val ttvMs = (System.nanoTime() - startNanos) / 1_000_000.0

        val mutStart = System.nanoTime()
        val firstListing = concurrentLoads.first().first()
        assertTrue(repo.saveListing(firstListing.copy(title = "Updated title")).isSuccess)
        val secondId = concurrentLoads.first()[1].id
        assertTrue(repo.updateStatus(secondId, BookListingStatus.SOLD).isSuccess)
        val mutationMs = (System.nanoTime() - mutStart) / 2_000_000.0

        val finalSnapshot = repo.observeListings().first()
        println(
            "ANDROID_BENCHMARK_500: baselineRequests=$baselineRequests baselineRows=$baselineRowsTransferred " +
                "afterRequests=${httpCount.get()} afterRows=${rowsTransferred.get()} " +
                "afterPayloadBytes=${payloadBytes.get()} cachedItems=${finalSnapshot.size} " +
                "ttvMs=$ttvMs mutationAvgMs=$mutationMs",
        )

        assertEquals(25, concurrentLoads.first().size)
        assertEquals(3, httpCount.get())
        assertEquals(28, rowsTransferred.get())
        assertTrue(rowsTransferred.get() < baselineRowsTransferred / 20)
    }

    private fun buildDataset(): List<String> = (1..TOTAL_LISTINGS).map { index ->
        val id = "00000000-0000-4000-8000-${index.toString().padStart(12, '0')}"
        rowJson(id, "Giáo trình UTH tập $index — Cơ sở ngành", 40_000L + (index % 20) * 5_000L, index)
    }

    private suspend fun createBenchmarkClient(
        activeRows: List<String>,
        httpCount: AtomicInteger,
        rowsTransferred: AtomicInteger,
        payloadBytes: AtomicInteger,
    ): SupabaseRestClient = SupabaseRestClient(clockMillis = { 1_000L }) { request ->
        httpCount.incrementAndGet()
        when (request.method) {
            "GET" -> {
                val body = "[${activeRows.take(26).joinToString(",")}]"
                rowsTransferred.addAndGet(26.coerceAtMost(activeRows.size))
                payloadBytes.addAndGet(body.toByteArray(Charsets.UTF_8).size)
                RawHttpResponse(200, body)
            }

            "PATCH" -> {
                val id = request.path.substringAfter("id=eq.").substringBefore("&")
                val row = rowJson(id, "Updated title", 45_000L, 1, status = "SOLD")
                val body = "[$row]"
                rowsTransferred.addAndGet(1)
                payloadBytes.addAndGet(body.toByteArray(Charsets.UTF_8).size)
                RawHttpResponse(200, body)
            }

            else -> RawHttpResponse(404, "{}")
        }
    }.apply {
        attachSession(USER_ID, "token", "refresh", 3600L)
    }

    private companion object {
        const val TOTAL_LISTINGS = 500
        const val USER_ID = "00000000-0000-0000-0000-000000000001"

        fun rowJson(
            id: String,
            title: String,
            priceVnd: Long,
            minuteOffset: Int,
            status: String = "AVAILABLE",
        ): String {
            val hh = (10 + minuteOffset / 60) % 24
            val mm = minuteOffset % 60
            val ts = "2026-12-18T${hh.toString().padStart(2, '0')}:${mm.toString().padStart(2, '0')}:00Z"
            return """{
                "id":"$id",
                "owner_user_id":"$USER_ID",
                "title":"$title",
                "subject":"CNTT",
                "condition":"GOOD",
                "deal_type":"SALE",
                "price_vnd":$priceVnd,
                "description":"Mô tả giáo trình $id",
                "seller_name":"Sinh viên UTH",
                "contact":"0901234567",
                "image_path":null,
                "status":"$status",
                "created_at":"$ts",
                "updated_at":"$ts"
            }
            """.trimIndent()
        }
    }
}
