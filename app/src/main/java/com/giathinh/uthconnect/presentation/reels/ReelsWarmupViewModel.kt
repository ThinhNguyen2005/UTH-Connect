package com.giathinh.uthconnect.presentation.reels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.giathinh.uthconnect.domain.model.ReelVideo
import com.giathinh.uthconnect.domain.repository.ReelStreamResolver
import com.giathinh.uthconnect.domain.repository.ReelsRepository
import com.giathinh.uthconnect.domain.repository.ResolvedReelStream
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val WARMUP_INITIAL_DELAY_MS = 1_200L
private const val WARMUP_COUNT = 2

/**
 * Orchestrates post-login Reels stream and media warmup based on user session state.
 */
@HiltViewModel
class ReelsWarmupViewModel @Inject constructor(
    private val repository: ReelsRepository,
    private val streamResolver: ReelStreamResolver,
    private val warmupPlatform: ReelWarmupPlatform,
) : ViewModel() {

    private var warmedUserId: String? = null
    private var warmupJob: Job? = null

    fun warmUpIfNeeded(userId: String?) {
        if (userId == null) {
            onSignedInSessionEnded()
            return
        }
        if (warmedUserId == userId) return
        warmedUserId = userId
        warmupJob?.cancel()
        warmupJob = viewModelScope.launch {
            delay(WARMUP_INITIAL_DELAY_MS)
            val videos = repository.loadPublished().getOrNull().orEmpty().take(WARMUP_COUNT)
            if (videos.isEmpty() || warmupPlatform.isDataSaverEnabled()) return@launch

            videos.forEachIndexed { index, reel ->
                val resolved = resolveWarmupTarget(reel) ?: return@forEachIndexed
                resolved.second.metadata.authorAvatarUrl?.let { avatarUrl ->
                    warmupPlatform.prefetchAvatar(avatarUrl)
                }
                warmupPlatform.precacheMedia(resolved.first, resolved.second)
                warmupPlatform.prewarmPlayerSlot(
                    slotIndex = index,
                    cacheKeyId = resolved.first,
                    stream = resolved.second,
                )
            }
        }
    }

    fun onSignedInSessionEnded() {
        warmedUserId = null
        warmupJob?.cancel()
        warmupJob = null
        warmupPlatform.releasePlayers()
    }

    private suspend fun resolveWarmupTarget(reel: ReelVideo): Pair<String, ResolvedReelStream>? {
        val directUrl = reel.playableDirectUrl
        return when {
            directUrl != null -> reel.id to ResolvedReelStream(
                videoUrl = directUrl,
                audioUrl = null,
                expiresAtMs = Long.MAX_VALUE,
            )

            reel.hasValidVideoId -> streamResolver.resolve(reel.youtubeVideoId).getOrNull()?.let { stream ->
                reel.youtubeVideoId to stream
            }

            else -> null
        }
    }
}
