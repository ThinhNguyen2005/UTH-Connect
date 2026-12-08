package com.giathinh.uthconnect.presentation.reels

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import coil3.compose.AsyncImage
import coil3.imageLoader
import coil3.request.ImageRequest
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.component.UthEmptyState
import com.giathinh.uthconnect.core.designsystem.component.UthSkeletonBlock
import com.giathinh.uthconnect.core.designsystem.component.rememberUthSkeletonProgress
import com.giathinh.uthconnect.core.designsystem.theme.LocalUthBottomBarPadding
import com.giathinh.uthconnect.core.designsystem.theme.UTHConnectTheme
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.core.designsystem.theme.UthPreview
import com.giathinh.uthconnect.core.designsystem.theme.UthTheme
import com.giathinh.uthconnect.domain.model.ReelSourceMetadata
import com.giathinh.uthconnect.domain.model.ReelVideo
import com.giathinh.uthconnect.domain.repository.ResolvedReelStream
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.time.Instant

private const val PLAYER_SETTLE_MS = 80L
private const val PRECACHE_START_DELAY_MS = 250L
private const val SCRIM_MID_STOP = 0.35f
private const val LIKE_POP_SCALE = 1.28f
private const val LIKE_REST_SCALE = 1f

@Composable
fun ReelsScreen(
    state: ReelsUiState,
    onAction: (ReelsAction) -> Unit,
    modifier: Modifier = Modifier,
    isTabActive: Boolean = true,
    isHostResumed: Boolean? = null,
    nativePool: NativeReelPlayerPool? = null,
    onPeekStream: ((String) -> ResolvedReelStream?)? = null,
    onResolveStream: (suspend (String) -> Result<ResolvedReelStream>)? = null,
    onPrefetchStreams: (List<String>) -> Unit = {},
) {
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
            val login = state.message == ReelsMessage.LOGIN_REQUIRED
            val label = context.getString(if (login) R.string.reels_sign_in else R.string.reels_retry)
            if (snackbar.showSnackbar(message, actionLabel = label) == SnackbarResult.ActionPerformed) {
                onAction(if (login) ReelsAction.SignIn else ReelsAction.Retry)
            }
            onAction(ReelsAction.MessageShown)
        }
    }
    LaunchedEffect(state.failed) {
        if (state.failed) {
            val result = snackbar.showSnackbar(
                context.getString(R.string.reels_error_body),
                actionLabel = context.getString(R.string.reels_retry),
            )
            if (result == SnackbarResult.ActionPerformed) onAction(ReelsAction.Retry)
        }
    }
    val bottomBarPadding = LocalUthBottomBarPadding.current
    val hasContent = !state.isLoading && !state.failed && state.videos.isNotEmpty()
    Scaffold(
        modifier = modifier,
        containerColor = if (hasContent) Color.Black else MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0),
        snackbarHost = { SnackbarHost(snackbar, Modifier.padding(bottom = bottomBarPadding)) },
    ) { padding ->
        val fallbackModifier = Modifier
            .fillMaxSize()
            .padding(padding)
            .padding(bottom = bottomBarPadding)
        when {
            state.isLoading -> Box(fallbackModifier, contentAlignment = Alignment.Center) {
                UthSkeletonBlock(rememberUthSkeletonProgress(), Modifier.fillMaxSize())
                CircularProgressIndicator()
            }

            state.failed -> Box(fallbackModifier, contentAlignment = Alignment.Center) {
                UthEmptyState(
                    title = stringResource(R.string.reels_error),
                    body = stringResource(R.string.reels_error_body),
                    actionLabel = stringResource(R.string.reels_retry),
                    onAction = { onAction(ReelsAction.Retry) },
                )
            }

            state.videos.isEmpty() -> Box(fallbackModifier, contentAlignment = Alignment.Center) {
                UthEmptyState(
                    title = stringResource(R.string.reels_empty),
                    body = stringResource(R.string.reels_empty_body),
                    actionLabel = stringResource(R.string.reels_retry),
                    onAction = { onAction(ReelsAction.Retry) },
                )
            }

            else -> ReelsPager(
                state = state,
                isTabActive = isTabActive,
                isHostResumed = isHostResumed,
                nativePool = nativePool,
                bottomBarPadding = bottomBarPadding,
                onAction = onAction,
                onPeekStream = onPeekStream,
                onResolveStream = onResolveStream,
                onPrefetchStreams = onPrefetchStreams,
                onLink = { reel, displayTitle, operation ->
                    val result = performReelLink(context, reel, displayTitle, operation)
                    if (result != null) scope.launch { snackbar.showSnackbar(context.getString(result)) }
                },
                modifier = Modifier.fillMaxSize().padding(padding),
            )
        }
    }
}

