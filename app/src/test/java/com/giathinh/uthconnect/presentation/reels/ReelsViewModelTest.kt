package com.giathinh.uthconnect.presentation.reels

import androidx.lifecycle.SavedStateHandle
import com.giathinh.uthconnect.domain.model.ReelLikeResult
import com.giathinh.uthconnect.domain.model.ReelSourceMetadata
import com.giathinh.uthconnect.domain.model.ReelVideo
import com.giathinh.uthconnect.domain.repository.ReelStreamResolver
import com.giathinh.uthconnect.domain.repository.ReelsRepository
import com.giathinh.uthconnect.domain.repository.ResolvedReelStream
import com.giathinh.uthconnect.testing.MainDispatcherRule
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.Instant

class ReelsViewModelTest {
    @get:Rule val dispatcher = MainDispatcherRule()
    private val reel = ReelVideo("one", "M7lc1UVf-VE", "Demo", "", "Author", null, "9:16", 0, Instant.EPOCH, 0, false)

    @Test fun `load success and empty are not errors`() = runTest {
        val repository = FakeReelsRepository(listOf(reel))
        val vm = ReelsViewModel(repository, SavedStateHandle())
        assertEquals(listOf(reel), vm.uiState.value.videos)
        assertFalse(vm.uiState.value.isLoading)
        repository.rows = emptyList()
        vm.onAction(ReelsAction.Retry)
        assertTrue(vm.uiState.value.videos.isEmpty())
        assertFalse(vm.uiState.value.failed)
    }

    @Test fun `failed load retries successfully`() = runTest {
        val repository = FakeReelsRepository(listOf(reel)).apply { failLoad = true }
        val vm = ReelsViewModel(repository, SavedStateHandle())
        assertTrue(vm.uiState.value.failed)
        repository.failLoad = false
        vm.onAction(ReelsAction.Retry)
        assertFalse(vm.uiState.value.failed)
        assertEquals(1, vm.uiState.value.videos.size)
    }

    @Test fun `double tap sends one RPC and uses server count`() = runTest {
        val repository = FakeReelsRepository(listOf(reel))
        val vm = ReelsViewModel(repository, SavedStateHandle())
        vm.onAction(ReelsAction.ToggleLike("one"))
        // Optimistic update renders immediately before RPC returns, and second tap while pending is ignored.
        assertTrue(vm.uiState.value.videos.single().isLiked)
        assertEquals(1L, vm.uiState.value.videos.single().likeCount)
        vm.onAction(ReelsAction.ToggleLike("one"))
        assertEquals(1, repository.calls)
        repository.like.complete(Result.success(ReelLikeResult(true, 42)))
        assertEquals(42L, vm.uiState.value.videos.single().likeCount)
        assertTrue(vm.uiState.value.pendingLikes.isEmpty())
    }

    @Test fun `failure does not manufacture a like`() = runTest {
        val repository = FakeReelsRepository(listOf(reel))
        val vm = ReelsViewModel(repository, SavedStateHandle())
        vm.onAction(ReelsAction.ToggleLike("one"))
        assertTrue(vm.uiState.value.videos.single().isLiked)
        assertEquals(1L, vm.uiState.value.videos.single().likeCount)
        repository.like.complete(Result.failure(IllegalStateException("network")))
        assertFalse(vm.uiState.value.videos.single().isLiked)
        assertEquals(0L, vm.uiState.value.videos.single().likeCount)
        assertEquals(ReelsMessage.LIKE_FAILED, vm.uiState.value.message)
        assertTrue(vm.uiState.value.pendingLikes.isEmpty())
    }

    @Test fun `guest is prompted and does not invoke RPC`() = runTest {
        val repository = FakeReelsRepository(listOf(reel)).apply { currentUserId = null }
        val vm = ReelsViewModel(repository, SavedStateHandle())
        vm.onAction(ReelsAction.ToggleLike("one"))
        assertEquals(0, repository.calls)
        assertEquals(ReelsMessage.LOGIN_REQUIRED, vm.uiState.value.message)
    }

    @Test fun `unlike updates isLiked and decrements count`() = runTest {
        val likedReel = reel.copy(isLiked = true, likeCount = 10)
        val repository = FakeReelsRepository(listOf(likedReel))
        val vm = ReelsViewModel(repository, SavedStateHandle())
        vm.onAction(ReelsAction.ToggleLike("one"))
        assertFalse(vm.uiState.value.videos.single().isLiked)
        assertEquals(9L, vm.uiState.value.videos.single().likeCount)
        repository.like.complete(Result.success(ReelLikeResult(false, 9)))
        assertFalse(vm.uiState.value.videos.single().isLiked)
        assertEquals(9L, vm.uiState.value.videos.single().likeCount)
    }

