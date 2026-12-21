package com.giathinh.uthconnect.presentation.reels

import android.content.Context
import android.util.Log
import androidx.annotation.OptIn
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.ui.compose.PlayerSurface
import androidx.media3.ui.compose.SURFACE_TYPE_TEXTURE_VIEW
import androidx.media3.ui.compose.modifiers.resizeWithContentScale
import androidx.media3.ui.compose.state.rememberPresentationState
import coil3.compose.AsyncImage
import com.giathinh.uthconnect.core.designsystem.theme.UthTheme
import com.giathinh.uthconnect.domain.repository.ResolvedReelStream
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.delay
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "NativeReelPlayerPool"
private const val DOUBLE_TAP_BURST_MS = 650L
private const val SHUTTER_FADE_MS = 120
private const val BUFFER_SPINNER_DELAY_MS = 350L
private const val SLOT_COUNT = 2
private const val MIN_BUFFER_MS = 4_000
private const val MAX_BUFFER_MS = 15_000
private const val BUFFER_FOR_PLAYBACK_MS = 300
private const val BUFFER_FOR_PLAYBACK_AFTER_REBUFFER_MS = 900
private const val BACK_BUFFER_MS = 5_000

internal class NativeBindRequest(
    val slotIndex: Int,
    val cacheKeyId: String,
    val stream: ResolvedReelStream,
    val shouldPlay: Boolean,
    val muted: Boolean,
    val onError: () -> Unit,
    val ownerToken: Any = Any(),
)

@Singleton
@OptIn(UnstableApi::class)
class NativeReelPlayerPool @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val appContext = context.applicationContext
    private val mediaCache = ReelMediaCache.getInstance(appContext)
    private val mediaSourceFactory = ProgressiveMediaSource.Factory(mediaCache.cacheDataSourceFactory)

    internal var generation by mutableIntStateOf(0)
        private set

    private inner class PlayerSlot {
        var exoPlayer: ExoPlayer? = null
        var ownerToken: Any? = null
        var loadedKey: String? = null
        var loadedUrl: String? = null
        var loadedAudioUrl: String? = null
        var onPlaybackError: () -> Unit = {}

        val listener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                Log.w(TAG, "ExoPlayer failed for $loadedKey: ${error.errorCodeName}", error)
                onPlaybackError()
            }
        }
    }

    private val slots = Array(SLOT_COUNT) { PlayerSlot() }

    internal fun playerForSlot(slotIndex: Int): ExoPlayer = ensurePlayer(slotIndex.mod(SLOT_COUNT))

    internal fun prewarmSlot(slotIndex: Int, cacheKeyId: String, stream: ResolvedReelStream) {
        val normalizedSlot = slotIndex.mod(SLOT_COUNT)
        if (slots[normalizedSlot].loadedKey != null) return
        bindSlot(
            NativeBindRequest(
                slotIndex = slotIndex,
                ownerToken = slots[normalizedSlot],
                cacheKeyId = cacheKeyId,
                stream = stream,
                shouldPlay = false,
                muted = true,
                onError = {},
            ),
        )
    }

    internal fun bindSlot(request: NativeBindRequest) {
        val normalizedSlot = request.slotIndex.mod(SLOT_COUNT)
        val slot = slots[normalizedSlot]
        mediaCache.cancelPrecache(request.cacheKeyId)
        val instance = ensurePlayer(normalizedSlot)
        slot.ownerToken = request.ownerToken
        slot.onPlaybackError = request.onError
        instance.volume = if (request.shouldPlay && !request.muted) 1f else 0f

        val mediaChanged = slot.loadedKey != request.cacheKeyId ||
            slot.loadedUrl != request.stream.videoUrl ||
            slot.loadedAudioUrl != request.stream.audioUrl
        if (mediaChanged || instance.playbackState == Player.STATE_IDLE) {
            slot.loadedKey = request.cacheKeyId
            slot.loadedUrl = request.stream.videoUrl
            slot.loadedAudioUrl = request.stream.audioUrl
            val videoItem = MediaItem.Builder()
                .setUri(request.stream.videoUrl)
                .setCustomCacheKey(buildReelStreamCacheKey(request.cacheKeyId, "video", request.stream.videoUrl))
                .build()
            val videoSource = mediaSourceFactory.createMediaSource(videoItem)
            val mediaSource = if (request.stream.audioUrl != null) {
                val audioItem = MediaItem.Builder()
                    .setUri(request.stream.audioUrl)
                    .setCustomCacheKey(buildReelStreamCacheKey(request.cacheKeyId, "audio", request.stream.audioUrl))
                    .build()
                MergingMediaSource(
                    videoSource,
                    mediaSourceFactory.createMediaSource(audioItem),
                )
            } else {
                videoSource
            }
            instance.setMediaSource(mediaSource)
            instance.prepare()
        }
        instance.playWhenReady = request.shouldPlay
    }

    internal fun updatePlayback(slotIndex: Int, shouldPlay: Boolean, muted: Boolean, ownerToken: Any? = null) {
        val slot = slots[slotIndex.mod(SLOT_COUNT)]
        if (ownerToken != null && slot.ownerToken !== ownerToken) return
        val player = slot.exoPlayer ?: return
        player.volume = if (shouldPlay && !muted) 1f else 0f
        player.playWhenReady = shouldPlay
    }

    internal fun pauseSlot(slotIndex: Int, ownerToken: Any? = null) {
        val slot = slots[slotIndex.mod(SLOT_COUNT)]
        if (ownerToken != null && slot.ownerToken !== ownerToken) return
        slot.exoPlayer?.let { player ->
            player.volume = 0f
            player.playWhenReady = false
        }
    }

    internal fun pauseAll() {
        slots.forEach { slot ->
            slot.exoPlayer?.let { player ->
                player.volume = 0f
                player.playWhenReady = false
            }
        }
    }

    fun releaseAll() {
        generation++
        slots.forEach { slot ->
            slot.ownerToken = null
            slot.onPlaybackError = {}
            slot.exoPlayer?.removeListener(slot.listener)
            slot.exoPlayer?.release()
            slot.exoPlayer = null
            slot.loadedKey = null
            slot.loadedUrl = null
            slot.loadedAudioUrl = null
        }
    }

    private fun ensurePlayer(slotIndex: Int): ExoPlayer {
        val slot = slots[slotIndex]
        slot.exoPlayer?.let { return it }
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                MIN_BUFFER_MS,
                MAX_BUFFER_MS,
                BUFFER_FOR_PLAYBACK_MS,
                BUFFER_FOR_PLAYBACK_AFTER_REBUFFER_MS,
            )
            .setBackBuffer(BACK_BUFFER_MS, true)
            .build()
        return ExoPlayer.Builder(appContext)
            .setLoadControl(loadControl)
            .build()
            .apply {
                repeatMode = Player.REPEAT_MODE_ONE
                videoScalingMode = C.VIDEO_SCALING_MODE_SCALE_TO_FIT
                addListener(slot.listener)
            }
            .also { slot.exoPlayer = it }
    }
}

