package com.giathinh.uthconnect.presentation.reels

import android.content.Context
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import coil3.compose.AsyncImage
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.component.UthEmptyState
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.core.designsystem.theme.UthTheme
import com.giathinh.uthconnect.domain.model.ReelVideo
import com.giathinh.uthconnect.domain.repository.ResolvedReelStream
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.PlayerConstants
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.YouTubePlayer
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.listeners.AbstractYouTubePlayerListener
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.options.IFramePlayerOptions
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.views.YouTubePlayerView
import kotlinx.coroutines.delay

private const val PLAYER_TIMEOUT_MS = 20_000L
private const val RESOLVE_SPINNER_DELAY_MS = 350L
private const val DOUBLE_TAP_BURST_MS = 650L
private const val HEART_BURST_INITIAL_SCALE = 0.4f
private const val HEART_BURST_EXIT_SCALE = 1.35f
private const val IFRAME_HIDE_ANNOTATIONS = 3

internal enum class ReelPageRole {
    ACTIVE,
    PRELOAD_NEXT,
    INACTIVE,
}

internal sealed interface StreamResolutionState {
    data object Resolving : StreamResolutionState
    data class NativeReady(val stream: ResolvedReelStream) : StreamResolutionState
    data object FallbackToEmbed : StreamResolutionState
}

