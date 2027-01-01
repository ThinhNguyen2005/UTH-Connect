package com.giathinh.uthconnect.data.repository

import com.giathinh.uthconnect.domain.model.AnnouncementBlock
import com.giathinh.uthconnect.domain.model.EventStatus
import com.giathinh.uthconnect.domain.model.ItemCategory
import com.giathinh.uthconnect.domain.model.ListingKind
import com.giathinh.uthconnect.domain.model.LostFoundListing
import com.giathinh.uthconnect.domain.model.NotificationCategory
import com.giathinh.uthconnect.domain.model.PostNotification
import com.giathinh.uthconnect.domain.model.TicketStatus
import com.giathinh.uthconnect.domain.model.UserRole
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class SupabaseMappersTest {
    @Test
    fun announcementDetailShowsTheBodyOnceWhenItsSummaryIsAnExcerpt() {
        val exact = announcementDetail(summary = "123", content = "123")
        val excerpt = announcementDetail(summary = "123", content = "123\n456")

        assertNull(exact.lead)
        assertEquals(listOf(AnnouncementBlock.Paragraph("123")), exact.blocks)
        assertNull(excerpt.lead)
        assertEquals(listOf(AnnouncementBlock.Paragraph("123\n456")), excerpt.blocks)
    }

    @Test
    fun announcementDetailKeepsAnIndependentOrStandaloneSummary() {
        val independent = announcementDetail(summary = "Overview", content = "Full schedule")
        val standalone = announcementDetail(summary = "Only the summary", content = "")

        assertEquals("Overview", independent.lead)
        assertEquals(listOf(AnnouncementBlock.Paragraph("Full schedule")), independent.blocks)
        assertEquals("Only the summary", standalone.lead)
        assertTrue(standalone.blocks.isEmpty())
    }

    private fun announcementDetail(summary: String, content: String) = PostNotification(
        id = "notice-1",
        title = "Participation schedule",
        summary = summary,
        content = content,
        category = NotificationCategory.GENERAL,
        author = "UTH",
        publishedAt = 0,
    ).toAnnouncementDetail()

    /** Verifies Supabase event status and timestamps map to the domain model. */
    @Test fun eventStatusAndTimestampMatchAndroidDomain() {
        for (status in EventStatus.entries) {
            val event = objectFromJson(
                """
                {
                  "id":"33333333-3333-4333-8333-333333333333",
                  "title":"Ngày hội UTH",
                  "organizer_id":"22222222-2222-4222-8222-222222222222",
                  "start_at":"2026-11-03T12:30:00+07:00",
                  "end_at":"2026-11-03T08:30:00+00:00",
                  "registration_deadline":"2026-11-03T05:00:00.123456+00:00",
                  "max_participants":100,
                  "current_registered":19,
                  "status":"${status.name}"
                }
            """,
            ).toDomainEvent()
            assertEquals(status, event.status)
            assertEquals(Instant.parse("2026-11-03T05:30:00Z").toEpochMilli(), event.startAt)
            assertEquals(Instant.parse("2026-11-03T08:30:00Z").toEpochMilli(), event.endAt)
            assertEquals(Instant.parse("2026-11-03T05:00:00.123456Z").toEpochMilli(), event.registrationDeadline)
            assertEquals(100, event.capacity)
            assertEquals(19, event.registeredCount)
            assertEquals("33333333-3333-4333-8333-333333333333", event.id)
        }
    }

    @Test
    fun noticeAndInboxTimestampsPreserveTheInstantAcrossOffsets() {
        val notice = objectFromJson(
            """
            {
              "id":"44444444-4444-4444-8444-444444444444",
              "published_at":"2026-12-03T04:00:00.922239+00:00",
              "created_at":"2026-12-03T10:30:00+07:00",
              "recipient_id":"11111111-1111-4111-8111-111111111111",
              "is_read":true
            }
            """,
        ).toUniversityNotification()
        val inbox = objectFromJson(
            """
            {
              "id":"55555555-5555-4555-8555-555555555555",
              "published_at":"2026-12-03T04:00:00.922239Z",
              "read_at":"2026-12-03T11:30:00.123+07:00"
            }
            """,
        ).toInboxNotification()

        assertEquals(Instant.parse("2026-12-03T04:00:00.922239Z").toEpochMilli(), notice.publishedAt)
        assertEquals(notice.publishedAt, inbox.publishedAt)
        assertEquals(Instant.parse("2026-12-03T03:30:00Z").toEpochMilli(), notice.readAt)
        assertEquals(Instant.parse("2026-12-03T04:30:00.123Z").toEpochMilli(), inbox.readAt)
    }

    /** Cột `campus` do quản trị nhập tay lộn xộn; mọi biến thể phải quy về nhãn chuẩn để bộ lọc khớp. */
    @Test fun eventCampusAliasesMapToCanonicalLabel() {
        val cases = mapOf(
            "CS3" to "Cơ sở 3",
            "3" to "Cơ sở 3",
            "cơ sở 3" to "Cơ sở 3",
            "cs2" to "Cơ sở 2",
            "ca 1" to "Cơ sở 1",
            "Cơ sở 1" to "Cơ sở 1",
            "Khu A" to "Khu A",
            "" to "",
        )
        for ((raw, expected) in cases) {
            val event = objectFromJson(
                """
                {
                  "id":"33333333-3333-4333-8333-333333333333",
                  "title":"Ngày hội UTH",
                  "start_at":"2026-11-03T12:30:00+07:00",
                  "end_at":"2026-11-03T15:30:00+07:00",
                  "campus":"$raw",
                  "status":"PUBLISHED"
                }
            """,
            ).toDomainEvent()
            assertEquals("campus '$raw'", expected, event.campus)
        }
    }

    /** Hạn đăng ký riêng phải giữ đúng mốc; cột null nghĩa là đăng ký đến khi sự kiện bắt đầu. */
    @Test fun eventRegistrationDeadlineMapsToMillisOrNull() {
        val deadline = objectFromJson(
            """
            {
              "id":"33333333-3333-4333-8333-333333333333",
              "title":"Ngày hội UTH",
              "start_at":"2026-11-03T12:30:00+07:00",
              "end_at":"2026-11-03T15:30:00+07:00",
              "registration_deadline":"2026-11-02T12:30:00+07:00",
              "status":"PUBLISHED"
            }
            """,
        ).toDomainEvent()
        assertEquals(
            Instant.parse("2026-11-02T05:30:00Z").toEpochMilli(),
            deadline.registrationDeadline,
        )

        val noDeadline = objectFromJson(
            """
            {
              "id":"33333333-3333-4333-8333-333333333333",
              "title":"Ngày hội UTH",
              "start_at":"2026-11-03T12:30:00+07:00",
              "end_at":"2026-11-03T15:30:00+07:00",
              "status":"PUBLISHED"
            }
            """,
        ).toDomainEvent()
        assertNull(noDeadline.registrationDeadline)
    }

    /** Verifies a valid profile maps its role and student fields. */
    @Test fun verifiedProfileMapsRolesAndStudentData() {
        for ((remote, expected) in listOf(
            "student" to UserRole.STUDENT,
            "organizer" to UserRole.ORGANIZER,
            "lecturer" to UserRole.STUDENT,
            "admin" to UserRole.ADMIN,
        )) {
            val profile = objectFromJson(
                """
                {
                  "student_id":"23510001",
                  "student_id_verified":true,
                  "email":"23510001@ut.edu.vn",
                  "display_name":"Sinh viên UTH",
                  "class_name":"CN23A",
                  "role":"$remote"
                }
            """,
            ).toDomainProfile()
            assertEquals(expected, profile.role)
            assertEquals("23510001", profile.studentId)
            assertEquals("CN23A", profile.className)
            assertEquals("", profile.major)
            assertTrue(profile.uthVerified)
        }
    }

    /** Rejects profiles without verified student identity data. */
    @Test fun unverifiedOrMissingStudentIdCannotBecomeAuthenticatedProfile() {
        for (input in listOf(
            """{"student_id":"23510001","student_id_verified":false,"role":"admin"}""",
            """{"student_id":null,"student_id_verified":true,"role":"student"}""",
            """{"student_id":"","student_id_verified":true,"role":"student"}""",
        )) {
            assertThrows(IllegalArgumentException::class.java) {
                objectFromJson(input).toDomainProfile()
            }
        }
    }

    /** Verifies ticket mapping includes its embedded event details. */
    @Test fun toDomainTicketMapsEmbeddedEventCorrectly() {
        val raw = """
            {
              "event_id": "33333333-3333-4333-8333-333333333333",
              "status": "REGISTERED",
              "events": {
                "id": "33333333-3333-4333-8333-333333333333",
                "title": "Hội thảo AI 2026",
                "location": "Hội trường A",
                "start_at": "2026-11-03T12:30:00+07:00",
                "organizer_name": "Đoàn Thanh niên",
                "seat_label": "Ghế B-12"
              }
            }
        """
        val ticket = objectFromJson(raw).toDomainTicket(
            studentId = "23510001",
            userId = "11111111-1111-4111-8111-111111111111",
            attendedEventIds = emptySet(),
        )
        assertNotNull(ticket)
        assertEquals("33333333-3333-4333-8333-333333333333:11111111-1111-4111-8111-111111111111", ticket?.id)
        assertEquals("23510001", ticket?.studentId)
        assertEquals("Hội thảo AI 2026", ticket?.eventTitle)
        assertEquals("Hội trường A", ticket?.eventLocation)
        assertEquals("03/11/2026 · 12:30", ticket?.eventStartsAt)
        assertEquals("Đoàn Thanh niên", ticket?.organizerName)
        assertEquals(TicketStatus.VALID, ticket?.status)
        assertEquals("", ticket?.fallbackCode)
        assertEquals("Ghế B-12", ticket?.seatLabel)
    }

    /** Verifies backend ticket statuses map to their distinct domain values. */
    @Test fun toDomainTicketDistinguishesStatuses() {
        val base = """
            {
              "event_id": "33333333-3333-4333-8333-333333333333",
              "events": { "title": "Sự kiện" }
            }
        """
        val eventId = "33333333-3333-4333-8333-333333333333"

        // Cancelled
        val cancelled = objectFromJson("""{"event_id":"$eventId","status":"CANCELLED","events":{"title":"T"}}""")
            .toDomainTicket("23510001", "uid-1", emptySet())
        assertEquals(TicketStatus.CANCELLED, cancelled?.status)
        assertEquals("", cancelled?.fallbackCode)

        // Checked in
        val checkedIn = objectFromJson("""{"event_id":"$eventId","status":"REGISTERED","events":{"title":"T"}}""")
            .toDomainTicket("23510001", "uid-1", setOf(eventId))
        assertEquals(TicketStatus.CHECKED_IN, checkedIn?.status)

        // Missing embedded event returns null
        val missingEvent = objectFromJson("""{"event_id":"$eventId","status":"REGISTERED"}""")
            .toDomainTicket("23510001", "uid-1", emptySet())
        assertNull(missingEvent)
    }

    /** Verifies completed or cancelled embedded events never stay VALID unless checked in. */
    @Test fun toDomainTicketRespectsEmbeddedEventStatus() {
        val eventId = "33333333-3333-4333-8333-333333333333"
        fun mapTicket(eventStatus: String, attended: Set<String> = emptySet()) = objectFromJson(
            """{"event_id":"$eventId","status":"REGISTERED","events":{"title":"T","status":"$eventStatus"}}""",
        ).toDomainTicket("23510001", "uid-1", attended)

        assertEquals(TicketStatus.EXPIRED, mapTicket("COMPLETED")?.status)
        assertEquals(TicketStatus.CHECKED_IN, mapTicket("COMPLETED", setOf(eventId))?.status)
        assertEquals(TicketStatus.CANCELLED, mapTicket("CANCELLED")?.status)
        assertEquals(TicketStatus.VALID, mapTicket("PUBLISHED")?.status)
    }

    @Test fun toDomainLostFoundListingMapsAllFieldsCorrectly() {
        val raw = """
            {
              "id": "33333333-3333-4333-8333-333333333333",
              "title": "Rơi chìa khóa xe máy",
              "description": "Chìa khóa smartkey Honda gắn móc gấu nâu tại bãi xe CS1",
              "kind": "LOST",
              "category": "PERSONAL_ITEMS",
              "location": "Bãi xe CS1",
              "date": "07/11/2026",
              "contact_name": "Nguyễn Minh Thắng",
              "contact_phone": "0901234567",
              "image_url": "https://example.supabase.co/storage/v1/object/public/lost-found/items/key.jpg",
              "is_resolved": true,
              "user_id": "user-uuid-123"
            }
        """
        val item = objectFromJson(raw).toDomainLostFoundListing()
        assertEquals("33333333-3333-4333-8333-333333333333", item.id)
        assertEquals("Rơi chìa khóa xe máy", item.title)
        assertEquals("Chìa khóa smartkey Honda gắn móc gấu nâu tại bãi xe CS1", item.description)
        assertEquals(ListingKind.LOST, item.kind)
        assertEquals(ItemCategory.PERSONAL_ITEMS, item.category)
        assertEquals("Bãi xe CS1", item.location)
        assertEquals("07/11/2026", item.date)
        assertEquals("Nguyễn Minh Thắng", item.contactName)
        assertEquals("0901234567", item.contactPhone)
        assertEquals("https://example.supabase.co/storage/v1/object/public/lost-found/items/key.jpg", item.imageUrl)
        assertTrue(item.isResolved)
        assertEquals("user-uuid-123", item.userId)
    }

    @Test fun lostFoundListingToJsonObjectSerializesCorrectly() {
        val domain = LostFoundListing(
            id = "33333333-3333-4333-8333-333333333333",
            title = "Nhặt được tai nghe",
            description = "Tai nghe Galaxy Buds trắng tại sảnh cơ sở 1",
            kind = ListingKind.FOUND,
            category = ItemCategory.ELECTRONICS,
            location = "Sảnh toà B, CS1",
            date = "07/11/2026",
            contactName = "Lê Văn B",
            contactPhone = "0987654321",
            imageUrl = "https://example.com/bud.jpg",
            isResolved = false,
        )
        val json = domain.toJsonObject(userId = "11111111-1111-4111-8111-111111111111")
        assertEquals("33333333-3333-4333-8333-333333333333", json.string("id"))
        assertEquals("Nhặt được tai nghe", json.string("title"))
        assertEquals("FOUND", json.string("kind"))
        assertEquals("ELECTRONICS", json.string("category"))
        assertEquals("https://example.com/bud.jpg", json.string("image_url"))
        assertEquals("11111111-1111-4111-8111-111111111111", json.string("user_id"))
        assertEquals(false, json.bool("is_resolved"))
    }

    @Test fun uuidAndUrlEncodingBehaveSafely() {
        val validId = "33333333-3333-4333-8333-333333333333"
        assertEquals(validId, uuid(validId))
        assertThrows(IllegalArgumentException::class.java) {
            uuid("invalid-not-a-uuid; DROP TABLE users;")
        }

        assertEquals("a%2Bb%26c%3Dd", urlEncode("a+b&c=d"))
        assertEquals("33333333-3333-4333-8333-333333333333", urlEncode(validId))
    }

    @Test fun incidentNotificationsMapTargetTypeToIncident() {
        for (type in listOf(
            "INCIDENT_SUBMITTED",
            "INCIDENT_STATUS_UPDATED",
            "INCIDENT_RESOLVED",
            "INCIDENT_REJECTED",
        )) {
            val mapped = objectFromJson(
                """
                {
                  "id":"44444444-4444-4444-8444-444444444444",
                  "recipient_id":"11111111-1111-4111-8111-111111111111",
                  "title":"Cập nhật báo cáo sự cố",
                  "content":"Phiếu INC-2026-000001 đã được tiếp nhận.",
                  "type":"$type",
                  "created_at":"2026-12-03T04:00:00Z"
                }
            """,
            ).toUniversityNotification()
            assertEquals("INCIDENT", mapped.targetType)
            assertNull(mapped.targetId)
        }
    }

    @Test fun dispatcherSyncedIncidentInboxPreservesIncidentTargetType() {
        val sourceId = "44444444-4444-4444-8444-444444444444"
        val inboxId = "55555555-5555-4555-8555-555555555555"
        val userId = "11111111-1111-4111-8111-111111111111"
        val source = objectFromJson(
            """
            {
              "id":"$sourceId",
              "recipient_id":"$userId",
              "title":"Cập nhật báo cáo sự cố",
              "content":"Phiếu INC-2026-000001 đã được khắc phục.",
              "type":"INCIDENT_RESOLVED",
              "created_at":"2026-12-03T04:00:00Z"
            }
        """,
        ).toUniversityNotification()
        val dispatcherInbox = objectFromJson(
            """
            {
              "id":"$inboxId",
              "recipient_id":"$userId",
              "title":"Cập nhật báo cáo sự cố",
              "summary":"",
              "content":"Phiếu INC-2026-000001 đã được khắc phục.",
              "category":"GENERAL",
              "author":"UTH Connect",
              "published_at":"2026-12-03T04:00:01Z",
              "target_type":"SYSTEM",
              "target_id":"$sourceId",
              "read_at":null,
              "source_table":"notifications",
              "source_id":"$sourceId"
            }
        """,
        ).toInboxNotification()

        val merged = source.mergeWithInbox(dispatcherInbox)
        assertEquals(inboxId, merged.id)
        assertEquals("notification_inbox", merged.sourceTable)
        assertEquals("INCIDENT", merged.targetType)
        assertNull(merged.targetId)

        for (nonIncidentType in listOf("SYSTEM", "HOUSING_APPROVED", "EVENT_REMINDER")) {
            val nonIncidentSource = objectFromJson(
                """
                {
                  "id":"$sourceId",
                  "recipient_id":"$userId",
                  "title":"Thông báo",
                  "content":"Nội dung thông báo.",
                  "type":"$nonIncidentType",
                  "created_at":"2026-12-03T04:00:00Z"
                }
            """,
            ).toUniversityNotification()
            val nonIncidentMerged = nonIncidentSource.mergeWithInbox(dispatcherInbox)
            assertEquals("SYSTEM", nonIncidentMerged.targetType)
            assertEquals(sourceId, nonIncidentMerged.targetId)
        }
    }

    @Test fun mergedPersonalNotificationsPreserveLinkedHousingAndEventIds() {
        val sourceId = "44444444-4444-4444-8444-444444444444"
        val targetId = "66666666-6666-4666-8666-666666666666"
        val inbox = objectFromJson(
            """
            {
              "id":"55555555-5555-4555-8555-555555555555",
              "target_type":"SYSTEM",
              "target_id":"$sourceId",
              "published_at":"2026-12-03T04:00:01Z"
            }
        """,
        ).toInboxNotification()

        val types = mapOf(
            "HOUSING_APPROVED" to "HOUSING",
            "HOUSING_REJECTED" to "HOUSING",
            "EVENT_REMINDER" to "EVENT",
            "RIDE_SHARE" to "RIDE_SHARE",
        )
        for ((type, expectedTarget) in types) {
            val source = objectFromJson(
                """
                {
                  "id":"$sourceId",
                  "type":"$type",
                  "target_id":"$targetId",
                  "published_at":"2026-12-03T04:00:00Z"
                }
            """,
            ).toUniversityNotification()

            assertEquals(expectedTarget, source.targetType)
            assertEquals(targetId, source.mergeWithInbox(inbox).targetId)
            assertEquals(expectedTarget, source.mergeWithInbox(inbox).targetType)
        }
    }

    /**
     * Parses a JSON string literal into a [JsonObject] instance.
     */
    private fun objectFromJson(source: String): JsonObject = Json.parseToJsonElement(source) as JsonObject
}
