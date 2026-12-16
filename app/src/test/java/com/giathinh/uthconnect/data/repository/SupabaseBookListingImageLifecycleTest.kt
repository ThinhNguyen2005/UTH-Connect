package com.giathinh.uthconnect.data.repository

import com.giathinh.uthconnect.domain.analytics.NoopAnalyticsTracker
import com.giathinh.uthconnect.domain.model.BookCondition
import com.giathinh.uthconnect.domain.model.BookDealType
import com.giathinh.uthconnect.domain.model.BookListing
import com.giathinh.uthconnect.domain.model.BookListingStatus
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

class SupabaseBookListingImageLifecycleTest {

    @Test
    fun `saveListing keeps new image when old cleanup is cancelled after DB patch`() = runTest {
        val storedObjects = ConcurrentHashMap.newKeySet<String>().apply { add(OLD_IMAGE_PATH) }
        val deletedPaths = CopyOnWriteArrayList<String>()
        val oldCleanupStarted = CompletableDeferred<Unit>()
        var uploadedPath: String? = null
        var committedImagePath: String? = null

        val client = authenticatedClient { request ->
            when {
                request.method == "GET" && request.path.startsWith("/rest/v1/book_listings") ->
                    RawHttpResponse(
                        HTTP_OK,
                        """[{"owner_user_id":"$USER_ID","image_path":"$OLD_IMAGE_PATH"}]""",
                    )

                request.method == "POST" && request.path.startsWith(STORAGE_PREFIX) -> {
                    val path = request.path.removePrefix(STORAGE_PREFIX)
                    uploadedPath = path
                    storedObjects.add(path)
                    RawHttpResponse(HTTP_OK, """{"Key":"$path"}""")
                }

                request.method == "PATCH" && request.path.startsWith("/rest/v1/book_listings") -> {
                    committedImagePath = request.body?.get("image_path")?.jsonPrimitive?.content
                    RawHttpResponse(HTTP_OK, """[{"id":"$LISTING_ID"}]""")
                }

                request.method == "DELETE" && request.path.startsWith(STORAGE_PREFIX) -> {
                    val path = request.path.removePrefix(STORAGE_PREFIX)
                    if (path == OLD_IMAGE_PATH) {
                        oldCleanupStarted.complete(Unit)
                        awaitCancellation()
                    }
                    deletedPaths.add(path)
                    storedObjects.remove(path)
                    RawHttpResponse(HTTP_OK, """{}""")
                }

                else -> RawHttpResponse(HTTP_NOT_FOUND, """{}""")
            }
        }
        val repository = createRepo(client)

        val saveJob = launch {
            repository.saveListing(editingListing())
        }
        oldCleanupStarted.await()
        saveJob.cancelAndJoin()

        assertNotNull(uploadedPath)
        assertEquals(uploadedPath, committedImagePath)
        assertTrue(
            "Newly committed image must remain in storage when old-image cleanup is cancelled",
            storedObjects.contains(uploadedPath),
        )
        assertFalse(
            "Newly committed image must never be deleted on post-commit cancellation",
            deletedPaths.contains(uploadedPath),
        )
    }

    @Test
    fun `saveListing rolls back newly uploaded image when DB patch is rejected with 4xx`() = runTest {
        val storedObjects = ConcurrentHashMap.newKeySet<String>().apply { add(OLD_IMAGE_PATH) }
        var uploadedPath: String? = null

        val client = authenticatedClient { request ->
            when {
                request.method == "GET" && request.path.startsWith("/rest/v1/book_listings") ->
                    RawHttpResponse(
                        HTTP_OK,
                        """[{"owner_user_id":"$USER_ID","image_path":"$OLD_IMAGE_PATH"}]""",
                    )

                request.method == "POST" && request.path.startsWith(STORAGE_PREFIX) -> {
                    val path = request.path.removePrefix(STORAGE_PREFIX)
                    uploadedPath = path
                    storedObjects.add(path)
                    RawHttpResponse(HTTP_OK, """{"Key":"$path"}""")
                }

                request.method == "PATCH" && request.path.startsWith("/rest/v1/book_listings") ->
                    RawHttpResponse(HTTP_FORBIDDEN, """{"message":"RLS denied"}""")

                request.method == "DELETE" && request.path.startsWith(STORAGE_PREFIX) -> {
                    val path = request.path.removePrefix(STORAGE_PREFIX)
                    storedObjects.remove(path)
                    RawHttpResponse(HTTP_OK, """{}""")
                }

                else -> RawHttpResponse(HTTP_NOT_FOUND, """{}""")
            }
        }
        val repository = createRepo(client)

        val result = repository.saveListing(editingListing())

        assertTrue(result.isFailure)
        assertNotNull(uploadedPath)
        assertFalse(
            "Newly uploaded image must be rolled back after confirmed 4xx DB rejection",
            storedObjects.contains(uploadedPath),
        )
        assertTrue(
            "Old image must remain intact when DB patch is rejected",
            storedObjects.contains(OLD_IMAGE_PATH),
        )
    }

