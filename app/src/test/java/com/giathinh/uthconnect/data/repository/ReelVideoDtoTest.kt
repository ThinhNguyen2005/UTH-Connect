package com.giathinh.uthconnect.data.repository

import com.giathinh.uthconnect.domain.model.ReelSourceMetadata
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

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

    @Test fun `created at preserves the instant for Supabase timestamps with offsets`() {
        val dto = json.decodeFromString<ReelVideoDto>(row)
        val expected = Instant.parse("2026-11-28T01:30:45.123456Z")

        val utc = dto.copy(createdAt = "2026-11-28T01:30:45.123456+00:00").toDomain(null)
        val local = dto.copy(createdAt = "2026-11-28T08:30:45.123456+07:00").toDomain(null)

        assertEquals(expected, utc.createdAt)
        assertEquals(expected, local.createdAt)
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

    @Test fun `direct https url maps and rejects insecure direct video urls`() {
        val httpsJson = """
            {
                "id": "r-direct",
                "youtube_video_id": "dQw4w9WgXcQ",
                "title": "Direct MP4",
                "direct_video_url": " https://cdn.example/reels/clip.mp4 ",
                "created_at": "2026-11-28T00:00:00Z"
            }
        """.trimIndent()
        val direct = json.decodeFromString<ReelVideoDto>(httpsJson).toDomain(null)
        assertEquals("https://cdn.example/reels/clip.mp4", direct.playableDirectUrl)
        assertTrue(direct.hasPlayableSource)

        val unsafe = direct.copy(directVideoUrl = "http://insecure.example/clip.mp4")
        assertEquals(null, unsafe.playableDirectUrl)
        assertEquals("https://www.youtube.com/watch?v=dQw4w9WgXcQ", unsafe.shareableUrl)

        val fallbackShare = direct.copy(youtubeVideoId = "invalid")
        assertTrue(fallbackShare.hasPlayableSource)
        assertEquals("https://cdn.example/reels/clip.mp4", fallbackShare.shareableUrl)
    }

    @Test fun `youtube id only row uses auto metadata when blank and db override when present`() {
        val idOnlyJson = """
            {
                "id": "r-auto",
                "youtube_video_id": "naeaYcV18wc",
                "title": "",
                "created_at": "2026-12-08T00:00:00Z"
            }
        """.trimIndent()
        val domain = json.decodeFromString<ReelVideoDto>(idOnlyJson).toDomain(null)
        val youtubeMeta = ReelSourceMetadata(
            title = "Build adaptive layouts with Grid and FlexBox in Jetpack Compose",
            authorName = "Android Developers",
            authorAvatarUrl = "https://yt3.ggpht.com/android-dev-logo=s900",
        )
        assertEquals(
            "Build adaptive layouts with Grid and FlexBox in Jetpack Compose",
            domain.effectiveTitle(youtubeMeta),
        )
        assertEquals("Android Developers", domain.effectiveAuthorName(youtubeMeta))

        val overridden = domain.copy(title = "UTH Custom Title", authorName = "CLB IT UTH")
        assertEquals("UTH Custom Title", overridden.effectiveTitle(youtubeMeta))
        assertEquals("CLB IT UTH", overridden.effectiveAuthorName(youtubeMeta))
    }
}
