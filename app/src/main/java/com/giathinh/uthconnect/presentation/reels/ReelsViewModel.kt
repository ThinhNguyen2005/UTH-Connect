package com.giathinh.uthconnect.presentation.reels

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.giathinh.uthconnect.domain.model.ReelSourceMetadata
import com.giathinh.uthconnect.domain.model.ReelVideo
import com.giathinh.uthconnect.domain.repository.ReelStreamResolver
import com.giathinh.uthconnect.domain.repository.ReelsRepository
import com.giathinh.uthconnect.domain.repository.ResolvedReelStream
import com.giathinh.uthconnect.domain.repository.SessionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.toPersistentList
import kotlinx.collections.immutable.toPersistentMap
import kotlinx.collections.immutable.toPersistentSet
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val INITIAL_STREAM_PREFETCH_COUNT = 1

@HiltViewModel
class ReelsViewModel internal constructor(
    private val repository: ReelsRepository,
    private val savedState: SavedStateHandle,
    private val streamResolver: ReelStreamResolver = NoOpReelStreamResolver,
    internal val nativePlayerPool: NativeReelPlayerPool? = null,
    private val requestSignIn: suspend () -> Unit = {},
) : ViewModel() {
    @Inject constructor(
        repository: ReelsRepository,
        savedState: SavedStateHandle,
        sessions: SessionRepository,
        streamResolver: ReelStreamResolver,
        nativePlayerPool: NativeReelPlayerPool,
    ) : this(repository, savedState, streamResolver, nativePlayerPool, { sessions.signOut() })

    private var needsReconcile = false
    private val mutableState = MutableStateFlow(ReelsUiState(muted = savedState["reels_muted"] ?: true))
    val uiState = mutableState.asStateFlow()
    private var loadJob: Job? = null

    init {
        val warm = repository.peekCached()
        if (warm != null) {
            mutableState.update { it.copy(isLoading = false, failed = false, videos = warm.toPersistentList()) }
            seedWarmMetadata(warm)
            warm.take(INITIAL_STREAM_PREFETCH_COUNT)
                .filter { it.playableDirectUrl == null && it.hasValidVideoId }
                .map { it.youtubeVideoId }
                .takeIf { it.isNotEmpty() }
                ?.let(::prefetchStreams)
        } else {
            load()
        }
    }

    fun onAction(action: ReelsAction) {
        when (action) {
            ReelsAction.Retry -> load()

            ReelsAction.SignIn -> viewModelScope.launch { requestSignIn() }

            is ReelsAction.ToggleLike -> toggleLike(action.reelId)

            ReelsAction.ToggleMute -> {
                val muted = !uiState.value.muted
                savedState["reels_muted"] = muted
                mutableState.update { it.copy(muted = muted) }
            }

            ReelsAction.MessageShown -> mutableState.update { it.copy(message = null) }
        }
    }

    fun peekStream(youtubeVideoId: String): ResolvedReelStream? = streamResolver.peekStream(youtubeVideoId)

    suspend fun resolveStream(youtubeVideoId: String): Result<ResolvedReelStream> {
        val result = streamResolver.resolve(youtubeVideoId)
        result.fold(
            onSuccess = { stream -> recordMetadata(youtubeVideoId, stream.metadata) },
            onFailure = {
                val fallback = streamResolver.resolveMetadata(youtubeVideoId)
                if (fallback != null) recordMetadata(youtubeVideoId, fallback)
            },
        )
        return result
    }

    fun prefetchStreams(videoIds: List<String>) {
        videoIds.distinct().forEach { videoId ->
            viewModelScope.launch {
                resolveStream(videoId)
            }
        }
    }

    private fun seedWarmMetadata(videos: List<ReelVideo>) {
        val cachedEntries = videos.mapNotNull { reel ->
            if (!reel.hasValidVideoId) return@mapNotNull null
            streamResolver.peekMetadata(reel.youtubeVideoId)
                ?.takeIf { it.hasAnyField }
                ?.let { reel.youtubeVideoId to it }
        }
        if (cachedEntries.isNotEmpty()) {
            mutableState.update { current ->
                var updated = current.resolvedMetadata.toPersistentMap()
                cachedEntries.forEach { (videoId, metadata) ->
                    updated = updated.putting(videoId, metadata)
                }
                current.copy(resolvedMetadata = updated)
            }
        }
        videos.filter { it.playableDirectUrl != null && it.hasValidVideoId }
            .filter { it.title.isBlank() || it.authorName.isBlank() }
            .forEach { reel ->
                if (streamResolver.peekMetadata(reel.youtubeVideoId) == null) {
                    viewModelScope.launch {
                        streamResolver.resolveMetadata(reel.youtubeVideoId)?.let { metadata ->
                            recordMetadata(reel.youtubeVideoId, metadata)
                        }
                    }
                }
            }
    }

    private fun recordMetadata(youtubeVideoId: String, metadata: ReelSourceMetadata) {
        if (!metadata.hasAnyField) return
        mutableState.update { current ->
            if (current.resolvedMetadata[youtubeVideoId] == metadata) {
                current
            } else {
                val updated = current.resolvedMetadata.toPersistentMap().putting(youtubeVideoId, metadata)
                current.copy(resolvedMetadata = updated)
            }
        }
    }

    private fun load(silent: Boolean = false) {
        if (loadJob?.isActive == true || uiState.value.pendingLikes.isNotEmpty()) return
        loadJob = viewModelScope.launch {
            val showLoading = !silent || uiState.value.videos.isEmpty()
            mutableState.update { it.copy(isLoading = showLoading, failed = false) }
            repository.loadPublished().fold(
                onSuccess = { videos ->
                    needsReconcile = false
                    mutableState.update { it.copy(isLoading = false, videos = videos.toPersistentList()) }
                    seedWarmMetadata(videos)
                    videos.take(INITIAL_STREAM_PREFETCH_COUNT)
                        .filter { it.playableDirectUrl == null && it.hasValidVideoId }
                        .map { it.youtubeVideoId }
                        .takeIf { it.isNotEmpty() }
                        ?.let(::prefetchStreams)
                },
                onFailure = {
                    mutableState.update { it.copy(isLoading = false, failed = true) }
                },
            )
        }
    }

    private fun toggleLike(id: String) {
        if (repository.currentUserId == null) {
            mutableState.update { it.copy(message = ReelsMessage.LOGIN_REQUIRED) }
            return
        }
        val state = uiState.value
        val feedUnavailable = state.isLoading || state.failed || needsReconcile
        val target = state.videos.firstOrNull { it.id == id }
        if (feedUnavailable || id in state.pendingLikes || target == null) return

        val previousLiked = target.isLiked
        val previousCount = target.likeCount
        val optimisticLiked = !previousLiked
        val optimisticCount = (previousCount + if (optimisticLiked) 1L else -1L).coerceAtLeast(0L)

        mutableState.update { current ->
            current.copy(
                pendingLikes = current.pendingLikes.toPersistentSet().adding(id),
                videos = current.videos.updateVideo(id) {
                    it.copy(isLiked = optimisticLiked, likeCount = optimisticCount)
                },
            )
        }
        viewModelScope.launch {
            try {
                repository.toggleLike(id).fold(
                    onSuccess = { result ->
                        mutableState.update { current ->
                            current.copy(
                                videos = current.videos.updateVideo(id) {
                                    it.copy(isLiked = result.isLiked, likeCount = result.likeCount)
                                },
                            )
                        }
                    },
                    onFailure = {
                        // A lost response may already have committed. Roll back optimistic UI, then reconcile silently.
                        needsReconcile = true
                        mutableState.update { current ->
                            current.copy(
                                message = ReelsMessage.LIKE_FAILED,
                                videos = current.videos.updateVideo(id) {
                                    it.copy(isLiked = previousLiked, likeCount = previousCount)
                                },
                            )
                        }
                    },
                )
            } finally {
                mutableState.update { it.copy(pendingLikes = it.pendingLikes.toPersistentSet().removing(id)) }
                if (needsReconcile && uiState.value.pendingLikes.isEmpty()) load(silent = true)
            }
        }
    }
}

private object NoOpReelStreamResolver : ReelStreamResolver {
    override suspend fun resolve(youtubeVideoId: String): Result<ResolvedReelStream> {
        val error = UnsupportedOperationException("No stream resolver configured")
        return Result.failure(error)
    }

    override suspend fun resolveMetadata(youtubeVideoId: String): ReelSourceMetadata? = null
}

private fun List<ReelVideo>.updateVideo(
    id: String,
    transform: (ReelVideo) -> ReelVideo,
) = map { video ->
    if (video.id == id) transform(video) else video
}.toPersistentList()
