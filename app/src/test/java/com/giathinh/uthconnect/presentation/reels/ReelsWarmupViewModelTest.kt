package com.giathinh.uthconnect.presentation.reels

import com.giathinh.uthconnect.domain.model.ReelLikeResult
import com.giathinh.uthconnect.domain.model.ReelSourceMetadata
import com.giathinh.uthconnect.domain.model.ReelVideo
import com.giathinh.uthconnect.domain.repository.ReelStreamResolver
import com.giathinh.uthconnect.domain.repository.ReelsRepository
import com.giathinh.uthconnect.domain.repository.ResolvedReelStream
import com.giathinh.uthconnect.testing.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class ReelsWarmupViewModelTest {
    @get:Rule
    val dispatcher = MainDispatcherRule()

    private val directReel = ReelVideo(
        id = "direct-1",
        youtubeVideoId = "",
        title = "Direct Reel",
        description = "",
        authorName = "UTH",
        campus = null,
        aspectRatio = "9:16",
        sortOrder = 0,
        createdAt = Instant.EPOCH,
        likeCount = 0,
        isLiked = false,
        directVideoUrl = "https://cdn.example.com/reel1.mp4",
    )

    private val youtubeReel = ReelVideo(
        id = "yt-1",
        youtubeVideoId = "M7lc1UVf-VE",
        title = "YouTube Reel",
        description = "",
        authorName = "UTH",
        campus = null,
        aspectRatio = "9:16",
        sortOrder = 1,
        createdAt = Instant.EPOCH,
        likeCount = 0,
        isLiked = false,
    )

    private val extraReel = youtubeReel.copy(id = "yt-2", youtubeVideoId = "dQw4w9WgXcQ", sortOrder = 2)

    @Test
    fun `warmUpIfNeeded precaches up to two reels and prefetches avatar`() = runTest {
        val repo = FakeWarmupReelsRepository(listOf(directReel, youtubeReel, extraReel))
        val resolver = FakeWarmupStreamResolver().apply {
            streams["M7lc1UVf-VE"] = Result.success(
                ResolvedReelStream(
                    videoUrl = "https://cdn.example.com/yt.mp4",
                    audioUrl = null,
                    expiresAtMs = 99_999L,
                    metadata = ReelSourceMetadata(authorAvatarUrl = "https://cdn.example.com/avatar.jpg"),
                ),
            )
        }
        val platform = FakeReelWarmupPlatform()
        val vm = ReelsWarmupViewModel(repo, resolver, platform)

        vm.warmUpIfNeeded("user-1")
        advanceTimeBy(1_200L)
        runCurrent()

        assertEquals(listOf("https://cdn.example.com/avatar.jpg"), platform.prefetchedAvatars)
        assertEquals(listOf("direct-1", "M7lc1UVf-VE"), platform.precachedIds)
        assertEquals(listOf(0 to "direct-1", 1 to "M7lc1UVf-VE"), platform.prewarmedSlots)
        assertEquals(listOf("M7lc1UVf-VE"), resolver.resolvedIds)

        // Calling again with the same user ID does not duplicate warmup work.
        vm.warmUpIfNeeded("user-1")
        advanceTimeBy(1_200L)
        runCurrent()
        assertEquals(2, platform.precachedIds.size)
    }

    @Test
    fun `warmUpIfNeeded skips precaching when data saver is enabled`() = runTest {
        val repo = FakeWarmupReelsRepository(listOf(directReel))
        val resolver = FakeWarmupStreamResolver()
        val platform = FakeReelWarmupPlatform(dataSaver = true)
        val vm = ReelsWarmupViewModel(repo, resolver, platform)

        vm.warmUpIfNeeded("user-1")
        advanceTimeBy(1_200L)
        runCurrent()

        assertTrue(platform.precachedIds.isEmpty())
        assertTrue(platform.prewarmedSlots.isEmpty())
    }

    @Test
    fun `null user or session end cancels warmup and releases players`() = runTest {
        val repo = FakeWarmupReelsRepository(listOf(directReel))
        val resolver = FakeWarmupStreamResolver()
        val platform = FakeReelWarmupPlatform()
        val vm = ReelsWarmupViewModel(repo, resolver, platform)

        vm.warmUpIfNeeded("user-1")
        vm.warmUpIfNeeded(null)
        advanceTimeBy(1_200L)
        runCurrent()

        assertEquals(1, platform.releaseCount)
        assertTrue(platform.precachedIds.isEmpty())

        vm.onSignedInSessionEnded()
        assertEquals(2, platform.releaseCount)
    }

    private class FakeReelWarmupPlatform(
        private val dataSaver: Boolean = false,
    ) : ReelWarmupPlatform {
        val prefetchedAvatars = mutableListOf<String>()
        val precachedIds = mutableListOf<String>()
        val prewarmedSlots = mutableListOf<Pair<Int, String>>()
        var releaseCount = 0

        override fun isDataSaverEnabled(): Boolean = dataSaver

        override fun prefetchAvatar(avatarUrl: String) {
            prefetchedAvatars += avatarUrl
        }

        override suspend fun precacheMedia(cacheKeyId: String, stream: ResolvedReelStream) {
            precachedIds += cacheKeyId
        }

        override fun prewarmPlayerSlot(slotIndex: Int, cacheKeyId: String, stream: ResolvedReelStream) {
            prewarmedSlots += slotIndex to cacheKeyId
        }

        override fun releasePlayers() {
            releaseCount += 1
        }
    }

    private class FakeWarmupReelsRepository(
        private val videos: List<ReelVideo>,
    ) : ReelsRepository {
        private val unusedLikeResult = Result.failure<ReelLikeResult>(UnsupportedOperationException())
        override val currentUserId: String? = "user-1"

        override suspend fun loadPublished(): Result<List<ReelVideo>> = Result.success(videos)

        override suspend fun toggleLike(reelId: String): Result<ReelLikeResult> = unusedLikeResult
    }

    private class FakeWarmupStreamResolver : ReelStreamResolver {
        val streams = mutableMapOf<String, Result<ResolvedReelStream>>()
        val resolvedIds = mutableListOf<String>()

        override suspend fun resolve(youtubeVideoId: String): Result<ResolvedReelStream> {
            resolvedIds += youtubeVideoId
            return streams[youtubeVideoId] ?: Result.failure(IllegalStateException("missing"))
        }
    }
}