    @Test fun `optimistic unlike decrements immediately without going negative`() = runTest {
        val edgeLikedReel = reel.copy(isLiked = true, likeCount = 0)
        val repository = FakeReelsRepository(listOf(edgeLikedReel))
        val vm = ReelsViewModel(repository, SavedStateHandle())
        vm.onAction(ReelsAction.ToggleLike("one"))
        assertFalse(vm.uiState.value.videos.single().isLiked)
        assertEquals(0L, vm.uiState.value.videos.single().likeCount)
        repository.like.complete(Result.success(ReelLikeResult(false, 0)))
        assertFalse(vm.uiState.value.videos.single().isLiked)
        assertEquals(0L, vm.uiState.value.videos.single().likeCount)
    }

    @Test fun `messageShown clears message state`() = runTest {
        val repository = FakeReelsRepository(listOf(reel)).apply { currentUserId = null }
        val vm = ReelsViewModel(repository, SavedStateHandle())
        vm.onAction(ReelsAction.ToggleLike("one"))
        assertEquals(ReelsMessage.LOGIN_REQUIRED, vm.uiState.value.message)
        vm.onAction(ReelsAction.MessageShown)
        assertEquals(null, vm.uiState.value.message)
    }

    @Test fun `lost toggle response reconciles committed server state without a second toggle`() = runTest {
        val repository = FakeReelsRepository(listOf(reel))
        val vm = ReelsViewModel(repository, SavedStateHandle())
        vm.onAction(ReelsAction.ToggleLike("one"))
        repository.rows = listOf(reel.copy(isLiked = true, likeCount = 5))
        repository.like.complete(Result.failure(IllegalStateException("response lost")))
        assertTrue(vm.uiState.value.videos.single().isLiked)
        assertEquals(5L, vm.uiState.value.videos.single().likeCount)
        assertEquals(1, repository.calls)
        assertFalse(vm.uiState.value.isLoading)
    }

    @Test fun `silent reconciliation keeps existing feed visible without loading spinner`() = runTest {
        val repository = FakeReelsRepository(listOf(reel))
        val vm = ReelsViewModel(repository, SavedStateHandle())
        val updated = reel.copy(isLiked = true, likeCount = 3)
        repository.rows = listOf(updated)
        repository.loadGate = CompletableDeferred()
        vm.onAction(ReelsAction.ToggleLike("one"))
        repository.like.complete(Result.failure(IllegalStateException("timeout")))
        // While background reconciliation is in-flight, existing feed remains visible (not reset to loading).
        assertFalse(vm.uiState.value.isLoading)
        assertEquals(1, vm.uiState.value.videos.size)
        repository.loadGate?.complete(Unit)
        assertFalse(vm.uiState.value.isLoading)
        assertEquals(3L, vm.uiState.value.videos.single().likeCount)
    }

    @Test fun `failed reconciliation blocks further toggles until a successful read`() = runTest {
        val repository = FakeReelsRepository(listOf(reel))
        val vm = ReelsViewModel(repository, SavedStateHandle())
        vm.onAction(ReelsAction.ToggleLike("one"))
        repository.failLoad = true
        repository.like.complete(Result.failure(IllegalStateException("timeout")))
        vm.onAction(ReelsAction.ToggleLike("one"))
        assertEquals(1, repository.calls)
        assertTrue(vm.uiState.value.failed)
        repository.failLoad = false
        vm.onAction(ReelsAction.Retry)
        assertFalse(vm.uiState.value.failed)
    }

    @Test fun `sign in action returns to the existing authentication gate`() = runTest {
        var called = false
        val vm = ReelsViewModel(FakeReelsRepository(listOf(reel)), SavedStateHandle()) { called = true }
        vm.onAction(ReelsAction.SignIn)
        assertTrue(called)
    }

    @Test fun `mute preference survives VM recreation`() {
        val saved = SavedStateHandle()
        val repository = FakeReelsRepository(listOf(reel))
        val vm = ReelsViewModel(repository, saved)
        assertTrue(vm.uiState.value.muted)
        vm.onAction(ReelsAction.ToggleMute)
        assertFalse(ReelsViewModel(repository, saved).uiState.value.muted)
    }

