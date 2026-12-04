package com.giathinh.uthconnect.data.repository

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ReelVideoDtoTest {
    private val json = Json { ignoreUnknownKeys = true }
    private val row = """
        {
            "id": "r",
            "youtube_video_id": "M7lc1UVf-VE",
            "title": "Demo",
            "created_at": "2026-11-28T00:00:00Z",
            "like_count": 12,
            "reels_likes": [{"user_id": "me"}]
        }
    """.trimIndent()

    @Test fun `snake case fields and own like map without losing count`() {
        val reel = json.decodeFromString<ReelVideoDto>(row).toDomain("me")
        assertTrue(reel.isLiked)
        assertEquals(12L, reel.likeCount)
        assertEquals("", reel.description)
        assertEquals("9:16", reel.aspectRatio)
        assertEquals("https://www.youtube.com/watch?v=M7lc1UVf-VE", reel.watchUrl)
    }

    @Test fun `guest and another user cannot inherit liked state`() {
        val dto = json.decodeFromString<ReelVideoDto>(row)
        assertFalse(dto.toDomain(null).isLiked)
        assertFalse(dto.toDomain("someone-else").isLiked)
    }

    @Test fun `invalid video id cannot generate a URL`() {
        val reel = json.decodeFromString<ReelVideoDto>(row).copy(youtubeVideoId = "javascript:alert(1)").toDomain("me")
        assertFalse(reel.hasValidVideoId)
        assertEquals(null, reel.thumbnailUrl)
        assertThrows(IllegalArgumentException::class.java) { reel.watchUrl }
    }

    @Test fun `negative server count is rejected`() {
        assertThrows(IllegalArgumentException::class.java) {
            json.decodeFromString<ReelVideoDto>(row).copy(likeCount = -1).toDomain("me")
        }
    }

    @Test fun `author label fallback is used when author name is absent`() {
        val jsonStr = """
            {
                "id": "r2",
                "youtube_video_id": "M7lc1UVf-VE",
                "title": "Demo 2",
                "author_label": "UTH Media",
                "created_at": "2026-11-28T00:00:00Z"
            }
        """.trimIndent()
        val reel = json.decodeFromString<ReelVideoDto>(jsonStr).toDomain(null)
        assertEquals("UTH Media", reel.authorName)
        assertEquals(0L, reel.likeCount)
        assertEquals("9:16", reel.aspectRatio)
    }

    @Test fun `default fields are populated when optional keys omitted`() {
        val minJson = """
            {
                "id": "min",
                "youtube_video_id": "dQw4w9WgXcQ",
                "title": "Minimal",
                "created_at": "2026-11-28T00:00:00Z"
            }
        """.trimIndent()
        val reel = json.decodeFromString<ReelVideoDto>(minJson).toDomain(null)
        assertEquals("", reel.description)
        assertEquals("", reel.authorName)
        assertEquals(null, reel.campus)
        assertEquals("9:16", reel.aspectRatio)
        assertEquals(0, reel.sortOrder)
        assertEquals(0L, reel.likeCount)
        assertFalse(reel.isLiked)
    }

    @Test fun `repository result boundary rethrows cancellation`() = runTest {
        var cancelled = false
        try {
            suspendResult<Unit> { throw CancellationException("cancel") }
        } catch (_: CancellationException) {
            cancelled = true
        }
        assertTrue(cancelled)
    }
}
