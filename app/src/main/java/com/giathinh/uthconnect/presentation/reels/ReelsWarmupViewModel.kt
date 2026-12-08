package com.giathinh.uthconnect.presentation.reels

import android.content.Context
import android.net.ConnectivityManager
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import coil3.imageLoader
import coil3.request.ImageRequest
import com.giathinh.uthconnect.domain.model.ReelVideo
import com.giathinh.uthconnect.domain.repository.ReelStreamResolver
import com.giathinh.uthconnect.domain.repository.ReelsRepository
import com.giathinh.uthconnect.domain.repository.ResolvedReelStream
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val WARMUP_INITIAL_DELAY_MS = 1_200L
private const val WARMUP_COUNT = 2

@HiltViewModel
class ReelsWarmupViewModel @Inject constructor(
    private val repository: ReelsRepository,
    private val streamResolver: ReelStreamResolver,
    private val nativePlayerPool: NativeReelPlayerPool,
    @ApplicationContext private val appContext: Context,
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
            if (videos.isEmpty() || isDataSaverEnabled()) return@launch

            val imageLoader = appContext.imageLoader
            val mediaCache = ReelMediaCache.getInstance(appContext)
            videos.forEachIndexed { index, reel ->
                val resolved = resolveWarmupTarget(reel) ?: return@forEachIndexed
                resolved.second.metadata.authorAvatarUrl?.let { avatarUrl ->
                    imageLoader.enqueue(ImageRequest.Builder(appContext).data(avatarUrl).build())
                }
                mediaCache.precacheAwait(resolved.first, resolved.second)
                nativePlayerPool.prewarmSlot(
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
        nativePlayerPool.releaseAll()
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

    private fun isDataSaverEnabled(): Boolean {
        val connectivity = appContext.getSystemService(ConnectivityManager::class.java)
        return connectivity?.restrictBackgroundStatus == ConnectivityManager.RESTRICT_BACKGROUND_STATUS_ENABLED
    }
}
