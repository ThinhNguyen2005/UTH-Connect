package com.giathinh.uthconnect.data.repository

import com.giathinh.uthconnect.BuildConfig
import com.giathinh.uthconnect.core.util.ImageCompressor
import com.giathinh.uthconnect.domain.model.AnnouncementAudience
import com.giathinh.uthconnect.domain.model.AnnouncementCoverImage
import com.giathinh.uthconnect.domain.model.AnnouncementDraft
import com.giathinh.uthconnect.domain.model.AnnouncementRecipient
import com.giathinh.uthconnect.domain.repository.AnnouncementPublishingRepository
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import javax.inject.Inject

private const val SUMMARY_LENGTH = 240
private const val MEDIA_UPLOADS_BUCKET = "media_uploads"
private const val STORAGE_BAD_REQUEST = 400
private const val STORAGE_CONFLICT = 409

class SupabaseAnnouncementPublishingRepository @Inject constructor(
    private val client: SupabaseRestClient,
) : AnnouncementPublishingRepository {
    override suspend fun findRecipient(identifier: String): Result<AnnouncementRecipient?> = suspendResult {
        val expectedUserId = client.userId
        val rows = client.rpc(
            "find_announcement_recipient",
            buildJsonObject { put("p_identifier", identifier) },
            expectedUserId = expectedUserId,
        ).jsonArray
        check(rows.size <= 1) { "Mã tra cứu khớp nhiều người nhận" }
        rows.singleOrNull()?.jsonObject?.let { row ->
            AnnouncementRecipient(
                id = requireNotNull(row.string("id")),
                displayName = row.string("display_name").orEmpty(),
                studentId = row.string("student_id"),
            )
        }
    }

    override suspend fun publish(draft: AnnouncementDraft, author: String): Result<Unit> = suspendResult {
        val expectedUserId = client.userId
        require(draft.coverImage == null || draft.audience == AnnouncementAudience.Campus)
        val imageUrl = draft.coverImage?.let { uploadCover(it, expectedUserId) }
        client.insertTableMinimal(
            "notifications",
            announcementInsertBody(draft, author, imageUrl),
            expectedUserId = expectedUserId,
        )
    }

    private suspend fun uploadCover(cover: AnnouncementCoverImage, expectedUserId: String): String {
        require(cover.bytes.size <= ImageCompressor.MAX_BYTES && isValidWebpImage(cover.bytes))
        val path = "${uuid(expectedUserId)}/${cover.id}.webp"
        try {
            client.uploadStorageObject(
                bucket = MEDIA_UPLOADS_BUCKET,
                path = path,
                bytes = cover.bytes,
                contentType = "image/webp",
                expectedUserId = expectedUserId,
            )
        } catch (error: SupabaseHttpException) {
            // A retry after a failed insert reuses the object for this exact cover selection.
            if (!error.isDuplicateCover()) throw error
        }
        return "${BuildConfig.SUPABASE_URL.trimEnd('/')}/storage/v1/object/public/$MEDIA_UPLOADS_BUCKET/$path"
    }
}

internal fun announcementInsertBody(draft: AnnouncementDraft, author: String, imageUrl: String?) = buildJsonObject {
    val recipient = when (val audience = draft.audience) {
        AnnouncementAudience.Campus -> JsonNull
        is AnnouncementAudience.Personal -> JsonPrimitive(uuid(audience.recipient.id))
    }
    put("title", draft.title)
    val summary = draft.summary?.trim()?.takeIf {
        draft.audience == AnnouncementAudience.Campus && it.isNotEmpty()
    }
    put("summary", summary ?: draft.content.take(SUMMARY_LENGTH))
    put("content", draft.content)
    put("category", draft.category.name)
    put("author", author)
    put("user_id", recipient)
    put("recipient_id", recipient)
    if (imageUrl != null) put("image_url", imageUrl)
}

private fun SupabaseHttpException.isDuplicateCover(): Boolean {
    val msg = message.orEmpty()
    val matchesMessage = msg.contains("already exists", ignoreCase = true) ||
        msg.contains("Duplicate", ignoreCase = true) ||
        msg.contains("ResourceAlreadyExists", ignoreCase = true) ||
        msg.contains("KeyAlreadyExists", ignoreCase = true)
    val details = if (status == STORAGE_BAD_REQUEST && !matchesMessage) {
        runCatching { Json.parseToJsonElement(msg).jsonObject }.getOrNull()
    } else {
        null
    }
    val matchesJson = (details?.string("code") ?: details?.string("error")) in
        setOf("Duplicate", "ResourceAlreadyExists", "KeyAlreadyExists")
    return status == STORAGE_CONFLICT || (status == STORAGE_BAD_REQUEST && (matchesMessage || matchesJson))
}