    @Test
    fun `saveListing rolls back newly uploaded image when DB patch matches zero rows`() = runTest {
        val storedObjects = ConcurrentHashMap.newKeySet<String>().apply { add(OLD_IMAGE_PATH) }
        var uploadedPath: String? = null

        val client = authenticatedClient { request ->
            when {
                request.method == "GET" && request.path.startsWith("/rest/v1/book_listings") ->
                    RawHttpResponse(
                        HTTP_OK,
                        """[{"owner_user_id":"$USER_ID","image_path":"$OLD_IMAGE_PATH"}]""",
                    )

                request.method == "POST" && request.path.startsWith(STORAGE_PREFIX) -> {
                    val path = request.path.removePrefix(STORAGE_PREFIX)
                    uploadedPath = path
                    storedObjects.add(path)
                    RawHttpResponse(HTTP_OK, """{"Key":"$path"}""")
                }

                request.method == "PATCH" && request.path.startsWith("/rest/v1/book_listings") ->
                    RawHttpResponse(HTTP_OK, """[]""")

                request.method == "DELETE" && request.path.startsWith(STORAGE_PREFIX) -> {
                    val path = request.path.removePrefix(STORAGE_PREFIX)
                    storedObjects.remove(path)
                    RawHttpResponse(HTTP_OK, """{}""")
                }

                else -> RawHttpResponse(HTTP_NOT_FOUND, """{}""")
            }
        }
        val repository = createRepo(client)

        val result = repository.saveListing(editingListing())

        assertTrue(result.isFailure)
        assertNotNull(uploadedPath)
        assertFalse(storedObjects.contains(uploadedPath))
        assertTrue(storedObjects.contains(OLD_IMAGE_PATH))
    }

    @Test
    fun `saveListing preserves newly uploaded image when DB patch returns 5xx or fails with IOException`() = runTest {
        for (failure in listOf("http-503", "io-timeout")) {
            val storedObjects = ConcurrentHashMap.newKeySet<String>().apply { add(OLD_IMAGE_PATH) }
            var uploadedPath: String? = null

            val client = authenticatedClient { request ->
                when {
                    request.method == "GET" && request.path.startsWith("/rest/v1/book_listings") ->
                        RawHttpResponse(
                            HTTP_OK,
                            """[{"owner_user_id":"$USER_ID","image_path":"$OLD_IMAGE_PATH"}]""",
                        )

                    request.method == "POST" && request.path.startsWith(STORAGE_PREFIX) -> {
                        val path = request.path.removePrefix(STORAGE_PREFIX)
                        uploadedPath = path
                        storedObjects.add(path)
                        RawHttpResponse(HTTP_OK, """{"Key":"$path"}""")
                    }

                    request.method == "PATCH" && request.path.startsWith("/rest/v1/book_listings") -> {
                        if (failure == "http-503") {
                            RawHttpResponse(HTTP_SERVICE_UNAVAILABLE, """{"message":"Upstream timeout"}""")
                        } else {
                            throw IOException("Read timed out")
                        }
                    }

                    request.method == "DELETE" && request.path.startsWith(STORAGE_PREFIX) -> {
                        val path = request.path.removePrefix(STORAGE_PREFIX)
                        storedObjects.remove(path)
                        RawHttpResponse(HTTP_OK, """{}""")
                    }

                    else -> RawHttpResponse(HTTP_NOT_FOUND, """{}""")
                }
            }
            val repository = createRepo(client)

            val result = repository.saveListing(editingListing())

            assertTrue("Expected failure for $failure", result.isFailure)
            assertNotNull(uploadedPath)
            assertTrue(
                "Newly uploaded image must be preserved until reconciled on uncertain failure ($failure)",
                storedObjects.contains(uploadedPath),
            )
            assertTrue(storedObjects.contains(OLD_IMAGE_PATH))
        }
    }

