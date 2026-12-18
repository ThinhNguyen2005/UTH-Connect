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
import com.giathinh.uthconnect.domain.repository.BookListingsPaginationState
import com.giathinh.uthconnect.domain.repository.BookListingsQuery
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.SerializationException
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
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
@Suppress("TooManyFunctions") // Repository coordinates session-scoped query slices, single-item lookup, and mutations.
class SupabaseBookListingRepository internal constructor(
    private val client: SupabaseRestClient,
    private val analytics: AnalyticsTracker,
    private val imageReader: suspend (String) -> Pair<ByteArray, String>,
    private val clockMillis: () -> Long = System::currentTimeMillis,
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

    private val cache = BookListingCacheStore(clockMillis)
    private val forceRefreshPending = AtomicBoolean(false)
    private val defaultQuery = BookListingsQuery()

    override fun currentUserId(): String? = runCatching { client.userId }.getOrNull()

    override fun observeUserIds(): Flow<String?> = client.userIds.onEach { uid ->
        cache.ensureSession(uid)
    }

    override fun observePaginationState(): Flow<BookListingsPaginationState> = observePaginationState(defaultQuery)

    override fun observePaginationState(query: BookListingsQuery): Flow<BookListingsPaginationState> = cache.snapshots
        .map { it.sliceFor(query).pagination }
        .distinctUntilChanged()

    override fun observeListings(): Flow<List<BookListing>> = observeListings(defaultQuery)

    override fun observeListings(query: BookListingsQuery): Flow<List<BookListing>> = flow {
        val activeUid = client.userId
        val generation = cache.ensureSession(activeUid)
        val sliceState = cache.sliceStateFor(activeUid, query)
        val elapsedSinceSync = clockMillis() - sliceState.pagination.lastSyncedAtMillis
        val isStale = sliceState.pagination.lastSyncedAtMillis <= 0L ||
            elapsedSinceSync >= BookListingCacheStore.DEFAULT_STALE_TTL_MS
        val forced = forceRefreshPending.getAndSet(false)
        val shouldFetch = forced || !sliceState.hasLoaded || isStale
        if (sliceState.hasLoaded && !forced && isStale) {
            emit(sliceState.items)
        }
        if (shouldFetch) {
            fetchBookPage(
                client = client,
                cache = cache,
                request = BookPageRequest(
                    userId = activeUid,
                    generation = generation,
                    query = query,
                    isFirstPage = true,
                    queryPath = BookListingQueryBuilder.buildPagePath(
                        query = query,
                        userId = activeUid,
                        pageProbeLimit = PAGE_PROBE_LIMIT,
                    ),
                ),
            ).getOrThrow()
        }
        emitAll(
            cache.snapshots
                .map { state -> if (state.ownerUserId == activeUid) state.sliceFor(query).items else emptyList() }
                .distinctUntilChanged(),
        )
    }

    override fun refresh() {
        forceRefreshPending.set(true)
    }

    override suspend fun clearCache() {
        forceRefreshPending.set(false)
        cache.clearSession()
    }

    override suspend fun loadNextPage(): Result<Unit> = loadNextPage(BookListingsQuery())

    override suspend fun loadNextPage(query: BookListingsQuery): Result<Unit> = withContext(Dispatchers.IO) {
        val activeUid = runCatching { client.userId }.getOrNull()
            ?: return@withContext Result.failure(IllegalStateException("Supabase sign-in required"))
        val generation = cache.ensureSession(activeUid)
        val sliceState = cache.sliceStateFor(activeUid, query)
        if (!sliceState.pagination.hasMore) return@withContext Result.success(Unit)
        if (BookListingQueryBuilder.usesKeysetPagination(query) && sliceState.cursor == null) {
            return@withContext Result.success(Unit)
        }

        val queryPath = BookListingQueryBuilder.buildPagePath(
            query = query,
            userId = activeUid,
            pageProbeLimit = PAGE_PROBE_LIMIT,
            cursor = sliceState.cursor,
            offset = sliceState.loadedServerRows,
        )

        fetchBookPage(
            client = client,
            cache = cache,
            request = BookPageRequest(
                userId = activeUid,
                generation = generation,
                query = query,
                isFirstPage = false,
                queryPath = queryPath,
            ),
        )
    }

    override suspend fun getListingById(id: String): Result<BookListing?> = withContext(Dispatchers.IO) {
        val activeUid = runCatching { client.userId }.getOrNull()
            ?: return@withContext Result.failure(IllegalStateException("Supabase sign-in required"))
        val listingId = runCatching { uuid(id) }.getOrNull()
            ?: return@withContext Result.success(null)
        val generation = cache.ensureSession(activeUid)
        cache.getCached(activeUid, listingId)?.let { return@withContext Result.success(it) }

        val seq = cache.allocateMutationSeq()
        try {
            val row = client.table("book_listings?select=*&id=eq.${urlEncode(listingId)}")
                .jsonArray.singleOrNull()?.jsonObject ?: return@withContext Result.success(null)
            val mapped = row.toBookListing()
            cache.reconcileMutation(
                generation = generation,
                userId = activeUid,
                mutationSeq = seq,
                listing = mapped,
                rawCreatedAtIso = row.string("created_at"),
                detailOnly = true,
            )
            Result.success(mapped)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: SupabaseHttpException) {
            val authRevoked = error.status == HttpURLConnection.HTTP_UNAUTHORIZED ||
                error.status == HttpURLConnection.HTTP_FORBIDDEN
            if (authRevoked) {
                cache.clearSession()
            }
            Result.failure(error)
        } catch (error: IOException) {
            Result.failure(error)
        } catch (error: IllegalStateException) {
            Result.failure(error)
        } catch (error: SerializationException) {
            Result.failure(error)
        }
    }

    override suspend fun saveListing(listing: BookListing): Result<Unit> = withContext(Dispatchers.IO) {
        suspendResult {
            val uid = client.userId
            val generation = cache.ensureSession(uid)
            val mutationSeq = cache.allocateMutationSeq()
            val listingId = uuid(listing.id)
            val cached = cache.getCached(uid, listingId)

            val (exists, oldImagePath) = if (cached != null && listing.photoUri == null) {
                check(cached.ownerUid == uid) { "Only the listing owner can edit it" }
                true to cached.imagePath
            } else {
                val query = "book_listings?select=owner_user_id,image_path&id=eq.${urlEncode(listingId)}"
                val existing = client.table(query).jsonArray.singleOrNull()?.jsonObject
                if (existing != null) {
                    check(existing.string("owner_user_id") == uid) { "Only the listing owner can edit it" }
                }
                (existing != null) to existing?.string("image_path")
            }

            val newlyUploadedPath = listing.photoUri?.let { uri ->
                val (bytes, mimeType) = imageReader(uri)
                val extension = imageExtensionFor(mimeType)
                val objectPath = "$uid/$listingId/${UUID.randomUUID()}.$extension"
                client.uploadStorageObject(BUCKET_NAME, objectPath, bytes, mimeType)
                objectPath
            }
            val finalImagePath = newlyUploadedPath ?: listing.imagePath ?: oldImagePath
            val payload = buildListingPayload(listing, listingId, uid, finalImagePath, !exists)

            val returnedRow = try {
                val response = if (exists) {
                    client.patchTable("book_listings?id=eq.${urlEncode(listingId)}", payload)
                } else {
                    client.insertTable("book_listings", payload)
                }
                val array = response as? JsonArray
                if (exists && array != null && array.isEmpty()) {
                    throw SupabaseHttpException(
                        status = HttpURLConnection.HTTP_FORBIDDEN,
                        message = "No permission to update this listing",
                    )
                }
                array?.firstOrNull() as? JsonObject ?: response as? JsonObject
            } catch (rejected: SupabaseHttpException) {
                if (newlyUploadedPath != null && rejected.isConfirmedClientRejection()) {
                    withContext(NonCancellable) {
                        deleteBookStorageBestEffort(client, newlyUploadedPath)
                    }
                }
                throw rejected
            }
            if (!exists) analytics.track(AnalyticsEvent.BOOK_LISTING_CREATED)

            if (newlyUploadedPath != null && !oldImagePath.isNullOrBlank() && oldImagePath != newlyUploadedPath) {
                withContext(NonCancellable) {
                    withTimeoutOrNull(POST_COMMIT_CLEANUP_TIMEOUT_MS) {
                        deleteBookStorageBestEffort(client, oldImagePath)
                    }
                }
            }

            val fallback = (cached ?: listing.copy(id = listingId, ownerUid = uid)).copy(
                title = listing.title.trim(),
                subject = listing.subject.trim(),
                condition = listing.condition,
                dealType = listing.dealType,
                priceVnd = if (listing.dealType == BookDealType.SALE) listing.priceVnd else null,
                description = listing.description.trim(),
                sellerName = listing.sellerName.trim(),
                contact = listing.contact.trim(),
                imagePath = finalImagePath,
                photoUrl = buildPublicPhotoUrl(finalImagePath),
                photoUri = null,
                status = listing.status,
            )
            val reconciled = returnedRow?.toBookListingWithFallback(fallback) ?: fallback

            cache.reconcileMutation(
                generation = generation,
                userId = uid,
                mutationSeq = mutationSeq,
                listing = reconciled,
                rawCreatedAtIso = returnedRow?.string("created_at"),
            )
            Unit
        }
    }

    override suspend fun updateStatus(id: String, status: BookListingStatus): Result<Unit> = withContext(Dispatchers.IO) {
        suspendResult {
            val uid = client.userId
            val generation = cache.ensureSession(uid)
            val mutationSeq = cache.allocateMutationSeq()
            val listingId = uuid(id)
            val payload = buildJsonObject {
                put("status", status.name)
                // shortcut: server trigger for updated_at deferred to P06 after DB approval; never used for ordering.
                put("updated_at", Instant.now().toString())
            }
            val response = client.patchTable("book_listings?id=eq.${urlEncode(listingId)}", payload)
            val rows = response as? JsonArray
            if (rows != null && rows.isEmpty()) {
                throw SupabaseHttpException(
                    status = HttpURLConnection.HTTP_FORBIDDEN,
                    message = "No permission to update this listing",
                )
            }
            val returnedRow = rows?.firstOrNull() as? JsonObject ?: response as? JsonObject
            val existingCached = cache.getCached(uid, listingId)
            val baseFallback = (existingCached ?: emptyStatusFallback(listingId, uid, status))
                .copy(status = status)
            val reconciled = returnedRow?.toBookListingWithFallback(baseFallback)
                ?: existingCached?.copy(status = status)
            if (reconciled != null) {
                cache.reconcileMutation(
                    generation = generation,
                    userId = uid,
                    mutationSeq = mutationSeq,
                    listing = reconciled,
                    rawCreatedAtIso = returnedRow?.string("created_at"),
                )
            }
            Unit
        }
    }

    override suspend fun deleteListing(id: String): Result<Unit> = withContext(Dispatchers.IO) {
        suspendResult {
            val uid = client.userId
            val generation = cache.ensureSession(uid)
            val mutationSeq = cache.allocateMutationSeq()
            val listingId = uuid(id)
            val cached = cache.getCached(uid, listingId)

            val imagePathToDelete = if (cached != null && cached.imagePath.isNullOrBlank()) {
                check(cached.ownerUid == uid) { "Only the listing owner can delete it" }
                client.deleteTable("book_listings?id=eq.${urlEncode(listingId)}")
                null
            } else {
                val query = "book_listings?select=owner_user_id,image_path&id=eq.${urlEncode(listingId)}"
                val existing = client.table(query).jsonArray.singleOrNull()?.jsonObject
                if (existing != null) {
                    check(existing.string("owner_user_id") == uid) { "Only the listing owner can delete it" }
                    client.deleteTable("book_listings?id=eq.${urlEncode(listingId)}")
                    existing.string("image_path")
                } else {
                    cached?.imagePath
                }
            }

            if (!imagePathToDelete.isNullOrBlank()) {
                withContext(NonCancellable) {
                    withTimeoutOrNull(POST_COMMIT_CLEANUP_TIMEOUT_MS) {
                        deleteBookStorageBestEffort(client, imagePathToDelete)
                    }
                }
            }

            cache.reconcileMutation(
                generation = generation,
                userId = uid,
                mutationSeq = mutationSeq,
                deleteId = listingId,
            )
            Unit
        }
    }

    companion object {
        const val BUCKET_NAME = "book_listings"
        const val PAGE_SIZE = 25
        private const val PAGE_PROBE_LIMIT = 26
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
            // shortcut: server trigger for updated_at deferred to P06 after DB approval; never used for ordering.
            put("updated_at", Instant.now().toString())
        }

        internal fun validateImageBytes(bytes: ByteArray): Pair<ByteArray, String> {
            require(bytes.size <= MAX_PHOTO_BYTES) { "Image exceeds maximum allowed size (5 MB)" }
            require(bytes.size >= 12) { "File is too small to be a valid image" }

            val mimeType = when {
                bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() && bytes[2] == 0xFF.toByte() -> "image/jpeg"

                bytes[0] == 0x89.toByte() &&
                    bytes[1] == 0x50.toByte() &&
                    bytes[2] == 0x4E.toByte() &&
                    bytes[3] == 0x47.toByte() -> "image/png"

                bytes[0] == 'R'.code.toByte() &&
                    bytes[1] == 'I'.code.toByte() &&
                    bytes[2] == 'F'.code.toByte() &&
                    bytes[3] == 'F'.code.toByte() &&
                    bytes[8] == 'W'.code.toByte() &&
                    bytes[9] == 'E'.code.toByte() &&
                    bytes[10] == 'B'.code.toByte() &&
                    bytes[11] == 'P'.code.toByte() -> "image/webp"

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

private data class BookPageRequest(
    val userId: String,
    val generation: Long,
    val query: BookListingsQuery,
    val isFirstPage: Boolean,
    val queryPath: String,
)

private suspend fun fetchBookPage(
    client: SupabaseRestClient,
    cache: BookListingCacheStore,
    request: BookPageRequest,
): Result<Unit> = cache.singleFlightPage(
    request.generation,
    request.userId,
    request.query,
    request.isFirstPage,
) { fence ->
    withContext(Dispatchers.IO) {
        if (!request.isFirstPage) {
            cache.setLoadingMore(fence.generation, request.userId, request.query, loading = true, failed = false)
        }
        try {
            val rawRows = client.table(request.queryPath).jsonArray
            val hasMore = rawRows.size > SupabaseBookListingRepository.PAGE_SIZE
            val mapped = rawRows.take(SupabaseBookListingRepository.PAGE_SIZE).map { element ->
                val obj = element.jsonObject
                CachedBookPageItem(
                    listing = obj.toBookListing(),
                    rawCreatedAtIso = obj.string("created_at").orEmpty(),
                )
            }
            cache.applyPage(fence, request.userId, request.query, mapped, hasMore, replace = request.isFirstPage)
            Result.success(Unit)
        } catch (cancelled: CancellationException) {
            if (!request.isFirstPage) {
                cache.setLoadingMore(fence.generation, request.userId, request.query, loading = false, failed = false)
            }
            throw cancelled
        } catch (error: SupabaseHttpException) {
            val authRevoked =
                error.status == HttpURLConnection.HTTP_UNAUTHORIZED ||
                    error.status == HttpURLConnection.HTTP_FORBIDDEN
            if (authRevoked) {
                cache.clearSession()
            } else if (!request.isFirstPage) {
                cache.setLoadingMore(fence.generation, request.userId, request.query, loading = false, failed = true)
            }
            Result.failure(error)
        } catch (error: IOException) {
            if (!request.isFirstPage) {
                cache.setLoadingMore(fence.generation, request.userId, request.query, loading = false, failed = true)
            }
            Result.failure(error)
        } catch (error: IllegalStateException) {
            if (!request.isFirstPage) {
                cache.setLoadingMore(fence.generation, request.userId, request.query, loading = false, failed = true)
            }
            Result.failure(error)
        } catch (error: SerializationException) {
            if (!request.isFirstPage) {
                cache.setLoadingMore(fence.generation, request.userId, request.query, loading = false, failed = true)
            }
            Result.failure(error)
        }
    }
}

private suspend fun deleteBookStorageBestEffort(client: SupabaseRestClient, path: String) {
    try {
        client.deleteStorageObject(SupabaseBookListingRepository.BUCKET_NAME, path, ignoreNotFound = true)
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

private fun imageExtensionFor(mimeType: String): String = when (mimeType) {
    "image/png" -> "png"
    "image/webp" -> "webp"
    else -> "jpg"
}

private fun emptyStatusFallback(id: String, uid: String, status: BookListingStatus) = BookListing(
    id = id,
    title = "",
    subject = "",
    condition = BookCondition.GOOD,
    dealType = BookDealType.SALE,
    priceVnd = null,
    description = "",
    sellerName = "",
    contact = "",
    ownerUid = uid,
    status = status,
)

private fun buildPublicPhotoUrl(imagePath: String?): String? = imagePath?.takeIf { it.isNotBlank() }?.let {
    "${BuildConfig.SUPABASE_URL}/storage/v1/object/public/${SupabaseBookListingRepository.BUCKET_NAME}/$it"
}

private fun JsonObject.parseEpochOrDefault(key: String, defaultValue: Long): Long = string(key)?.let { raw ->
    runCatching { parseSupabaseTimestamp(raw).toEpochMilli() }.getOrNull()
} ?: defaultValue

private inline fun <reified T : Enum<T>> JsonObject.parseEnumOrDefault(
    key: String,
    fallback: T,
): T = string(key)?.let { raw ->
    runCatching { enumValueOf<T>(raw) }.getOrNull()
} ?: fallback

private fun JsonObject.toBookListing(): BookListing {
    val imagePath = string("image_path")
    val createdAtMillis = parseEpochOrDefault("created_at", System.currentTimeMillis())
    val updatedAtMillis = parseEpochOrDefault("updated_at", createdAtMillis)

    return BookListing(
        id = requireNotNull(string("id")),
        title = string("title").orEmpty(),
        subject = string("subject").orEmpty(),
        condition = parseEnumOrDefault("condition", BookCondition.GOOD),
        dealType = parseEnumOrDefault("deal_type", BookDealType.SALE),
        priceVnd = (get("price_vnd") as? JsonPrimitive)?.longOrNull,
        description = string("description").orEmpty(),
        sellerName = string("seller_name").orEmpty(),
        contact = string("contact").orEmpty(),
        ownerUid = string("owner_user_id").orEmpty(),
        photoUrl = buildPublicPhotoUrl(imagePath),
        status = parseEnumOrDefault("status", BookListingStatus.AVAILABLE),
        createdAt = createdAtMillis,
        imagePath = imagePath,
        updatedAt = updatedAtMillis,
    )
}

private fun JsonObject.toBookListingWithFallback(fallback: BookListing): BookListing {
    val imagePath = if (containsKey("image_path")) string("image_path") else fallback.imagePath
    val createdAtMillis = parseEpochOrDefault("created_at", fallback.createdAt)
    val updatedAtMillis = parseEpochOrDefault("updated_at", createdAtMillis)
    val dealType = parseEnumOrDefault("deal_type", fallback.dealType)
    val parsedPrice = (get("price_vnd") as? JsonPrimitive)?.longOrNull
    val resolvedPrice = if (dealType == BookDealType.EXCHANGE) null else parsedPrice ?: fallback.priceVnd

    return BookListing(
        id = string("id") ?: fallback.id,
        title = string("title") ?: fallback.title,
        subject = string("subject") ?: fallback.subject,
        condition = parseEnumOrDefault("condition", fallback.condition),
        dealType = dealType,
        priceVnd = resolvedPrice,
        description = string("description") ?: fallback.description,
        sellerName = string("seller_name") ?: fallback.sellerName,
        contact = string("contact") ?: fallback.contact,
        ownerUid = string("owner_user_id") ?: fallback.ownerUid,
        photoUrl = buildPublicPhotoUrl(imagePath),
        photoUri = null,
        status = parseEnumOrDefault("status", fallback.status),
        createdAt = createdAtMillis,
        imagePath = imagePath,
        updatedAt = updatedAtMillis,
    )
}