@Composable
private fun ReelsPager(
    state: ReelsUiState,
    isTabActive: Boolean,
    isHostResumed: Boolean?,
    nativePool: NativeReelPlayerPool?,
    bottomBarPadding: Dp,
    onAction: (ReelsAction) -> Unit,
    onPeekStream: ((String) -> ResolvedReelStream?)?,
    onResolveStream: (suspend (String) -> Result<ResolvedReelStream>)?,
    onPrefetchStreams: (List<String>) -> Unit,
    onLink: (ReelVideo, String, ReelLinkAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val pager = rememberPagerState { state.videos.size }
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val mediaCache = remember(context, onResolveStream) {
        if (onResolveStream != null) ReelMediaCache.getInstance(context) else null
    }
    val embedPool = remember(context) { SharedReelPlayerPool(context) }
    var activePage by remember { mutableIntStateOf(-1) }
    val bottomScrimBrush = remember {
        Brush.verticalGradient(
            0f to Color.Transparent,
            SCRIM_MID_STOP to Color.Black.copy(alpha = UthDimens.Opacity.ReelScrimMid),
            1f to Color.Black.copy(alpha = UthDimens.Opacity.ReelScrimBottom),
        )
    }

    LaunchedEffect(isTabActive, isHostResumed, lifecycle, nativePool, embedPool) {
        val playbackAllowed = isTabActive && (isHostResumed ?: (lifecycle == Lifecycle.State.RESUMED))
        if (!playbackAllowed) {
            nativePool?.pauseAll()
            embedPool.pauseForScroll()
        }
    }

    DisposableEffect(nativePool, embedPool) {
        onDispose {
            // Keep singleton ExoPlayer decoders warm across tab switches; release only on sign-out.
            nativePool?.pauseAll()
            embedPool.release()
        }
    }

    val imageLoader = context.imageLoader
    LaunchedEffect(pager.settledPage, state.videos, onResolveStream, nativePool) {
        if (nativePool == null) {
            listOf(pager.settledPage - 1, pager.settledPage + 1, pager.settledPage + 2)
                .distinct()
                .mapNotNull { state.videos.getOrNull(it)?.thumbnailUrl }
                .forEach { url ->
                    imageLoader.enqueue(ImageRequest.Builder(context).data(url).build())
                }
        }
        val resolveStream = onResolveStream
        if (resolveStream != null && mediaCache != null) {
            delay(PRECACHE_START_DELAY_MS)
            listOf(pager.settledPage + 1, pager.settledPage + 2, pager.settledPage - 1)
                .distinct()
                .mapNotNull { state.videos.getOrNull(it) }
                .filter { it.hasPlayableSource }
                .forEach { upcoming ->
                    val direct = upcoming.playableDirectUrl
                    if (direct != null) {
                        mediaCache.precacheAwait(
                            upcoming.id,
                            ResolvedReelStream(direct, null, Long.MAX_VALUE),
                        )
                    } else if (upcoming.hasValidVideoId) {
                        resolveStream(upcoming.youtubeVideoId).onSuccess { resolved ->
                            resolved.metadata.authorAvatarUrl?.let { avatarUrl ->
                                imageLoader.enqueue(ImageRequest.Builder(context).data(avatarUrl).build())
                            }
                            mediaCache.precacheAwait(upcoming.youtubeVideoId, resolved)
                        }
                    }
                }
        } else {
            val upcomingVideoIds = listOf(pager.settledPage, pager.settledPage + 1, pager.settledPage + 2)
                .mapNotNull { state.videos.getOrNull(it)?.youtubeVideoId }
            if (upcomingVideoIds.isNotEmpty()) {
                onPrefetchStreams(upcomingVideoIds)
            }
        }
    }

    LaunchedEffect(pager, lifecycle, onResolveStream) {
        snapshotFlow { pager.settledPage to pager.isScrollInProgress }.collectLatest { (page, scrolling) ->
            activePage = -1
            if (scrolling) {
                nativePool?.pauseAll()
                embedPool.pauseForScroll()
            } else if (lifecycle == Lifecycle.State.RESUMED) {
                if (onResolveStream == null) delay(PLAYER_SETTLE_MS)
                activePage = page
            }
        }
    }
    val focusedPage = pager.settledPage
    VerticalPager(
        state = pager,
        beyondViewportPageCount = 1,
        key = { state.videos[it].id },
        modifier = modifier.background(Color.Black),
    ) { page ->
        val reel = state.videos[page]
        val sourceMetadata = state.resolvedMetadata[reel.youtubeVideoId]
        val displayTitle = reel.effectiveTitle(sourceMetadata)
        val pageRole = when (page) {
            focusedPage -> ReelPageRole.ACTIVE
            focusedPage + 1 -> ReelPageRole.PRELOAD_NEXT
            else -> ReelPageRole.INACTIVE
        }
        Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
            ReelPlayer(
                reel = reel,
                pageIndex = page,
                pageRole = pageRole,
                isTabActive = isTabActive,
                isHostResumed = isHostResumed,
                embedActive = activePage == page && !pager.isScrollInProgress && lifecycle == Lifecycle.State.RESUMED,
                scrollInProgress = pager.isScrollInProgress,
                muted = state.muted,
                embedPool = embedPool,
                nativePool = nativePool,
                onPeekStream = onPeekStream,
                onResolveStream = onResolveStream,
                onOpen = { onLink(reel, displayTitle, ReelLinkAction.OPEN) },
                onDoubleTapLike = { if (!reel.isLiked) onAction(ReelsAction.ToggleLike(reel.id)) },
                displayTitle = displayTitle,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = bottomBarPadding),
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(bottomScrimBrush)
                    .padding(bottom = bottomBarPadding + UthDimens.Size.ReelBottomScrimExtraPadding)
                    .padding(top = UthDimens.Spacing.Xxl),
            ) {
                ReelMetadataBlock(
                    reel = reel,
                    sourceMetadata = sourceMetadata,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(
                            start = UthDimens.Spacing.Lg,
                            end = UthDimens.Size.ReelMetadataEndPadding,
                        ),
                )
                ReelActionRail(
                    reel = reel,
                    muted = state.muted,
                    onToggleLike = { onAction(ReelsAction.ToggleLike(reel.id)) },
                    onToggleMute = { onAction(ReelsAction.ToggleMute) },
                    onLink = { onLink(reel, displayTitle, it) },
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = UthDimens.Spacing.Md),
                )
            }
        }
    }
}

