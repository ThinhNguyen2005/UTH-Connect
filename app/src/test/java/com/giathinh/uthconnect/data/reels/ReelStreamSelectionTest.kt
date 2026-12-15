package com.giathinh.uthconnect.data.reels

import com.giathinh.uthconnect.domain.model.ReelSourceMetadata
import com.giathinh.uthconnect.presentation.reels.buildReelStreamCacheKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReelStreamSelectionTest {
    @Test
    fun prefersMp4VideoOnlyUpTo720pOver1080pPairedWithHighestM4aAudio() {
        val videoOnly = listOf(
            VideoStreamCandidate("https://cdn.example/v2160.mp4", height = 2160, isMp4 = true),
            VideoStreamCandidate("https://cdn.example/v1080.mp4", height = 1080, isMp4 = true),
            VideoStreamCandidate("https://cdn.example/v720.webm", height = 720, isMp4 = false),
            VideoStreamCandidate("https://cdn.example/v480.mp4", height = 480, isMp4 = true),
            VideoStreamCandidate("https://cdn.example/v720.mp4", height = 720, isMp4 = true),
        )
        val audio = listOf(
            AudioStreamCandidate("https://cdn.example/a160.webm", bitrate = 160_000, isM4a = false),
            AudioStreamCandidate("https://cdn.example/a128.m4a", bitrate = 128_000, isM4a = true),
            AudioStreamCandidate("https://cdn.example/a256.m4a", bitrate = 256_000, isM4a = true),
        )

        val selected = selectBestReelStream(videoOnly, muxed = emptyList(), audio = audio, expiresAtMs = 999L)
        assertEquals("https://cdn.example/v720.mp4", selected?.videoUrl)
        assertEquals("https://cdn.example/a256.m4a", selected?.audioUrl)
        assertEquals(999L, selected?.expiresAtMs)
    }

    @Test
    fun prefers720pMuxedSingleStreamOverSplitDash() {
        val videoOnly = listOf(
            VideoStreamCandidate("https://cdn.example/dash720.mp4", height = 720, isMp4 = true),
        )
        val audio = listOf(
            AudioStreamCandidate("https://cdn.example/a128.m4a", bitrate = 128_000, isM4a = true),
        )
        val muxed = listOf(
            VideoStreamCandidate("https://cdn.example/m360.mp4", height = 360, isMp4 = true),
            VideoStreamCandidate("https://cdn.example/m720.mp4", height = 720, isMp4 = true),
        )

        val selected = selectBestReelStream(videoOnly = videoOnly, muxed = muxed, audio = audio, expiresAtMs = 500L)
        assertEquals("https://cdn.example/m720.mp4", selected?.videoUrl)
        assertNull(selected?.audioUrl)
    }

    @Test
    fun fallsBackToMuxedStreamWhenAudioOrVideoOnlyUnavailable() {
        val muxed = listOf(
            VideoStreamCandidate("https://cdn.example/m360.mp4", height = 360, isMp4 = true),
            VideoStreamCandidate("https://cdn.example/m720.mp4", height = 720, isMp4 = true),
        )

        val selected = selectBestReelStream(
            videoOnly = emptyList(),
            muxed = muxed,
            audio = emptyList(),
            expiresAtMs = 500L,
        )
        assertEquals("https://cdn.example/m720.mp4", selected?.videoUrl)
        assertNull(selected?.audioUrl)
    }

    @Test
    fun returnsNullWhenNoPlayableHttpStreamsExist() {
        val selected = selectBestReelStream(
            videoOnly = listOf(
                VideoStreamCandidate(
                    url = "manifest://dash",
                    height = 1080,
                    isMp4 = true,
                    deliverySupported = false,
                ),
            ),
            muxed = emptyList(),
            audio = emptyList(),
            expiresAtMs = 100L,
        )
        assertNull(selected)
    }

    @Test
    fun parsesNumericHeightFromResolutionLabels() {
        assertEquals(1080, parseVideoHeight("1080p60"))
        assertEquals(720, parseVideoHeight("720p"))
        assertEquals(0, parseVideoHeight(null))
    }

    @Test
    fun buildsStableCacheKeyFromItagOrUrlFallback() {
        val keyA = buildReelStreamCacheKey(
            videoId = "wb8-3c1F57A",
            trackKind = "video",
            url = "https://rr2---sn-4g5ednsd.googlevideo.com/videoplayback?expire=123&itag=136&sig=abc",
        )
        val keyB = buildReelStreamCacheKey(
            videoId = "wb8-3c1F57A",
            trackKind = "video",
            url = "https://rr5---sn-abc.googlevideo.com/videoplayback?expire=999&itag=136&sig=xyz",
        )
        assertEquals("reel:wb8-3c1F57A:video:136", keyA)
        assertEquals(keyA, keyB)

        val fallbackKey = buildReelStreamCacheKey(
            videoId = "wb8-3c1F57A",
            trackKind = "audio",
            url = "https://cdn.example/stream.m4a?token=1",
        )
        val expectedToken = "https://cdn.example/stream.m4a".hashCode().toUInt().toString(16)
        assertEquals("reel:wb8-3c1F57A:audio:$expectedToken", fallbackKey)
    }

    @Test
    fun selectsHighestRankHttpsAvatarUrlAndNormalizesProtocolRelativeUrls() {
        val candidates = listOf(
            AvatarCandidate("http://insecure.example/avatar.jpg", height = 900, width = 900, resolutionRank = 3),
            AvatarCandidate("  ", height = 900, width = 900, resolutionRank = 3),
            AvatarCandidate("//yt3.ggpht.com/s48-c.jpg", height = 48, width = 48, resolutionRank = 1),
            AvatarCandidate("https://yt3.ggpht.com/s176-c.jpg", height = 176, width = 176, resolutionRank = 2),
            AvatarCandidate("//yt3.ggpht.com/s900-c.jpg", height = 900, width = 900, resolutionRank = 3),
        )
        assertEquals("https://yt3.ggpht.com/s900-c.jpg", selectBestAvatarUrl(candidates))
        assertNull(selectBestAvatarUrl(listOf(AvatarCandidate("http://bad.example/a.png", 100, 100, 3))))
    }

    @Test
    fun parsesOEmbedJsonSafelyAndAttachesMetadataToResolvedStream() {
        val parsed = parseOEmbedMetadata(
            """{"title":"  Adaptive Compose  ","author_name":"Android Developers","height":200}""",
        )
        assertEquals("Adaptive Compose", parsed?.title)
        assertEquals("Android Developers", parsed?.authorName)
        assertNull(parseOEmbedMetadata("not-json"))
        assertNull(parseOEmbedMetadata("   "))

        val resolved = selectBestReelStream(
            videoOnly = emptyList(),
            muxed = listOf(VideoStreamCandidate("https://cdn.example/m720.mp4", height = 720, isMp4 = true)),
            audio = emptyList(),
            expiresAtMs = 999L,
            metadata = parsed ?: ReelSourceMetadata(),
        )
        assertEquals("Adaptive Compose", resolved?.metadata?.title)
        assertEquals("Android Developers", resolved?.metadata?.authorName)
    }
}
