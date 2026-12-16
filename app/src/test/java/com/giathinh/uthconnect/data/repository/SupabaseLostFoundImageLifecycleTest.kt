package com.giathinh.uthconnect.data.repository

import com.giathinh.uthconnect.BuildConfig
import com.giathinh.uthconnect.domain.model.ItemCategory
import com.giathinh.uthconnect.domain.model.ListingKind
import com.giathinh.uthconnect.domain.model.LostFoundListing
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

class SupabaseLostFoundImageLifecycleTest {

    @Test
    fun `updateItem keeps new image when old cleanup is cancelled after DB patch`() = runTest {
        val storedObjects = ConcurrentHashMap.newKeySet<String>().apply { add(OLD_STORAGE_PATH) }
        val deletedPaths = CopyOnWriteArrayList<String>()
        val oldCleanupStarted = CompletableDeferred<Unit>()
        var uploadedPath: String? = null
        var committedImageUrl: String? = null

        val client = authenticatedClient { request ->
            when {
                request.method == "POST" && request.path.startsWith(STORAGE_PREFIX) -> {
                    val path = request.path.removePrefix(STORAGE_PREFIX)
                    uploadedPath = path
                    storedObjects.add(path)
                    RawHttpResponse(HTTP_OK, """{"Key":"$path"}""")
                }

                request.method == "PATCH" && request.path.startsWith("/rest/v1/lost_found_items") -> {
                    committedImageUrl = request.body?.get("image_url")?.jsonPrimitive?.content
                    RawHttpResponse(HTTP_OK, """[${lostFoundRowJson(committedImageUrl)}]""")
                }

                request.method == "DELETE" && request.path.startsWith(STORAGE_PREFIX) -> {
                    val path = request.path.removePrefix(STORAGE_PREFIX)
                    if (path == OLD_STORAGE_PATH) {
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
        val repository = SupabaseLostFoundRepository(client)

        val updateJob = launch {
            repository.updateItem(
                item = existingItem(),
                imageBytes = VALID_JPEG_BYTES,
                imageMimeType = "image/jpeg",
                removeExistingImage = false,
            )
        }
        oldCleanupStarted.await()
        updateJob.cancelAndJoin()

        assertNotNull(uploadedPath)
        assertEquals(publicUrl(uploadedPath!!), committedImageUrl)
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
    fun `updateItem rolls back new image on 4xx rejection or zero updated rows`() = runTest {
        val rejectionResponses = listOf(
            RawHttpResponse(HTTP_FORBIDDEN, """{"message":"RLS denied"}"""),
            RawHttpResponse(HTTP_OK, """[]"""),
        )
        for (patchResponse in rejectionResponses) {
            val storedObjects = ConcurrentHashMap.newKeySet<String>().apply { add(OLD_STORAGE_PATH) }
            var uploadedPath: String? = null

            val client = authenticatedClient { request ->
                when {
                    request.method == "POST" && request.path.startsWith(STORAGE_PREFIX) -> {
                        val path = request.path.removePrefix(STORAGE_PREFIX)
                        uploadedPath = path
                        storedObjects.add(path)
                        RawHttpResponse(HTTP_OK, """{"Key":"$path"}""")
                    }

                    request.method == "PATCH" && request.path.startsWith("/rest/v1/lost_found_items") ->
                        patchResponse

                    request.method == "DELETE" && request.path.startsWith(STORAGE_PREFIX) -> {
                        val path = request.path.removePrefix(STORAGE_PREFIX)
                        storedObjects.remove(path)
                        RawHttpResponse(HTTP_OK, """{}""")
                    }

                    else -> RawHttpResponse(HTTP_NOT_FOUND, """{}""")
                }
            }
            val repository = SupabaseLostFoundRepository(client)

            val result = repository.updateItem(
                item = existingItem(),
                imageBytes = VALID_JPEG_BYTES,
                imageMimeType = "image/jpeg",
                removeExistingImage = false,
            )

            assertTrue(result.isFailure)
            assertNotNull(uploadedPath)
            assertFalse(
                "Newly uploaded image must be rolled back when DB rejects update",
                storedObjects.contains(uploadedPath),
            )
            assertTrue(
                "Old image must remain intact when DB rejects update",
                storedObjects.contains(OLD_STORAGE_PATH),
            )
        }
    }

    @Test
    fun `updateItem preserves newly uploaded image when DB patch outcome is uncertain`() = runTest {
        for (failure in listOf("http-503", "io-timeout")) {
            val storedObjects = ConcurrentHashMap.newKeySet<String>().apply { add(OLD_STORAGE_PATH) }
            var uploadedPath: String? = null

            val client = authenticatedClient { request ->
                when {
                    request.method == "POST" && request.path.startsWith(STORAGE_PREFIX) -> {
                        val path = request.path.removePrefix(STORAGE_PREFIX)
                        uploadedPath = path
                        storedObjects.add(path)
                        RawHttpResponse(HTTP_OK, """{"Key":"$path"}""")
                    }

                    request.method == "PATCH" && request.path.startsWith("/rest/v1/lost_found_items") -> {
                        if (failure == "http-503") {
                            RawHttpResponse(HTTP_SERVICE_UNAVAILABLE, """{"message":"Upstream timeout"}""")
                        } else {
                            throw IOException("Connection reset")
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
            val repository = SupabaseLostFoundRepository(client)

            val result = repository.updateItem(
                item = existingItem(),
                imageBytes = VALID_JPEG_BYTES,
                imageMimeType = "image/jpeg",
                removeExistingImage = false,
            )

            assertTrue("Expected failure for $failure", result.isFailure)
            assertNotNull(uploadedPath)
            assertTrue(
                "Newly uploaded image must be preserved until reconciled on uncertain failure ($failure)",
                storedObjects.contains(uploadedPath),
            )
            assertTrue(storedObjects.contains(OLD_STORAGE_PATH))
        }
    }

    @Test
    fun `updateItem preserves newly uploaded image when cancelled while DB patch is in flight`() = runTest {
        val storedObjects = ConcurrentHashMap.newKeySet<String>().apply { add(OLD_STORAGE_PATH) }
        val patchStarted = CompletableDeferred<Unit>()
        var uploadedPath: String? = null

        val client = authenticatedClient { request ->
            when {
                request.method == "POST" && request.path.startsWith(STORAGE_PREFIX) -> {
                    val path = request.path.removePrefix(STORAGE_PREFIX)
                    uploadedPath = path
                    storedObjects.add(path)
                    RawHttpResponse(HTTP_OK, """{"Key":"$path"}""")
                }

                request.method == "PATCH" && request.path.startsWith("/rest/v1/lost_found_items") -> {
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
        val repository = SupabaseLostFoundRepository(client)

        val updateJob = launch {
            repository.updateItem(
                item = existingItem(),
                imageBytes = VALID_JPEG_BYTES,
                imageMimeType = "image/jpeg",
                removeExistingImage = false,
            )
        }
        patchStarted.await()
        updateJob.cancelAndJoin()

        assertNotNull(uploadedPath)
        assertTrue(
            "Newly uploaded image must be preserved when coroutine is cancelled mid-write",
            storedObjects.contains(uploadedPath),
        )
        assertTrue(storedObjects.contains(OLD_STORAGE_PATH))
    }

    @Test
    fun `reportItem rolls back new image on 4xx rejection and preserves it on uncertain 500 error`() = runTest {
        val cases = listOf(
            HTTP_BAD_REQUEST to false,
            HTTP_INTERNAL_SERVER_ERROR to true,
        )
        for ((status, shouldRemainInStorage) in cases) {
            val storedObjects = ConcurrentHashMap.newKeySet<String>()
            var uploadedPath: String? = null

            val client = authenticatedClient { request ->
                when {
                    request.method == "POST" && request.path.startsWith(STORAGE_PREFIX) -> {
                        val path = request.path.removePrefix(STORAGE_PREFIX)
                        uploadedPath = path
                        storedObjects.add(path)
                        RawHttpResponse(HTTP_OK, """{"Key":"$path"}""")
                    }

                    request.method == "POST" && request.path.startsWith("/rest/v1/lost_found_items") ->
                        RawHttpResponse(status, """{"message":"Insert failed"}""")

                    request.method == "DELETE" && request.path.startsWith(STORAGE_PREFIX) -> {
                        val path = request.path.removePrefix(STORAGE_PREFIX)
                        storedObjects.remove(path)
                        RawHttpResponse(HTTP_OK, """{}""")
                    }

                    else -> RawHttpResponse(HTTP_NOT_FOUND, """{}""")
                }
            }
            val repository = SupabaseLostFoundRepository(client)

            val result = repository.reportItem(
                item = existingItem().copy(id = "", imageUrl = null),
                imageBytes = VALID_JPEG_BYTES,
                imageMimeType = "image/jpeg",
            )

            assertTrue(result.isFailure)
            assertNotNull(uploadedPath)
            assertEquals(
                "Unexpected storage retention for HTTP $status",
                shouldRemainInStorage,
                storedObjects.contains(uploadedPath),
            )
        }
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

    private fun existingItem(): LostFoundListing = LostFoundListing(
        id = ITEM_ID,
        title = "Thẻ sinh viên UTH",
        description = "Rơi gần nhà xe khu A",
        kind = ListingKind.LOST,
        category = ItemCategory.STUDENT_CARD,
        location = "Cơ sở 1",
        date = "16/12/2026",
        contactName = "Sinh viên UTH",
        contactPhone = "0901234567",
        imageUrl = publicUrl(OLD_STORAGE_PATH),
        isResolved = false,
        userId = USER_ID,
    )

    private fun publicUrl(path: String): String = "${BuildConfig.SUPABASE_URL}/storage/v1/object/public/$BUCKET/$path"

    private fun lostFoundRowJson(imageUrl: String?): String = buildString {
        append("""{"id":"$ITEM_ID","title":"Thẻ sinh viên UTH","description":"Rơi gần nhà xe khu A",""")
        append(""""kind":"LOST","category":"STUDENT_CARD","location":"Cơ sở 1","date":"16/12/2026",""")
        append(""""contact_name":"Sinh viên UTH","contact_phone":"0901234567",""")
        if (imageUrl != null) {
            append(""""image_url":"$imageUrl",""")
        } else {
            append(""""image_url":null,""")
        }
        append(""""is_resolved":false,"user_id":"$USER_ID"}""")
    }

    private companion object {
        const val BUCKET = "lost-found"
        const val USER_ID = "00000000-0000-0000-0000-000000000001"
        const val ITEM_ID = "00000000-0000-0000-0000-000000000020"
        const val OLD_STORAGE_PATH = "items/$USER_ID/old-proof.jpg"
        const val STORAGE_PREFIX = "/storage/v1/object/$BUCKET/"
        const val HTTP_OK = 200
        const val HTTP_BAD_REQUEST = 400
        const val HTTP_FORBIDDEN = 403
        const val HTTP_NOT_FOUND = 404
        const val HTTP_INTERNAL_SERVER_ERROR = 500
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
