package com.giathinh.uthconnect.data.repository

import com.giathinh.uthconnect.core.util.parseSupabaseTimestamp
import com.giathinh.uthconnect.domain.model.Announcement
import com.giathinh.uthconnect.domain.model.AnnouncementAttachment
import com.giathinh.uthconnect.domain.model.AnnouncementBlock
import com.giathinh.uthconnect.domain.model.AnnouncementCategory
import com.giathinh.uthconnect.domain.model.AnnouncementCursor
import com.giathinh.uthconnect.domain.model.AnnouncementDetail
import com.giathinh.uthconnect.domain.model.AnnouncementPage
import com.giathinh.uthconnect.domain.model.HomeBanner
import com.giathinh.uthconnect.domain.model.HomeFeed
import com.giathinh.uthconnect.domain.model.NotificationCategory
import com.giathinh.uthconnect.domain.model.PostNotification
import com.giathinh.uthconnect.domain.repository.AnnouncementRepository
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

private val announcementZone = ZoneId.of("Asia/Ho_Chi_Minh")
private const val HOME_BANNER_LIMIT = 5

internal fun PostNotification.asAnnouncement() = Announcement(
    id = id,
    category = when (category) {
        NotificationCategory.ACADEMIC, NotificationCategory.EXAMINATION -> AnnouncementCategory.TRAINING
        NotificationCategory.TUITION -> AnnouncementCategory.TUITION
        NotificationCategory.ACTIVITIES -> AnnouncementCategory.YOUTH_UNION
        else -> AnnouncementCategory.STUDENT_AFFAIRS
    },
    title = title,
    summary = summary.ifBlank { null },
    publisher = author,
    publishedAt = Instant.ofEpochMilli(publishedAt).atZone(announcementZone).toLocalDateTime(),
    imageUrl = imageUrl,
    isPinned = isPinned,
)

internal fun PostNotification.toAnnouncementDetail(): AnnouncementDetail {
    val announcement = asAnnouncement()
    val body = content.takeIf(String::isNotBlank)
    // Android publishing derives the summary from the opening of the body.
    val lead = summary.trim().takeIf { it.isNotEmpty() && body?.trimStart()?.startsWith(it) != true }
    return AnnouncementDetail(
        id = announcement.id,
        category = announcement.category,
        title = announcement.title,
        publisher = announcement.publisher,
        publishedAt = announcement.publishedAt,
        lead = lead,
        blocks = body?.let { listOf(AnnouncementBlock.Paragraph(it)) }.orEmpty(),
        imageUrl = imageUrl,
        attachmentUrl = attachmentUrl,
        isPinned = isPinned,
        isCampusWide = isCampusWide,
        attachments = attachmentUrl?.let { url ->
            listOf(AnnouncementAttachment(url.substringAfterLast('/'), "", url = url))
        }.orEmpty(),
    )
}

@Singleton
class SupabaseAnnouncementRepository @Inject constructor(
    private val client: SupabaseRestClient,
    badgeChanges: SupabaseNotificationBadgeChanges,
) : AnnouncementRepository {
    override val campusAnnouncementChanges = badgeChanges.campusAnnouncementChanges

    override suspend fun homeFeed(): Result<HomeFeed> = suspendResult {
        val notices = client.table(
            "notifications?select=*&user_id=is.null&recipient_id=is.null&" +
                "order=is_pinned.desc,published_at.desc&limit=50",
        )
            .jsonArray.map { it.jsonObject.toUniversityNotification() }
        HomeFeed(
            banners = notices.filter { it.isPinned }.take(HOME_BANNER_LIMIT).map { HomeBanner(it.asAnnouncement()) },
            latest = notices.map { it.asAnnouncement() },
        )
    }

    override suspend fun campusAnnouncements(
        query: String,
        after: AnnouncementCursor?,
    ): Result<AnnouncementPage> = suspendResult {
        val rows = client.table(campusAnnouncementPath(query, after)).jsonArray
        val page = rows.take(CAMPUS_ANNOUNCEMENT_PAGE_SIZE)
        val next = if (rows.size > CAMPUS_ANNOUNCEMENT_PAGE_SIZE) {
            val last = page.last().jsonObject
            AnnouncementCursor(
                publishedAt = parseSupabaseTimestamp(requireNotNull(last.string("published_at"))),
                id = requireNotNull(last.string("id")),
            )
        } else {
            null
        }
        AnnouncementPage(page.map { it.jsonObject.toUniversityNotification().asAnnouncement() }, next)
    }

    override suspend fun detail(id: String): Result<AnnouncementDetail?> = suspendResult {
        val notice = client.table("notifications?select=*&id=eq.${urlEncode(uuid(id))}&limit=1")
            .jsonArray.singleOrNull()?.jsonObject?.toUniversityNotification() ?: return@suspendResult null
        notice.toAnnouncementDetail()
    }

    override suspend fun setPinned(id: String, pinned: Boolean): Result<Unit> = suspendResult {
        val expectedUserId = client.userId
        val rows = client.patchTable(
            "notifications?id=eq.${urlEncode(uuid(id))}&user_id=is.null&recipient_id=is.null&select=id",
            buildJsonObject { put("is_pinned", pinned) },
            expectedUserId = expectedUserId,
        ).jsonArray
        check(rows.size == 1) { "Announcement pin was not updated" }
    }
}