    @Test
    fun `saveListing preserves newly uploaded image when cancelled while DB patch is in flight`() = runTest {
        val storedObjects = ConcurrentHashMap.newKeySet<String>().apply { add(OLD_IMAGE_PATH) }
        val patchStarted = CompletableDeferred<Unit>()
        var uploadedPath: String? = null

        val client = authenticatedClient { request ->
            when {
                request.method == "GET" && request.path.startsWith("/rest/v1/book_listings") ->
                    RawHttpResponse(
                        HTTP_OK,
                        """[{"owner_user_id":"$USER_ID","image_path":"$OLD_IMAGE_PATH"}]""",
                    )

                request.method == "POST" && request.path.startsWith(STORAGE_PREFIX) -> {
                    val path = request.path.removePrefix(STORAGE_PREFIX)
                    uploadedPath = path
                    storedObjects.add(path)
                    RawHttpResponse(HTTP_OK, """{"Key":"$path"}""")
                }

                request.method == "PATCH" && request.path.startsWith("/rest/v1/book_listings") -> {
                    patchStarted.complete(Unit)
                    awaitCancellation()
                }

                request.method == "DELETE" && request.path.startsWith(STORAGE_PREFIX) -> {
                    val path = request.path.removePrefix(STORAGE_PREFIX)
                    storedObjects.remove(path)
                    RawHttpResponse(HTTP_OK, """{}""")
                }

                else -> RawHttpResponse(HTTP_NOT_FOUND, """{}""")
            }
        }
        val repository = createRepo(client)

        val saveJob = launch {
            repository.saveListing(editingListing())
        }
        patchStarted.await()
        saveJob.cancelAndJoin()

        assertNotNull(uploadedPath)
        assertTrue(
            "Newly uploaded image must be preserved when coroutine is cancelled mid-write",
            storedObjects.contains(uploadedPath),
        )
        assertTrue(storedObjects.contains(OLD_IMAGE_PATH))
    }

    private suspend fun authenticatedClient(
        executor: suspend (SupabaseRestClient.RestRequest) -> RawHttpResponse,
    ): SupabaseRestClient = SupabaseRestClient(clockMillis = { 1_000L }, executor = executor).apply {
        attachSession(
            userId = USER_ID,
            accessToken = "access-token",
            refreshToken = "refresh-token",
            expiresInSeconds = 3600L,
        )
    }

    private fun createRepo(client: SupabaseRestClient) = SupabaseBookListingRepository(
        client = client,
        analytics = NoopAnalyticsTracker,
        imageReader = { VALID_JPEG_BYTES to "image/jpeg" },
    )

    private fun editingListing(): BookListing = BookListing(
        id = LISTING_ID,
        title = "Giải tích 1",
        subject = "Toán cao cấp",
        condition = BookCondition.GOOD,
        dealType = BookDealType.SALE,
        priceVnd = 45_000L,
        description = "Còn mới",
        sellerName = "Sinh viên UTH",
        contact = "0901234567",
        ownerUid = USER_ID,
        photoUri = "content://test/new-book.jpg",
        status = BookListingStatus.AVAILABLE,
        imagePath = OLD_IMAGE_PATH,
    )

    private companion object {
        const val USER_ID = "00000000-0000-0000-0000-000000000001"
        const val LISTING_ID = "00000000-0000-0000-0000-000000000010"
        const val OLD_IMAGE_PATH = "$USER_ID/$LISTING_ID/old-photo.jpg"
        const val STORAGE_PREFIX = "/storage/v1/object/${SupabaseBookListingRepository.BUCKET_NAME}/"
        const val HTTP_OK = 200
        const val HTTP_FORBIDDEN = 403
        const val HTTP_NOT_FOUND = 404
        const val HTTP_SERVICE_UNAVAILABLE = 503

        val VALID_JPEG_BYTES = byteArrayOf(
            0xFF.toByte(),
            0xD8.toByte(),
            0xFF.toByte(),
            0xE0.toByte(),
            0,
            0,
            0,
            0,
            0,
            0,
            0,
            0,
        )
    }
}
