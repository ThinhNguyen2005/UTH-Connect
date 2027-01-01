package com.giathinh.uthconnect.presentation.rideshare.match

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.net.URI

class RideTripShareTest {
    @Test
    fun shareOnlyExposesTokenInFragment() {
        val token = "01fe".repeat(16)
        val url = URI.create(RideTripShare.link("https://example.org/", token))
        assertEquals("/trip", url.path)
        assertNull(url.query)
        assertEquals(token, url.fragment)
    }

    @Test
    fun neverForwardUnexpectedContentToShareSheet() {
        assertNull(RideTripShare.link("https://example.org", ""))
        assertNull(RideTripShare.link("https://example.org", "a".repeat(64) + "?pickup=private"))
    }
}
