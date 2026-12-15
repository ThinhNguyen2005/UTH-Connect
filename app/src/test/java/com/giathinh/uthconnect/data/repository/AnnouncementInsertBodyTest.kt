package com.giathinh.uthconnect.data.repository

import com.giathinh.uthconnect.domain.model.AnnouncementAudience
import com.giathinh.uthconnect.domain.model.AnnouncementDraft
import com.giathinh.uthconnect.domain.model.AnnouncementRecipient
import com.giathinh.uthconnect.domain.model.NotificationCategory
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test

class AnnouncementInsertBodyTest {
    private val campusDraft = AnnouncementDraft(
        title = "Exam schedule",
        content = "Check your exam room before arriving. ".repeat(10),
        category = NotificationCategory.GENERAL,
        audience = AnnouncementAudience.Campus,
    )

    @Test
    fun usesTheCustomSummaryForCampusAnnouncements() {
        val draft = campusDraft.copy(summary = "  Dates and rooms  ")
        val body = announcementInsertBody(draft, "UTH", null)

        assertEquals("Dates and rooms", body.getValue("summary").jsonPrimitive.content)
        assertEquals(draft.content, body.getValue("content").jsonPrimitive.content)
    }

    @Test
    fun derivesTheSummaryFromContentWhenNoCustomSummaryIsEntered() {
        for (summary in listOf(null, "", " \t\n ")) {
            val body = announcementInsertBody(campusDraft.copy(summary = summary), "UTH", null)

            assertEquals(campusDraft.content.take(240), body.getValue("summary").jsonPrimitive.content)
        }
    }

    @Test
    fun derivesTheSummaryFromContentForPersonalAnnouncements() {
        val recipient = AnnouncementRecipient("ad9d3ea4-9e06-405a-b46e-f6b823a35cac", "Student", null)
        val draft = campusDraft.copy(audience = AnnouncementAudience.Personal(recipient), summary = "Campus summary")
        val body = announcementInsertBody(draft, "UTH", null)

        assertEquals(draft.content.take(240), body.getValue("summary").jsonPrimitive.content)
    }
}
