package com.giathinh.uthconnect.presentation.reels

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.component.UthEmptyState
import com.giathinh.uthconnect.core.designsystem.component.UthSkeletonBlock
import com.giathinh.uthconnect.core.designsystem.component.rememberUthSkeletonProgress
import com.giathinh.uthconnect.domain.model.ReelVideo
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

private const val PLAYER_SETTLE_MS = 200L

@Composable
fun ReelsScreen(state: ReelsUiState, onAction: (ReelsAction) -> Unit, modifier: Modifier = Modifier) {
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val message = when (state.message) {
        ReelsMessage.LOGIN_REQUIRED -> stringResource(R.string.reels_login_required)
        ReelsMessage.LIKE_FAILED -> stringResource(R.string.reels_like_failed)
        null -> null
    }
    LaunchedEffect(message) {
        if (message != null) {
            snackbar.showSnackbar(message)
            onAction(ReelsAction.MessageShown)
        }
    }
    Scaffold(modifier = modifier, snackbarHost = { SnackbarHost(snackbar) }) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when {
                state.isLoading -> UthSkeletonBlock(rememberUthSkeletonProgress(), Modifier.fillMaxSize())

                state.failed -> UthEmptyState(
                    title = stringResource(R.string.reels_error),
                    body = stringResource(R.string.reels_error_body),
                    actionLabel = stringResource(R.string.reels_retry),
                    onAction = { onAction(ReelsAction.Retry) },
                )

                state.videos.isEmpty() -> UthEmptyState(
                    title = stringResource(R.string.reels_empty),
                    body = stringResource(R.string.reels_empty_body),
                )

                else -> ReelsPager(
                    state = state,
                    onAction = onAction,
                    onLink = { reel, operation ->
                        val result = performReelLink(context, reel, operation)
                        if (result != null) scope.launch { snackbar.showSnackbar(context.getString(result)) }
                    },
                )
            }
        }
    }
}

@Composable
private fun ReelsPager(
    state: ReelsUiState,
    onAction: (ReelsAction) -> Unit,
    onLink: (ReelVideo, ReelLinkAction) -> Unit,
) {
    val pager = rememberPagerState { state.videos.size }
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    var activePage by remember { mutableIntStateOf(-1) }
    LaunchedEffect(pager, lifecycle) {
        snapshotFlow { pager.settledPage to pager.isScrollInProgress }.collectLatest { (page, scrolling) ->
            activePage = -1
            if (!scrolling && lifecycle == Lifecycle.State.RESUMED) {
                delay(PLAYER_SETTLE_MS)
                activePage = page
            }
        }
    }
    VerticalPager(
        state = pager,
        beyondViewportPageCount = 0,
        key = { state.videos[it].id },
        modifier = Modifier.fillMaxSize(),
    ) { page ->
        val reel = state.videos[page]
        Column(Modifier.fillMaxSize().padding(8.dp)) {
            ReelPlayer(
                reel = reel,
                active = activePage == page && !pager.isScrollInProgress && lifecycle == Lifecycle.State.RESUMED,
                muted = state.muted,
                onOpen = { onLink(reel, ReelLinkAction.OPEN) },
                modifier = Modifier.weight(1f).fillMaxWidth(),
            )
            Text(
                text = reel.title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(listOfNotNull(reel.authorName.takeIf { it.isNotBlank() }, reel.campus).joinToString(" · "))
            if (reel.description.isNotBlank()) Text(reel.description, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(
                    onClick = { onAction(ReelsAction.ToggleLike(reel.id)) },
                    enabled = reel.id !in state.pendingLikes,
                ) {
                    val labelRes = if (reel.isLiked) R.string.reels_liked else R.string.reels_like
                    Text(stringResource(labelRes, reel.likeCount))
                }
                TextButton(onClick = { onAction(ReelsAction.ToggleMute) }) {
                    Text(stringResource(if (state.muted) R.string.reels_unmute else R.string.reels_mute))
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = { onLink(reel, ReelLinkAction.COPY) }) {
                    Text(stringResource(R.string.reels_copy))
                }
                TextButton(onClick = { onLink(reel, ReelLinkAction.SHARE) }) {
                    Text(stringResource(R.string.reels_share))
                }
                TextButton(onClick = { onLink(reel, ReelLinkAction.OPEN) }) {
                    Text(stringResource(R.string.reels_open))
                }
            }
        }
    }
}

private enum class ReelLinkAction { OPEN, COPY, SHARE }

private fun performReelLink(context: Context, reel: ReelVideo, action: ReelLinkAction): Int? {
    if (!reel.hasValidVideoId) return R.string.reels_player_error
    return try {
        when (action) {
            ReelLinkAction.COPY -> {
                val clip = ClipData.newPlainText(reel.title, reel.watchUrl)
                context.getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
                R.string.reels_copied
            }

            ReelLinkAction.SHARE -> {
                val intent = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, reel.watchUrl)
                context.startActivity(Intent.createChooser(intent, context.getString(R.string.reels_share)))
                null
            }

            ReelLinkAction.OPEN -> {
                // HTTPS resolves to the YouTube app when installed, otherwise to the browser.
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(reel.watchUrl)))
                null
            }
        }
    } catch (_: ActivityNotFoundException) {
        R.string.reels_no_handler
    } catch (_: SecurityException) {
        R.string.reels_no_handler
    }
}