    @Test fun `warm feed cache renders immediately without loading spinner`() = runTest {
        val repository = FakeReelsRepository(listOf(reel)).apply {
            cachedRows = listOf(reel)
            failLoad = true
        }
        val vm = ReelsViewModel(repository, SavedStateHandle())
        assertFalse(vm.uiState.value.isLoading)
        assertFalse(vm.uiState.value.failed)
        assertEquals(listOf(reel), vm.uiState.value.videos)
    }

    @Test fun `warm metadata seeds uiState synchronously and resolveStream updates metadata`() = runTest {
        val warmMeta = ReelSourceMetadata("Warm Title", "Android Developers", "https://yt3.ggpht.com/warm.jpg")
        val resolvedMeta = ReelSourceMetadata("Resolved Title", "Android Developers", "https://yt3.ggpht.com/full.jpg")
        val resolver = FakeReelStreamResolver().apply {
            peeked["M7lc1UVf-VE"] = warmMeta
            streams["M7lc1UVf-VE"] = Result.success(
                ResolvedReelStream("https://cdn.example/v.mp4", null, 9_999_999_999_999L, resolvedMeta),
            )
        }
        val repository = FakeReelsRepository(listOf(reel)).apply { cachedRows = listOf(reel) }
        val vm = ReelsViewModel(repository, SavedStateHandle(), resolver)
        // Prefetched stream overwrote with full metadata or warm seeded immediately; verify resolvedMetadata populated.
        assertEquals(resolvedMeta, vm.uiState.value.resolvedMetadata["M7lc1UVf-VE"])
    }

    @Test fun `resolveStream failure falls back to metadata resolver for embed overlay`() = runTest {
        val fallbackMeta = ReelSourceMetadata("Embed Title", "Android Developers")
        val resolver = FakeReelStreamResolver().apply {
            streams["M7lc1UVf-VE"] = Result.failure(IllegalStateException("extract blocked"))
            fallbackMetadata["M7lc1UVf-VE"] = fallbackMeta
        }
        val repository = FakeReelsRepository(listOf(reel))
        val vm = ReelsViewModel(repository, SavedStateHandle(), resolver)
        assertEquals(fallbackMeta, vm.uiState.value.resolvedMetadata["M7lc1UVf-VE"])
    }

    @Test fun `peekStream returns synchronous warm stream from resolver`() = runTest {
        val warmStream = ResolvedReelStream("https://cdn.example/warm.mp4", null, 9_999_999_999_999L)
        val resolver = FakeReelStreamResolver().apply {
            peekedStreams["M7lc1UVf-VE"] = warmStream
            streams["M7lc1UVf-VE"] = Result.success(warmStream)
        }
        val vm = ReelsViewModel(FakeReelsRepository(listOf(reel)), SavedStateHandle(), resolver)
        assertEquals(warmStream, vm.peekStream("M7lc1UVf-VE"))
    }
}

private class FakeReelStreamResolver : ReelStreamResolver {
    val peeked = mutableMapOf<String, ReelSourceMetadata>()
    val peekedStreams = mutableMapOf<String, ResolvedReelStream>()
    val streams = mutableMapOf<String, Result<ResolvedReelStream>>()
    val fallbackMetadata = mutableMapOf<String, ReelSourceMetadata?>()

    override fun peekMetadata(youtubeVideoId: String): ReelSourceMetadata? = peeked[youtubeVideoId]

    override fun peekStream(youtubeVideoId: String): ResolvedReelStream? = peekedStreams[youtubeVideoId]

    override suspend fun resolve(youtubeVideoId: String): Result<ResolvedReelStream> {
        val error = NoSuchElementException(youtubeVideoId)
        return streams[youtubeVideoId] ?: Result.failure(error)
    }

    override suspend fun resolveMetadata(youtubeVideoId: String): ReelSourceMetadata? = fallbackMetadata[youtubeVideoId]
}

private class FakeReelsRepository(var rows: List<ReelVideo>) : ReelsRepository {
    override var currentUserId: String? = "me"
    var cachedRows: List<ReelVideo>? = null
    var failLoad = false
    var calls = 0
    val like = CompletableDeferred<Result<ReelLikeResult>>()
    var loadGate: CompletableDeferred<Unit>? = null
    override fun peekCached(): List<ReelVideo>? = cachedRows
    override suspend fun loadPublished(): Result<List<ReelVideo>> {
        loadGate?.await()
        if (failLoad) {
            return Result.failure(IllegalStateException("offline"))
        }
        return Result.success(rows)
    }
    override suspend fun toggleLike(reelId: String): Result<ReelLikeResult> {
        calls++
        return like.await()
    }
}
