package com.giathinh.uthconnect.presentation.reels

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil3.compose.AsyncImage
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.component.UthEmptyState
import com.giathinh.uthconnect.domain.model.ReelVideo
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.PlayerConstants
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.YouTubePlayer
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.listeners.AbstractYouTubePlayerListener
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.options.IFramePlayerOptions
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.views.YouTubePlayerView
import kotlinx.coroutines.delay

private const val PLAYER_TIMEOUT_MS = 20_000L

@Composable
internal fun ReelPlayer(
    reel: ReelVideo,
    active: Boolean,
    muted: Boolean,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var failed by remember(reel.id) { mutableStateOf(false) }
    BoxWithConstraints(modifier) {
        val playerFits = maxWidth >= 200.dp && maxHeight >= 200.dp
        when {
            failed || !reel.hasValidVideoId || !playerFits -> Column {
                UthEmptyState(
                    title = stringResource(R.string.reels_player_error),
                    body = stringResource(R.string.reels_player_error_body),
                    actionLabel = stringResource(R.string.reels_open),
                    onAction = onOpen,
                )
                if (reel.hasValidVideoId) {
                    TextButton(onClick = { failed = false }) {
                        Text(stringResource(R.string.reels_retry))
                    }
                }
            }

            active -> ActiveReelPlayer(reel.youtubeVideoId, muted, onError = { failed = true })

            else -> AsyncImage(
                model = reel.thumbnailUrl,
                contentDescription = reel.title,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun ActiveReelPlayer(videoId: String, muted: Boolean, onError: () -> Unit) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val latestMuted by rememberUpdatedState(muted)
    val latestError by rememberUpdatedState(onError)
    val holder = remember(videoId, context) {
        val playerView = YouTubePlayerView(context).apply {
            enableAutomaticInitialization = false
        }
        ReelPlayerHolder(playerView)
    }
    var ready by remember(holder) { mutableStateOf(false) }
    var waitingForPlayback by remember(holder) { mutableStateOf(true) }
    DisposableEffect(holder, lifecycle) {
        val listener = object : AbstractYouTubePlayerListener() {
            override fun onReady(youTubePlayer: YouTubePlayer) {
                if (holder.disposed || lifecycle.currentState != Lifecycle.State.RESUMED) return
                holder.player = youTubePlayer
                ready = true
                if (latestMuted) youTubePlayer.mute() else youTubePlayer.unMute()
                youTubePlayer.loadVideo(videoId, 0f)
            }
            override fun onStateChange(youTubePlayer: YouTubePlayer, state: PlayerConstants.PlayerState) {
                if (holder.disposed || lifecycle.currentState != Lifecycle.State.RESUMED) {
                    youTubePlayer.pause()
                    return
                }
                waitingForPlayback = when (state) {
                    PlayerConstants.PlayerState.PLAYING,
                    PlayerConstants.PlayerState.PAUSED,
                    PlayerConstants.PlayerState.ENDED,
                    -> false

                    else -> true
                }
                if (state == PlayerConstants.PlayerState.ENDED) {
                    youTubePlayer.seekTo(0f)
                    youTubePlayer.play()
                }
            }
            override fun onError(youTubePlayer: YouTubePlayer, error: PlayerConstants.PlayerError) {
                if (!holder.disposed) latestError()
            }
        }
        // Forward lifecycle events, but own destruction here to release the WebView exactly once.
        val observer = LifecycleEventObserver { owner, event ->
            if (event == Lifecycle.Event.ON_DESTROY) {
                holder.release()
            } else if (!holder.disposed) {
                holder.view.onStateChanged(owner, event)
                if (event == Lifecycle.Event.ON_PAUSE) holder.player?.pause()
            }
        }
        lifecycle.addObserver(observer)
        holder.view.initialize(
            listener,
            false,
            IFramePlayerOptions.Builder(context).controls(1).fullscreen(0).rel(0).mute(if (muted) 1 else 0).build(),
        )
        onDispose {
            lifecycle.removeObserver(observer)
            holder.player?.removeListener(listener)
            holder.release()
        }
    }
    LaunchedEffect(holder, muted, ready) {
        if (muted) holder.player?.mute() else holder.player?.unMute()
    }
    LaunchedEffect(holder, ready, waitingForPlayback) {
        if (!ready || waitingForPlayback) {
            delay(PLAYER_TIMEOUT_MS)
            if (!holder.disposed) latestError()
        }
    }
    AndroidView(factory = { holder.view }, modifier = Modifier.fillMaxSize())
}

private class ReelPlayerHolder(val view: YouTubePlayerView) {
    var player: YouTubePlayer? = null
    var disposed: Boolean = false
        private set

    fun release() {
        if (disposed) return
        disposed = true
        player?.pause()
        player = null
        view.release()
    }
}