@OptIn(UnstableApi::class)
@Composable
internal fun NativeReelSurface(
    slotIndex: Int,
    cacheKeyId: String,
    thumbnailUrl: String?,
    stream: ResolvedReelStream,
    isActivePage: Boolean,
    shouldPlay: Boolean,
    muted: Boolean,
    userPaused: Boolean,
    pool: NativeReelPlayerPool,
    onTogglePause: () -> Unit,
    onDoubleTapLike: () -> Unit,
    onPlaybackError: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val latestShouldPlay by rememberUpdatedState(shouldPlay)
    val latestMuted by rememberUpdatedState(muted)
    val latestError by rememberUpdatedState(onPlaybackError)
    val ownerToken = remember(slotIndex, cacheKeyId) { Any() }
    var showHeartBurst by remember(cacheKeyId) { mutableStateOf(false) }

    // Commit-phase binding prepares ExoPlayer on Frame #1 instead of delaying behind LaunchedEffect.
    DisposableEffect(pool, slotIndex, cacheKeyId, stream.videoUrl, stream.audioUrl, ownerToken) {
        pool.bindSlot(
            NativeBindRequest(
                slotIndex = slotIndex,
                ownerToken = ownerToken,
                cacheKeyId = cacheKeyId,
                stream = stream,
                shouldPlay = latestShouldPlay,
                muted = latestMuted,
                onError = { latestError() },
            ),
        )
        onDispose {}
    }

    DisposableEffect(pool, slotIndex, shouldPlay, muted, ownerToken) {
        pool.updatePlayback(
            slotIndex = slotIndex,
            shouldPlay = shouldPlay,
            muted = muted,
            ownerToken = ownerToken,
        )
        onDispose {}
    }

    DisposableEffect(pool, lifecycle, slotIndex, ownerToken) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> pool.pauseSlot(slotIndex, ownerToken)
                Lifecycle.Event.ON_RESUME -> pool.updatePlayback(slotIndex, latestShouldPlay, latestMuted, ownerToken)
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            pool.pauseSlot(slotIndex, ownerToken)
        }
    }

    LaunchedEffect(showHeartBurst) {
        if (showHeartBurst) {
            delay(DOUBLE_TAP_BURST_MS)
            showHeartBurst = false
        }
    }

    val player = remember(pool, slotIndex, pool.generation) { pool.playerForSlot(slotIndex) }
    val presentationState = rememberPresentationState(player, keepContentOnReset = true)
    val shutterAlpha by animateFloatAsState(
        targetValue = if (presentationState.coverSurface) 1f else 0f,
        animationSpec = tween(durationMillis = SHUTTER_FADE_MS),
        label = "NativeReelShutterAlpha",
    )
    var showBufferSpinner by remember(cacheKeyId) { mutableStateOf(false) }
    LaunchedEffect(presentationState.coverSurface, isActivePage, shouldPlay) {
        if (isActivePage && shouldPlay && presentationState.coverSurface) {
            delay(BUFFER_SPINNER_DELAY_MS)
            showBufferSpinner = true
        } else {
            showBufferSpinner = false
        }
    }

    Box(
        modifier = modifier.background(Color.Black),
        contentAlignment = Alignment.Center,
    ) {
        PlayerSurface(
            player = player,
            modifier = Modifier
                .fillMaxSize()
                .resizeWithContentScale(ContentScale.Fit, presentationState.videoSizeDp),
            surfaceType = SURFACE_TYPE_TEXTURE_VIEW,
        )
        if (shutterAlpha > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = shutterAlpha }
                    .background(Color.Black),
                contentAlignment = Alignment.Center,
            ) {
                if (thumbnailUrl != null) {
                    AsyncImage(
                        model = thumbnailUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                if (showBufferSpinner) {
                    CircularProgressIndicator(color = UthTheme.extendedColors.brandVibrant)
                }
            }
        }
        if (isActivePage) {
            ReelPlaybackControlsOverlay(
                videoId = cacheKeyId,
                ready = true,
                userPaused = userPaused,
                showHeartBurst = showHeartBurst,
                onTogglePause = onTogglePause,
                onDoubleTap = {
                    showHeartBurst = true
                    onDoubleTapLike()
                },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}
