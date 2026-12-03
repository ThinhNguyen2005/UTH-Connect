package com.giathinh.uthconnect.data.repository

import com.giathinh.uthconnect.domain.model.AnnouncementAudience
import com.giathinh.uthconnect.domain.model.AnnouncementDraft
import com.giathinh.uthconnect.domain.model.AnnouncementRecipient
import com.giathinh.uthconnect.domain.repository.AnnouncementPublishingRepository
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import javax.inject.Inject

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
        val recipient = when (val audience = draft.audience) {
            AnnouncementAudience.Campus -> JsonNull
            is AnnouncementAudience.Personal -> JsonPrimitive(uuid(audience.recipient.id))
        }
        client.insertTableMinimal(
            "notifications",
            buildJsonObject {
                put("title", draft.title)
                put("summary", draft.content.take(SUMMARY_LENGTH))
                put("content", draft.content)
                put("category", draft.category.name)
                put("author", author)
                put("user_id", recipient)
                put("recipient_id", recipient)
            },
            expectedUserId = expectedUserId,
        )
    }

    private companion object {
        const val SUMMARY_LENGTH = 240
    }
}
