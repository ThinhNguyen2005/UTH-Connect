package com.giathinh.uthconnect.data.repository

import com.giathinh.uthconnect.domain.model.AnnouncementCursor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.URLDecoder
import java.time.Instant

class CampusAnnouncementQueryTest {
    @Test
    fun `archive restricts notifications to the campus and uses a stable page order`() {
        val query = campusAnnouncementPath("", null).substringAfter('?').split('&').toSet()

        assertTrue("user_id=is.null" in query)
        assertTrue("recipient_id=is.null" in query)
        assertTrue("order=published_at.desc,id.desc" in query)
        assertTrue("limit=21" in query)
    }

    @Test
    fun `search is literal and combines with the timestamp and id cursor`() {
        val id = "00000000-0000-0000-0000-000000000001"
        val date = "2026-12-08T08:00:00.123456Z"
        val search = "UTH (A*), \"B\" & fee"

        val path = campusAnnouncementPath(search, AnnouncementCursor(Instant.parse(date), id))
        val filter = URLDecoder.decode(path.substringAfter("&and="), Charsets.UTF_8.name())
        val pattern = """"UTH \\(A\\*\\), \"B\" & fee""""

        val searchFilter = "or(title.imatch.$pattern,author.imatch.$pattern)"
        val cursorFilter = """or(published_at.lt."$date",and(published_at.eq."$date",id.lt.$id))"""
        assertEquals("($searchFilter,$cursorFilter)", filter)
        assertEquals(5, path.count { it == '&' })
    }
}
