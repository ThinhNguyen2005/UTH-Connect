package com.giathinh.uthconnect.data.repository

import android.content.Context
import android.net.Uri
import com.giathinh.uthconnect.BuildConfig
import com.giathinh.uthconnect.core.util.AppErrorReporter
import com.giathinh.uthconnect.core.util.parseSupabaseTimestamp
import com.giathinh.uthconnect.domain.analytics.AnalyticsEvent
import com.giathinh.uthconnect.domain.analytics.AnalyticsTracker
import com.giathinh.uthconnect.domain.model.BookCondition
import com.giathinh.uthconnect.domain.model.BookDealType
import com.giathinh.uthconnect.domain.model.BookListing
import com.giathinh.uthconnect.domain.model.BookListingStatus
import com.giathinh.uthconnect.domain.repository.BookListingRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.time.Instant
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SupabaseBookListingRepository internal constructor(
    private val client: SupabaseRestClient,
    private val analytics: AnalyticsTracker,
    private val imageReader: suspend (String) -> Pair<ByteArray, String>,
) : BookListingRepository {

    @Inject
    constructor(
        @ApplicationContext context: Context,
        client: SupabaseRestClient,
        analytics: AnalyticsTracker,
    ) : this(
        client = client,
        analytics = analytics,
        imageReader = { uri -> readAndValidateImage(context, uri) },
    )

    private val revision = MutableStateFlow(0L)

    override fun currentUserId(): String? = runCatching { client.userId }.getOrNull()

    override fun observeUserIds(): Flow<String?> = client.userIds

    override fun observeListings(): Flow<List<BookListing>> = revision.map {
        client.table("book_listings?select=*&order=created_at.desc")
            .jsonArray
            .map { it.jsonObject.toBookListing() }
    }

    override fun refresh() {
        revision.value++
    }

    override suspend fun saveListing(listing: BookListing): Result<Unit> = withContext(Dispatchers.IO) {
        suspendResult {
            val uid = client.userId
            val listingId = uuid(listing.id)

            // Verify existing ownership if already exists
            val existing = client.table("book_listings?select=owner_user_id,image_path&id=eq.${urlEncode(listingId)}")
                .jsonArray.singleOrNull()?.jsonObject

            if (existing != null) {
                val ownerId = existing.string("owner_user_id")
                check(ownerId == uid) { "Only the listing owner can edit it" }
            }

            val oldImagePath = existing?.string("image_path")
            val newlyUploadedPath = listing.photoUri?.let { uri ->
                uploadListingPhoto(uid = uid, listingId = listingId, photoUri = uri)
            }
            val finalImagePath = newlyUploadedPath ?: listing.imagePath ?: oldImagePath
            val payload = buildListingPayload(listing, listingId, uid, finalImagePath, existing == null)

            persistListing(
                isUpdate = existing != null,
                listingId = listingId,
                payload = payload,
                newlyUploadedPath = newlyUploadedPath,
            )

            if (existing == null) {
                analytics.track(AnalyticsEvent.BOOK_LISTING_CREATED)
            }

            // Clean up old photo after DB commit under NonCancellable+timeout; never roll back the new one.
            if (newlyUploadedPath != null && !oldImagePath.isNullOrBlank() && oldImagePath != newlyUploadedPath) {
                withContext(NonCancellable) {
                    withTimeoutOrNull(POST_COMMIT_CLEANUP_TIMEOUT_MS) {
                        deleteStorageBestEffort(oldImagePath)
                    }
                }
            }

            refresh()
        }
    }

    private suspend fun uploadListingPhoto(uid: String, listingId: String, photoUri: String): String {
        val (imageBytes, mimeType) = imageReader(photoUri)
        val extension = when (mimeType) {
            "image/png" -> "png"
            "image/webp" -> "webp"
            else -> "jpg"
        }
        val objectPath = "$uid/$listingId/${UUID.randomUUID()}.$extension"
        client.uploadStorageObject(BUCKET_NAME, objectPath, imageBytes, mimeType)
        return objectPath
    }

    private suspend fun persistListing(
        isUpdate: Boolean,
        listingId: String,
        payload: JsonObject,
        newlyUploadedPath: String?,
    ) {
        try {
            if (isUpdate) {
                val response = client.patchTable("book_listings?id=eq.${urlEncode(listingId)}", payload)
                if (response is JsonArray && response.isEmpty()) {
                    throw SupabaseHttpException(
                        status = HttpURLConnection.HTTP_FORBIDDEN,
                        message = "No permission to update this listing",
                    )
                }
            } else {
                client.insertTable("book_listings", payload)
            }
        } catch (rejected: SupabaseHttpException) {
            // Roll back only on confirmed 4xx rejection; keep the upload when DB outcome is uncertain.
            if (newlyUploadedPath != null && rejected.isConfirmedClientRejection()) {
                withContext(NonCancellable) {
                    deleteStorageBestEffort(newlyUploadedPath)
                }
            }
            throw rejected
        }
    }

    override suspend fun updateStatus(id: String, status: BookListingStatus): Result<Unit> = withContext(Dispatchers.IO) {
        suspendResult {
            val listingId = uuid(id)
            val payload = buildJsonObject {
                put("status", status.name)
                put("updated_at", Instant.now().toString())
            }
            client.patchTable("book_listings?id=eq.${urlEncode(listingId)}", payload)
            refresh()
        }
    }

    override suspend fun deleteListing(id: String): Result<Unit> = withContext(Dispatchers.IO) {
        suspendResult {
            val uid = client.userId
            val listingId = uuid(id)
            val existing = client.table("book_listings?select=owner_user_id,image_path&id=eq.${urlEncode(listingId)}")
                .jsonArray.singleOrNull()?.jsonObject

            if (existing != null) {
                val ownerId = existing.string("owner_user_id")
                check(ownerId == uid) { "Only the listing owner can delete it" }
                val imagePath = existing.string("image_path")

                client.deleteTable("book_listings?id=eq.${urlEncode(listingId)}")

                if (!imagePath.isNullOrBlank()) {
                    withContext(NonCancellable) {
                        withTimeoutOrNull(POST_COMMIT_CLEANUP_TIMEOUT_MS) {
                            deleteStorageBestEffort(imagePath)
                        }
                    }
                }
            }
            refresh()
        }
    }

    private suspend fun deleteStorageBestEffort(path: String) {
        try {
            client.deleteStorageObject(BUCKET_NAME, path, ignoreNotFound = true)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (cleanupFailure: SupabaseHttpException) {
            AppErrorReporter.warn("SupabaseBookListing", "Storage cleanup failed for $path", cleanupFailure)
        } catch (cleanupFailure: IOException) {
            AppErrorReporter.warn("SupabaseBookListing", "Storage cleanup failed for $path", cleanupFailure)
        } catch (cleanupFailure: IllegalStateException) {
            AppErrorReporter.warn("SupabaseBookListing", "Storage cleanup failed for $path", cleanupFailure)
        }
    }

    companion object {
        const val BUCKET_NAME = "book_listings"
        private const val MAX_PHOTO_BYTES = 5L * 1024 * 1024 // 5 MB
        private const val POST_COMMIT_CLEANUP_TIMEOUT_MS = 5_000L

        internal fun buildListingPayload(
            listing: BookListing,
            listingId: String,
            userId: String,
            imagePath: String?,
            includeIdentity: Boolean,
        ) = buildJsonObject {
            if (includeIdentity) {
                put("id", listingId)
                put("owner_user_id", uuid(userId))
            }
            put("title", listing.title.trim())
            put("subject", listing.subject.trim())
            put("condition", listing.condition.name)
            put("deal_type", listing.dealType.name)
            if (listing.dealType == BookDealType.SALE && listing.priceVnd != null) {
                put("price_vnd", listing.priceVnd)
            } else {
                put("price_vnd", JsonNull)
            }
            put("description", listing.description.trim())
            put("seller_name", listing.sellerName.trim())
            put("contact", listing.contact.trim())
            if (imagePath != null) {
                put("image_path", imagePath)
            } else {
                put("image_path", JsonNull)
            }
            put("status", listing.status.name)
            put("updated_at", Instant.now().toString())
        }

        internal fun validateImageBytes(bytes: ByteArray): Pair<ByteArray, String> {
            require(bytes.size <= MAX_PHOTO_BYTES) { "Image exceeds maximum allowed size (5 MB)" }
            require(bytes.size >= 12) { "File is too small to be a valid image" }

            val mimeType = when {
                // JPEG magic bytes: FF D8 FF
                bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() && bytes[2] == 0xFF.toByte() -> "image/jpeg"

                // PNG magic bytes: 89 50 4E 47 0D 0A 1A 0A
                bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte() && bytes[2] == 0x4E.toByte() && bytes[3] == 0x47.toByte() -> "image/png"

                // WebP magic bytes: RIFF....WEBP
                bytes[0] == 'R'.code.toByte() && bytes[1] == 'I'.code.toByte() && bytes[2] == 'F'.code.toByte() && bytes[3] == 'F'.code.toByte() &&
                    bytes[8] == 'W'.code.toByte() && bytes[9] == 'E'.code.toByte() && bytes[10] == 'B'.code.toByte() && bytes[11] == 'P'.code.toByte() -> "image/webp"

                else -> error("Invalid image format. Only JPEG, PNG, and WebP are allowed.")
            }
            return bytes to mimeType
        }

        internal fun readAndValidateStream(inputStream: InputStream): Pair<ByteArray, String> {
            val buffer = ByteArray(8192)
            val output = ByteArrayOutputStream()
            var totalRead = 0L
            var bytesRead: Int
            while (inputStream.read(buffer).also { bytesRead = it } != -1) {
                totalRead += bytesRead
                require(totalRead <= MAX_PHOTO_BYTES) { "Image exceeds maximum allowed size (5 MB)" }
                output.write(buffer, 0, bytesRead)
            }
            val bytes = output.toByteArray()
            return validateImageBytes(bytes)
        }

        internal suspend fun readAndValidateImage(context: Context, uriString: String): Pair<ByteArray, String> = withContext(Dispatchers.IO) {
            val uri = Uri.parse(uriString)
            val stream = context.contentResolver.openInputStream(uri)
                ?: error("Cannot open image file: $uriString")
            stream.use { readAndValidateStream(it) }
        }
    }
}

private fun JsonObject.toBookListing(): BookListing {
    val imagePath = string("image_path")
    val photoUrl = imagePath?.takeIf { it.isNotBlank() }?.let {
        "${BuildConfig.SUPABASE_URL}/storage/v1/object/public/${SupabaseBookListingRepository.BUCKET_NAME}/$it"
    }
    val createdAtMillis = runCatching {
        parseSupabaseTimestamp(requireNotNull(string("created_at"))).toEpochMilli()
    }.getOrDefault(System.currentTimeMillis())

    return BookListing(
        id = requireNotNull(string("id")),
        title = string("title").orEmpty(),
        subject = string("subject").orEmpty(),
        condition = runCatching {
            BookCondition.valueOf(string("condition").orEmpty())
        }.getOrDefault(BookCondition.GOOD),
        dealType = runCatching {
            BookDealType.valueOf(string("deal_type").orEmpty())
        }.getOrDefault(BookDealType.SALE),
        priceVnd = (get("price_vnd") as? JsonPrimitive)?.longOrNull,
        description = string("description").orEmpty(),
        sellerName = string("seller_name").orEmpty(),
        contact = string("contact").orEmpty(),
        ownerUid = string("owner_user_id").orEmpty(),
        photoUrl = photoUrl,
        status = runCatching {
            BookListingStatus.valueOf(string("status").orEmpty())
        }.getOrDefault(BookListingStatus.AVAILABLE),
        createdAt = createdAtMillis,
        imagePath = imagePath,
    )
}