@Composable
internal fun ReelPlayer(
    reel: ReelVideo,
    pageIndex: Int,
    pageRole: ReelPageRole,
    embedActive: Boolean,
    scrollInProgress: Boolean,
    muted: Boolean,
    embedPool: SharedReelPlayerPool,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
    isTabActive: Boolean = true,
    isHostResumed: Boolean? = null,
    nativePool: NativeReelPlayerPool? = null,
    onPeekStream: ((String) -> ResolvedReelStream?)? = null,
    onResolveStream: (suspend (String) -> Result<ResolvedReelStream>)? = null,
    onDoubleTapLike: () -> Unit = {},
    displayTitle: String = reel.title,
) {
    val isActivePage = pageRole == ReelPageRole.ACTIVE
    val lifecycleState = LocalLifecycleOwner.current.lifecycle.currentStateAsState().value
    // Host Activity RESUMED stays true across 280 ms NavHost slides while pausing immediately on ON_PAUSE.
    val effectiveResumed = isHostResumed ?: (lifecycleState == Lifecycle.State.RESUMED)
    var failed by remember(reel.id) { mutableStateOf(false) }
    var userPaused by remember(reel.id, isActivePage) { mutableStateOf(false) }
    val directUrl = reel.playableDirectUrl
    val hasNativeResolver = onResolveStream != null && nativePool != null
    var resolutionState by remember(reel.id, directUrl, hasNativeResolver) {
        mutableStateOf(
            initialStreamResolutionState(
                directUrl = directUrl,
                peekedStream = if (hasNativeResolver && reel.hasValidVideoId) {
                    onPeekStream?.invoke(reel.youtubeVideoId)
                } else {
                    null
                },
                hasNativeResolver = hasNativeResolver,
                hasValidYoutubeId = reel.hasValidVideoId,
            ),
        )
    }

    LaunchedEffect(isActivePage) {
        if (!isActivePage) failed = false
    }

    LaunchedEffect(pageRole, reel.youtubeVideoId, onResolveStream, resolutionState) {
        if (pageRole == ReelPageRole.INACTIVE || onResolveStream == null || nativePool == null) {
            return@LaunchedEffect
        }
        val current = resolutionState
        val expiredNative = directUrl == null &&
            current is StreamResolutionState.NativeReady &&
            current.stream.expiresAtMs <= System.currentTimeMillis()
        if (current is StreamResolutionState.Resolving || expiredNative) {
            if (expiredNative) resolutionState = StreamResolutionState.Resolving
            onResolveStream(reel.youtubeVideoId).fold(
                onSuccess = { resolved -> resolutionState = StreamResolutionState.NativeReady(resolved) },
                onFailure = {
                    if (reel.hasValidVideoId) {
                        resolutionState = StreamResolutionState.FallbackToEmbed
                    } else {
                        failed = true
                    }
                },
            )
        }
    }

    val shouldPlayNative = shouldPlayNativeReel(
        isTabActive = isTabActive,
        isActivePage = isActivePage,
        scrollInProgress = scrollInProgress,
        isLifecycleStarted = effectiveResumed,
        userPaused = userPaused,
    )
    val nativeStream = (resolutionState as? StreamResolutionState.NativeReady)?.stream
    val showNativeSurface = pageRole != ReelPageRole.INACTIVE && nativeStream != null && nativePool != null

    BoxWithConstraints(modifier) {
        val playerFits = maxWidth >= UthDimens.Size.ReelPlayerMinimum && maxHeight >= UthDimens.Size.ReelPlayerMinimum
        when {
            failed || !reel.hasPlayableSource || !playerFits -> Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    UthEmptyState(
                        title = stringResource(R.string.reels_player_error),
                        body = stringResource(R.string.reels_player_error_body),
                        actionLabel = stringResource(R.string.reels_open),
                        onAction = onOpen,
                    )
                    if (reel.hasPlayableSource) {
                        TextButton(
                            onClick = {
                                failed = false
                                resolutionState = initialStreamResolutionState(
                                    directUrl = directUrl,
                                    peekedStream = if (hasNativeResolver && reel.hasValidVideoId) {
                                        onPeekStream?.invoke(reel.youtubeVideoId)
                                    } else {
                                        null
                                    },
                                    hasNativeResolver = hasNativeResolver,
                                    hasValidYoutubeId = reel.hasValidVideoId,
                                )
                            },
                        ) {
                            Text(stringResource(R.string.reels_retry))
                        }
                    }
                }
            }

            showNativeSurface -> NativeReelSurface(
                slotIndex = pageIndex,
                cacheKeyId = if (directUrl != null) reel.id else reel.youtubeVideoId,
                thumbnailUrl = reel.thumbnailUrl,
                stream = checkNotNull(nativeStream),
                isActivePage = isActivePage,
                shouldPlay = shouldPlayNative,
                muted = muted,
                userPaused = userPaused,
                pool = nativePool,
                onTogglePause = { userPaused = !userPaused },
                onDoubleTapLike = onDoubleTapLike,
                onPlaybackError = {
                    if (reel.hasValidVideoId) {
                        resolutionState = StreamResolutionState.FallbackToEmbed
                    } else {
                        failed = true
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )

            isActivePage && resolutionState is StreamResolutionState.Resolving -> {
                var showResolvingSpinner by remember(reel.id) { mutableStateOf(false) }
                LaunchedEffect(reel.id) {
                    delay(RESOLVE_SPINNER_DELAY_MS)
                    showResolvingSpinner = true
                }
                Box(
                    modifier = Modifier.fillMaxSize().background(Color.Black),
                    contentAlignment = Alignment.Center,
                ) {
                    if (showResolvingSpinner) {
                        CircularProgressIndicator(color = UthTheme.extendedColors.brandVibrant)
                    }
                }
            }

            embedActive && reel.hasValidVideoId -> ActiveReelPlayer(
                videoId = reel.youtubeVideoId,
                thumbnailUrl = reel.thumbnailUrl,
                title = displayTitle,
                muted = muted,
                userPaused = userPaused,
                pool = embedPool,
                onTogglePause = { userPaused = !userPaused },
                onDoubleTapLike = onDoubleTapLike,
                onError = { failed = true },
                modifier = Modifier.fillMaxSize(),
            )

            hasNativeResolver -> Box(modifier = Modifier.fillMaxSize().background(Color.Black))

            else -> AsyncImage(
                model = reel.thumbnailUrl,
                contentDescription = displayTitle,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

internal fun initialStreamResolutionState(
    directUrl: String?,
    peekedStream: ResolvedReelStream?,
    hasNativeResolver: Boolean,
    hasValidYoutubeId: Boolean,
    nowMs: Long = System.currentTimeMillis(),
): StreamResolutionState = when {
    directUrl != null && hasNativeResolver -> StreamResolutionState.NativeReady(
        ResolvedReelStream(
            videoUrl = directUrl,
            audioUrl = null,
            expiresAtMs = Long.MAX_VALUE,
        ),
    )

    hasNativeResolver && peekedStream != null && peekedStream.expiresAtMs > nowMs ->
        StreamResolutionState.NativeReady(peekedStream)

    hasNativeResolver && hasValidYoutubeId -> StreamResolutionState.Resolving

    else -> StreamResolutionState.FallbackToEmbed
}

internal fun shouldPlayNativeReel(
    isTabActive: Boolean,
    isActivePage: Boolean,
    scrollInProgress: Boolean,
    isLifecycleStarted: Boolean,
    userPaused: Boolean,
): Boolean = isTabActive && isActivePage && !scrollInProgress && isLifecycleStarted && !userPaused

@Composable
private fun ActiveReelPlayer(
    videoId: String,
    thumbnailUrl: String?,
    title: String,
    muted: Boolean,
    userPaused: Boolean,
    pool: SharedReelPlayerPool,
    onTogglePause: () -> Unit,
    onDoubleTapLike: () -> Unit,
    onError: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val lifecycleState by lifecycle.currentStateAsState()
    val latestMuted by rememberUpdatedState(muted)
    val latestUserPaused by rememberUpdatedState(userPaused)
    val latestError by rememberUpdatedState(onError)

    val container = remember(videoId, context) {
        FrameLayout(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
        }
    }
    var ready by remember(videoId) { mutableStateOf(false) }
    var waitingForPlayback by remember(videoId) { mutableStateOf(true) }
    var showHeartBurst by remember(videoId) { mutableStateOf(false) }

    DisposableEffect(container, pool, videoId, lifecycle) {
        pool.attach(
            container = container,
            lifecycle = lifecycle,
            request = ReelAttachment(
                videoId = videoId,
                muted = latestMuted,
                userPaused = latestUserPaused,
                onReadyChanged = { ready = it },
                onWaitingChanged = { waitingForPlayback = it },
                onError = latestError,
            ),
        )
        onDispose {
            pool.detach()
        }
    }

    LaunchedEffect(pool, muted, ready) {
        if (ready) pool.updateMuted(muted)
    }

    LaunchedEffect(pool, ready, userPaused) {
        if (ready) pool.updateUserPaused(userPaused, lifecycle.currentState)
    }

    LaunchedEffect(pool, ready, waitingForPlayback, userPaused, lifecycleState) {
        val waitingOnActiveScreen = lifecycleState == Lifecycle.State.RESUMED && !userPaused
        val needsPlaybackStart = !ready || waitingForPlayback
        if (waitingOnActiveScreen && needsPlaybackStart) {
            delay(PLAYER_TIMEOUT_MS)
            val stillWaitingActive = !pool.disposed && lifecycle.currentState == Lifecycle.State.RESUMED
            if (stillWaitingActive && !latestUserPaused) {
                latestError()
            }
        }
    }

    LaunchedEffect(showHeartBurst) {
        if (showHeartBurst) {
            delay(DOUBLE_TAP_BURST_MS)
            showHeartBurst = false
        }
    }

    Box(modifier = modifier.background(Color.Black)) {
        AndroidView(factory = { container }, modifier = Modifier.fillMaxSize())

        // Che flash WebView lúc khởi tạo bằng thumbnail + spinner thương hiệu cho đến khi frame sẵn sàng.
        AnimatedVisibility(
            visible = !ready || waitingForPlayback,
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                AsyncImage(
                    model = thumbnailUrl,
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                if (!userPaused) {
                    CircularProgressIndicator(color = UthTheme.extendedColors.brandVibrant)
                }
            }
        }

        ReelPlaybackControlsOverlay(
            videoId = videoId,
            ready = ready,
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

@Composable
internal fun ReelPlaybackControlsOverlay(
    videoId: String,
    ready: Boolean,
    userPaused: Boolean,
    showHeartBurst: Boolean,
    onTogglePause: () -> Unit,
    onDoubleTap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val latestReady by rememberUpdatedState(ready)
    val latestOnTogglePause by rememberUpdatedState(onTogglePause)
    val latestOnDoubleTap by rememberUpdatedState(onDoubleTap)
    val toggleLabel = stringResource(if (userPaused) R.string.reels_play else R.string.reels_pause)
    Box(modifier = modifier) {
        // Đặt lớp bắt chạm nhẹ lên trên player để vuốt dọc mượt trên VerticalPager không xung đột WebView.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .focusable(enabled = latestReady)
                .semantics {
                    if (latestReady) {
                        onClick(label = toggleLabel) {
                            latestOnTogglePause()
                            true
                        }
                    }
                }
                .pointerInput(videoId) {
                    detectTapGestures(
                        onTap = { if (latestReady) latestOnTogglePause() },
                        onDoubleTap = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            latestOnDoubleTap()
                        },
                    )
                },
        )

        AnimatedVisibility(
            visible = userPaused && ready,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.Center),
        ) {
            Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = UthDimens.Opacity.ReelOverlayChip),
                modifier = Modifier.size(UthDimens.Size.ReelPauseBadge),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = stringResource(R.string.reels_play),
                        tint = Color.White,
                        modifier = Modifier.size(UthDimens.Size.UtilityFeatureIcon),
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = showHeartBurst,
            enter = scaleIn(
                initialScale = HEART_BURST_INITIAL_SCALE,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium,
                ),
            ) + fadeIn(),
            exit = scaleOut(targetScale = HEART_BURST_EXIT_SCALE) + fadeOut(),
            modifier = Modifier.align(Alignment.Center),
        ) {
            Icon(
                imageVector = Icons.Filled.Favorite,
                contentDescription = null,
                tint = UthTheme.extendedColors.brandVibrant,
                modifier = Modifier.size(UthDimens.Size.ReelPauseBadge),
            )
        }
    }
}

internal class ReelAttachment(
    val videoId: String,
    val muted: Boolean,
    val userPaused: Boolean,
    val onReadyChanged: (Boolean) -> Unit,
    val onWaitingChanged: (Boolean) -> Unit,
    val onError: () -> Unit,
)

/**
 * Reuses a single warm WebView-backed [YouTubePlayerView] across the Reels pager so swiping
 * between Shorts only runs `loadVideo` on the ready IFrame instead of cold-booting Chromium.
 */
internal class SharedReelPlayerPool(private val context: Context) {
    private var playerView: YouTubePlayerView? = null
    private var player: YouTubePlayer? = null
    private var listener: AbstractYouTubePlayerListener? = null
    private var boundLifecycle: Lifecycle? = null
    private var lifecycleObserver: LifecycleEventObserver? = null

    private var ready: Boolean = false
    private var failedBeforeReady: Boolean = false
    private var loadedVideoId: String? = null
    private var isAttached: Boolean = false
    private var observedVideoId: String? = null
    var disposed: Boolean = false
        private set

    private var activeVideoId: String? = null
    private var activeMuted: Boolean = true
    private var activeUserPaused: Boolean = false
    private var pausedForScroll: Boolean = false
    private var onReadyChanged: (Boolean) -> Unit = {}
    private var onWaitingChanged: (Boolean) -> Unit = {}
    private var onError: () -> Unit = {}

    fun attach(
        container: FrameLayout,
        lifecycle: Lifecycle,
        request: ReelAttachment,
    ) {
        if (disposed) return
        val switchingVideo = activeVideoId != request.videoId
        isAttached = true
        activeVideoId = request.videoId
        if (switchingVideo) observedVideoId = null
        activeMuted = request.muted
        activeUserPaused = request.userPaused
        onReadyChanged = request.onReadyChanged
        onWaitingChanged = request.onWaitingChanged
        onError = request.onError

        if (playerView != null && !ready && failedBeforeReady) {
            releasePlayerViewOnly()
        }
        val view = ensurePlayerView(lifecycle, request.muted)
        if (view.parent !== container) {
            (view.parent as? ViewGroup)?.removeView(view)
            container.removeAllViews()
            container.addView(
                view,
                ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                ),
            )
            view.matchParent()
        }
        onReadyChanged(ready)
        if (switchingVideo) {
            pausedForScroll = false
            onWaitingChanged(true)
        }
        syncPlayback(lifecycle.currentState)
    }

    fun updateMuted(muted: Boolean) {
        activeMuted = muted
        val currentPlayer = player ?: return
        if (ready) {
            if (muted) currentPlayer.mute() else currentPlayer.unMute()
        }
    }

    fun updateUserPaused(userPaused: Boolean, lifecycleState: Lifecycle.State) {
        activeUserPaused = userPaused
        if (!ready) return
        if (userPaused) {
            player?.pause()
        } else {
            pausedForScroll = false
            syncPlayback(lifecycleState)
        }
    }

    fun pauseForScroll() {
        pausedForScroll = true
        player?.pause()
    }

    fun detach() {
        isAttached = false
        player?.pause()
        onReadyChanged = {}
        onWaitingChanged = {}
        onError = {}
        val view = playerView ?: return
        (view.parent as? ViewGroup)?.removeView(view)
    }

    fun release() {
        if (disposed) return
        disposed = true
        detach()
        releasePlayerViewOnly()
    }

    private fun releasePlayerViewOnly() {
        lifecycleObserver?.let { boundLifecycle?.removeObserver(it) }
        lifecycleObserver = null
        boundLifecycle = null
        listener?.let { player?.removeListener(it) }
        listener = null
        player = null
        playerView?.release()
        playerView = null
        ready = false
        failedBeforeReady = false
        loadedVideoId = null
        observedVideoId = null
    }

    private fun ensurePlayerView(lifecycle: Lifecycle, initialMuted: Boolean): YouTubePlayerView {
        playerView?.let { return it }
        val view = YouTubePlayerView(context).apply {
            // Override SixteenByNineFrameLayout's wrap_content 16:9 cap so 9:16 Shorts fill the portrait frame.
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
            enableAutomaticInitialization = false
        }
        val playerListener = object : AbstractYouTubePlayerListener() {
            override fun onReady(youTubePlayer: YouTubePlayer) {
                if (disposed) return
                player = youTubePlayer
                ready = true
                failedBeforeReady = false
                onReadyChanged(true)
                syncPlayback(lifecycle.currentState)
            }

            override fun onVideoId(youTubePlayer: YouTubePlayer, videoId: String) {
                observedVideoId = videoId
            }

            override fun onStateChange(youTubePlayer: YouTubePlayer, state: PlayerConstants.PlayerState) {
                val matchesActive = observedVideoId == null || observedVideoId == activeVideoId
                val activeHere = !disposed && isAttached && matchesActive
                if (!activeHere || lifecycle.currentState != Lifecycle.State.RESUMED) {
                    youTubePlayer.pause()
                    return
                }
                val isFrameReady = when (state) {
                    PlayerConstants.PlayerState.PLAYING,
                    PlayerConstants.PlayerState.ENDED,
                    -> true

                    PlayerConstants.PlayerState.PAUSED -> activeUserPaused

                    else -> false
                }
                if (isFrameReady) onWaitingChanged(false)
                if (state == PlayerConstants.PlayerState.ENDED && !activeUserPaused) {
                    youTubePlayer.seekTo(0f)
                    youTubePlayer.play()
                }
            }

            override fun onError(youTubePlayer: YouTubePlayer, error: PlayerConstants.PlayerError) {
                val matchesActive = observedVideoId == null || observedVideoId == activeVideoId
                if (!ready) failedBeforeReady = true
                loadedVideoId = null
                if (!disposed && isAttached && matchesActive) onError()
            }
        }
        val observer = LifecycleEventObserver { owner, event ->
            if (event == Lifecycle.Event.ON_DESTROY) {
                release()
            } else if (!disposed) {
                view.onStateChanged(owner, event)
                if (event == Lifecycle.Event.ON_PAUSE) player?.pause()
                if (event == Lifecycle.Event.ON_RESUME) syncPlayback(owner.lifecycle.currentState)
            }
        }
        // Initialize WebView before attaching the LifecycleEventObserver so ON_RESUME replays safely.
        view.initialize(
            playerListener,
            false,
            IFramePlayerOptions.Builder(context)
                .controls(0)
                .fullscreen(0)
                .rel(0)
                .ivLoadPolicy(IFRAME_HIDE_ANNOTATIONS)
                .ccLoadPolicy(0)
                .mute(if (initialMuted) 1 else 0)
                .build(),
        )
        lifecycle.addObserver(observer)
        playerView = view
        listener = playerListener
        boundLifecycle = lifecycle
        lifecycleObserver = observer
        return view
    }

    private fun syncPlayback(state: Lifecycle.State) {
        val videoId = activeVideoId
        val currentPlayer = player
        if (!isAttached || videoId == null || currentPlayer == null) return
        val resumed = state == Lifecycle.State.RESUMED && !pausedForScroll
        val alreadyLoaded = loadedVideoId == videoId
        if (canLoadReelVideo(ready, resumed, disposed, alreadyLoaded)) {
            loadedVideoId = videoId
            if (activeMuted) currentPlayer.mute() else currentPlayer.unMute()
            if (activeUserPaused) currentPlayer.cueVideo(videoId, 0f) else currentPlayer.loadVideo(videoId, 0f)
        } else if (canResumeReelVideo(ready, resumed, disposed, alreadyLoaded, activeUserPaused)) {
            if (activeMuted) currentPlayer.mute() else currentPlayer.unMute()
            currentPlayer.play()
        }
    }
}

internal fun canLoadReelVideo(
    ready: Boolean,
    resumed: Boolean,
    disposed: Boolean,
    alreadyLoaded: Boolean,
): Boolean = ready && resumed && !disposed && !alreadyLoaded

internal fun canResumeReelVideo(
    ready: Boolean,
    resumed: Boolean,
    disposed: Boolean,
    alreadyLoaded: Boolean,
    userPaused: Boolean,
): Boolean = ready && resumed && !disposed && alreadyLoaded && !userPaused