@Composable
private fun ReelMetadataBlock(
    reel: ReelVideo,
    sourceMetadata: ReelSourceMetadata?,
    modifier: Modifier = Modifier,
) {
    val ext = UthTheme.extendedColors
    val displayAuthor = reel.effectiveAuthorName(sourceMetadata)
    val displayTitle = reel.effectiveTitle(sourceMetadata)
    val authorInitial = displayAuthor.firstOrNull()?.uppercaseChar()?.toString().orEmpty()
    val avatarUrl = sourceMetadata?.authorAvatarUrl
    var avatarFailed by remember(avatarUrl) { mutableStateOf(false) }
    val validAvatarUrl = avatarUrl?.takeIf { it.isNotBlank() && !avatarFailed }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
    ) {
        if (displayAuthor.isNotBlank() || validAvatarUrl != null || !reel.campus.isNullOrBlank()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
            ) {
                if (validAvatarUrl != null) {
                    AsyncImage(
                        model = validAvatarUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        onError = { avatarFailed = true },
                        modifier = Modifier
                            .size(UthDimens.Size.ReelAuthorAvatar)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = UthDimens.Opacity.HeaderActionFill), CircleShape)
                            .border(
                                width = UthDimens.Size.Stroke,
                                color = Color.White.copy(alpha = UthDimens.Opacity.ReelGlassButtonBorder),
                                shape = CircleShape,
                            ),
                    )
                } else if (authorInitial.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .size(UthDimens.Size.ReelAuthorAvatar)
                            .background(ext.brandVibrant, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = authorInitial,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = ext.brandInk,
                        )
                    }
                }
                if (displayAuthor.isNotBlank()) {
                    Text(
                        text = displayAuthor,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                }
                reel.campus?.takeIf { it.isNotBlank() }?.let { campus ->
                    Surface(
                        shape = UthDimens.Radius.PillShape,
                        color = Color.White.copy(alpha = UthDimens.Opacity.HeaderActionFill),
                    ) {
                        Text(
                            text = campus,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            maxLines = 1,
                            modifier = Modifier.padding(
                                horizontal = UthDimens.Spacing.Sm,
                                vertical = UthDimens.Spacing.Xxs,
                            ),
                        )
                    }
                }
            }
        }
        if (displayTitle.isNotBlank()) {
            Text(
                text = displayTitle,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (reel.description.isNotBlank()) {
            var expanded by rememberSaveable(reel.id) { mutableStateOf(false) }
            var hasOverflow by remember(reel.id) { mutableStateOf(false) }
            Column(
                modifier = Modifier.then(
                    if (hasOverflow || expanded) {
                        Modifier.clickable(role = Role.Button, onClick = { expanded = !expanded })
                    } else {
                        Modifier
                    },
                ),
                verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xxs),
            ) {
                Text(
                    text = reel.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = UthDimens.Opacity.HeaderMetadata),
                    modifier = Modifier
                        .heightIn(max = UthDimens.Size.ReelDescriptionMaxHeight)
                        .verticalScroll(rememberScrollState()),
                    maxLines = if (expanded) Int.MAX_VALUE else 2,
                    overflow = TextOverflow.Ellipsis,
                    onTextLayout = { result ->
                        if (!expanded) hasOverflow = result.hasVisualOverflow
                    },
                )
                if (hasOverflow || expanded) {
                    Text(
                        text = stringResource(if (expanded) R.string.reels_less else R.string.reels_more),
                        color = ext.brandVibrant,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

@Composable
private fun ReelActionRail(
    reel: ReelVideo,
    muted: Boolean,
    onToggleLike: () -> Unit,
    onToggleMute: () -> Unit,
    onLink: (ReelLinkAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    UTHConnectTheme(darkTheme = true) {
        Column(
            modifier = modifier,
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Md),
        ) {
            ReelActionIconButton(
                label = reel.likeCount.toString(),
                contentDescription = stringResource(
                    if (reel.isLiked) R.string.reels_liked else R.string.reels_like,
                    reel.likeCount,
                ),
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onToggleLike()
                },
                highlighted = reel.isLiked,
                tabular = true,
            ) { tint ->
                Icon(
                    imageVector = if (reel.isLiked) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(UthDimens.Size.Icon),
                )
            }
            ReelActionIconButton(
                label = stringResource(if (muted) R.string.reels_unmute else R.string.reels_mute),
                onClick = onToggleMute,
            ) { tint ->
                Icon(
                    painter = painterResource(
                        if (muted) R.drawable.ic_reel_volume_off else R.drawable.ic_reel_volume_on,
                    ),
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(UthDimens.Size.Icon),
                )
            }
            ReelActionIconButton(
                label = stringResource(R.string.reels_share),
                onClick = { onLink(ReelLinkAction.SHARE) },
            ) { tint ->
                Icon(
                    imageVector = Icons.Filled.Share,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(UthDimens.Size.Icon),
                )
            }
            ReelActionIconButton(
                label = stringResource(R.string.reels_copy),
                onClick = { onLink(ReelLinkAction.COPY) },
            ) { tint ->
                Icon(
                    painter = painterResource(R.drawable.ic_ticket_copy),
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(UthDimens.Size.Icon),
                )
            }
            ReelActionIconButton(
                label = stringResource(R.string.reels_open_short),
                contentDescription = stringResource(R.string.reels_open),
                onClick = { onLink(ReelLinkAction.OPEN) },
            ) { tint ->
                Icon(
                    painter = painterResource(R.drawable.ic_nav_reels_outlined),
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(UthDimens.Size.Icon),
                )
            }
        }
    }
}

@Composable
private fun ReelActionIconButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    enabled: Boolean = true,
    highlighted: Boolean = false,
    tabular: Boolean = false,
    icon: @Composable (tint: Color) -> Unit,
) {
    val ext = UthTheme.extendedColors
    val interactionSource = remember { MutableInteractionSource() }
    val targetContainer = if (highlighted) {
        ext.brandVibrant
    } else {
        MaterialTheme.colorScheme.surface.copy(alpha = UthDimens.Opacity.ReelGlassButtonBg)
    }
    val containerColor by animateColorAsState(
        targetValue = targetContainer,
        animationSpec = tween(durationMillis = UthDimens.Motion.LikeColorMillis),
        label = "ReelActionContainerColor",
    )
    val iconTint by animateColorAsState(
        targetValue = if (highlighted) ext.brandInk else Color.White,
        animationSpec = tween(durationMillis = UthDimens.Motion.LikeColorMillis),
        label = "ReelActionIconTint",
    )
    val borderColor by animateColorAsState(
        targetValue = if (highlighted) {
            Color.Transparent
        } else {
            Color.White.copy(alpha = UthDimens.Opacity.ReelGlassButtonBorder)
        },
        animationSpec = tween(durationMillis = UthDimens.Motion.LikeColorMillis),
        label = "ReelActionBorderColor",
    )
    val popScale = remember { Animatable(LIKE_REST_SCALE) }
    var wasHighlighted by remember { mutableStateOf(highlighted) }
    LaunchedEffect(highlighted) {
        if (highlighted && !wasHighlighted) {
            popScale.snapTo(LIKE_POP_SCALE)
            popScale.animateTo(
                targetValue = LIKE_REST_SCALE,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium,
                ),
            )
        }
        wasHighlighted = highlighted
    }

    val baseStyle = MaterialTheme.typography.labelSmall
    val labelStyle = if (tabular) baseStyle.copy(fontFeatureSettings = "tnum") else baseStyle

    Column(
        modifier = modifier
            .width(UthDimens.Size.ReelActionRailWidth)
            .semantics(mergeDescendants = true) {
                if (contentDescription != null) this.contentDescription = contentDescription
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs),
    ) {
        Surface(
            shape = CircleShape,
            color = containerColor,
            border = BorderStroke(UthDimens.Size.Stroke, borderColor),
            modifier = Modifier
                .size(UthDimens.Size.MinTouchTarget)
                .clip(CircleShape)
                .indication(
                    interactionSource = interactionSource,
                    indication = ripple(bounded = true, color = iconTint),
                ),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.graphicsLayer {
                    scaleX = popScale.value
                    scaleY = popScale.value
                },
            ) {
                icon(iconTint)
            }
        }
        if (tabular) {
            AnimatedContent(
                targetState = label,
                transitionSpec = {
                    val enter = slideInVertically(tween(UthDimens.Motion.LikeCounterMillis)) { it / 2 } +
                        fadeIn(tween(UthDimens.Motion.LikeCounterMillis))
                    val exit = slideOutVertically(tween(UthDimens.Motion.LikeCounterMillis)) { -it / 2 } +
                        fadeOut(tween(UthDimens.Motion.LikeCounterMillis))
                    (enter togetherWith exit).using(SizeTransform(clip = false))
                },
                label = "ReelLikeCounter",
            ) { animatedLabel ->
                Text(
                    text = animatedLabel,
                    style = labelStyle,
                    fontWeight = if (highlighted) FontWeight.Bold else FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        } else {
            Text(
                text = label,
                style = labelStyle,
                fontWeight = if (highlighted) FontWeight.Bold else FontWeight.SemiBold,
                color = Color.White,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private enum class ReelLinkAction { OPEN, COPY, SHARE }

private fun performReelLink(
    context: Context,
    reel: ReelVideo,
    displayTitle: String,
    action: ReelLinkAction,
): Int? {
    val targetUrl = reel.shareableUrl ?: return R.string.reels_player_error
    return try {
        when (action) {
            ReelLinkAction.COPY -> {
                val clipLabel = displayTitle.ifBlank { reel.youtubeVideoId }
                val clip = ClipData.newPlainText(clipLabel, targetUrl)
                context.getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
                R.string.reels_copied
            }

            ReelLinkAction.SHARE -> {
                val intent = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, targetUrl)
                context.startActivity(Intent.createChooser(intent, context.getString(R.string.reels_share)))
                null
            }

            ReelLinkAction.OPEN -> {
                // HTTPS resolves to the YouTube app when installed, otherwise to the browser.
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(targetUrl)))
                null
            }
        }
    } catch (_: ActivityNotFoundException) {
        R.string.reels_no_handler
    } catch (_: SecurityException) {
        R.string.reels_no_handler
    }
}

@Preview(name = "Reels Light", showBackground = true)
@Composable
internal fun ReelsScreenLightPreview() = UthPreview(darkTheme = false) {
    ReelsScreen(
        state = ReelsUiState(
            isLoading = false,
            videos = persistentListOf(
                ReelVideo(
                    id = "preview-1",
                    youtubeVideoId = "naeaYcV18wc",
                    title = "Build adaptive layouts with Grid and FlexBox in Jetpack Compose",
                    description = "Optional public Android Developers short demo.",
                    authorName = "Android Developers",
                    campus = null,
                    aspectRatio = "9:16",
                    sortOrder = 1,
                    createdAt = Instant.EPOCH,
                    likeCount = 42,
                    isLiked = true,
                ),
            ),
        ),
        onAction = {},
    )
}

@Preview(name = "Reels Dark", showBackground = true)
@Composable
internal fun ReelsScreenDarkPreview() = UthPreview(darkTheme = true) {
    ReelsScreen(
        state = ReelsUiState(
            isLoading = false,
            videos = persistentListOf(
                ReelVideo(
                    id = "preview-1",
                    youtubeVideoId = "naeaYcV18wc",
                    title = "Build adaptive layouts with Grid and FlexBox in Jetpack Compose",
                    description = "Optional public Android Developers short demo.",
                    authorName = "Android Developers",
                    campus = null,
                    aspectRatio = "9:16",
                    sortOrder = 1,
                    createdAt = Instant.EPOCH,
                    likeCount = 18,
                    isLiked = false,
                ),
            ),
        ),
        onAction = {},
    )
}
