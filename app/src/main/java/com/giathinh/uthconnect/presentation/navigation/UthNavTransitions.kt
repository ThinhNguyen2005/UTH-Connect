package com.giathinh.uthconnect.presentation.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedContentTransitionScope.SlideDirection
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.ui.unit.IntOffset
import androidx.navigation.NavBackStackEntry
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens

private const val PARALLAX_OFFSET_DIVISOR = 4

internal enum class NavTransitionKind {
    REELS_FADE,
    TAB_FORWARD,
    TAB_BACKWARD,
    HIERARCHICAL_PUSH,
    HIERARCHICAL_POP,
}

internal fun classifyNavTransition(
    initialTab: UthDestination?,
    targetTab: UthDestination?,
    isPop: Boolean,
): NavTransitionKind = when {
    initialTab == UthDestination.REELS || targetTab == UthDestination.REELS -> NavTransitionKind.REELS_FADE

    initialTab != null && targetTab != null -> {
        if (targetTab.ordinal >= initialTab.ordinal) {
            NavTransitionKind.TAB_FORWARD
        } else {
            NavTransitionKind.TAB_BACKWARD
        }
    }

    isPop || targetTab != null -> NavTransitionKind.HIERARCHICAL_POP

    else -> NavTransitionKind.HIERARCHICAL_PUSH
}

/**
 * Uses `AnimatedContentTransitionScope.slideIntoContainer` / `slideOutOfContainer` so container-sized
 * GPU layer translations match dock tab order; video routes fade without translating the texture.
 */
internal fun uthNavEnterTransition(): AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
    resolveEnterTransition(
        kind = classifyNavTransition(
            initialTab = UthDestination.sideTabFrom(initialState.destination),
            targetTab = UthDestination.sideTabFrom(targetState.destination),
            isPop = false,
        ),
    )
}

internal fun uthNavExitTransition(): AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
    resolveExitTransition(
        kind = classifyNavTransition(
            initialTab = UthDestination.sideTabFrom(initialState.destination),
            targetTab = UthDestination.sideTabFrom(targetState.destination),
            isPop = false,
        ),
    )
}

internal fun uthNavPopEnterTransition(): AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
    resolveEnterTransition(
        kind = classifyNavTransition(
            initialTab = UthDestination.sideTabFrom(initialState.destination),
            targetTab = UthDestination.sideTabFrom(targetState.destination),
            isPop = true,
        ),
    )
}

internal fun uthNavPopExitTransition(): AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
    resolveExitTransition(
        kind = classifyNavTransition(
            initialTab = UthDestination.sideTabFrom(initialState.destination),
            targetTab = UthDestination.sideTabFrom(targetState.destination),
            isPop = true,
        ),
    )
}

private fun AnimatedContentTransitionScope<NavBackStackEntry>.resolveEnterTransition(
    kind: NavTransitionKind,
): EnterTransition {
    val slideSpec = tween<IntOffset>(
        durationMillis = UthDimens.Motion.RouteSlideMillis,
        easing = FastOutSlowInEasing,
    )
    val fadeSpec = tween<Float>(
        durationMillis = UthDimens.Motion.RouteFadeMillis,
        easing = FastOutSlowInEasing,
    )
    return when (kind) {
        NavTransitionKind.REELS_FADE -> fadeIn(fadeSpec)

        NavTransitionKind.TAB_FORWARD ->
            slideIntoContainer(towards = SlideDirection.Start, animationSpec = slideSpec) + fadeIn(fadeSpec)

        NavTransitionKind.TAB_BACKWARD ->
            slideIntoContainer(towards = SlideDirection.End, animationSpec = slideSpec) + fadeIn(fadeSpec)

        NavTransitionKind.HIERARCHICAL_PUSH ->
            slideIntoContainer(towards = SlideDirection.Start, animationSpec = slideSpec) + fadeIn(fadeSpec)

        NavTransitionKind.HIERARCHICAL_POP ->
            slideIntoContainer(towards = SlideDirection.End, animationSpec = slideSpec) {
                it / PARALLAX_OFFSET_DIVISOR
            } + fadeIn(fadeSpec)
    }
}

private fun AnimatedContentTransitionScope<NavBackStackEntry>.resolveExitTransition(
    kind: NavTransitionKind,
): ExitTransition {
    val slideSpec = tween<IntOffset>(
        durationMillis = UthDimens.Motion.RouteSlideMillis,
        easing = FastOutSlowInEasing,
    )
    val fadeSpec = tween<Float>(
        durationMillis = UthDimens.Motion.RouteFadeMillis,
        easing = FastOutSlowInEasing,
    )
    return when (kind) {
        NavTransitionKind.REELS_FADE -> fadeOut(fadeSpec)

        NavTransitionKind.TAB_FORWARD ->
            slideOutOfContainer(towards = SlideDirection.Start, animationSpec = slideSpec) + fadeOut(fadeSpec)

        NavTransitionKind.TAB_BACKWARD ->
            slideOutOfContainer(towards = SlideDirection.End, animationSpec = slideSpec) + fadeOut(fadeSpec)

        NavTransitionKind.HIERARCHICAL_PUSH ->
            slideOutOfContainer(towards = SlideDirection.Start, animationSpec = slideSpec) {
                it / PARALLAX_OFFSET_DIVISOR
            } + fadeOut(fadeSpec)

        NavTransitionKind.HIERARCHICAL_POP ->
            slideOutOfContainer(towards = SlideDirection.End, animationSpec = slideSpec) + fadeOut(fadeSpec)
    }
}
