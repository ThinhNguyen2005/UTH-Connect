package com.giathinh.uthconnect.presentation.reels

import com.giathinh.uthconnect.domain.repository.ResolvedReelStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReelPlayerLifecycleTest {
    @Test
    fun startsOnlyWhenReadyResumedAndNotAlreadyLoaded() {
        assertFalse(canLoadReelVideo(ready = false, resumed = true, disposed = false, alreadyLoaded = false))
        assertFalse(canLoadReelVideo(ready = true, resumed = false, disposed = false, alreadyLoaded = false))
        assertFalse(canLoadReelVideo(ready = true, resumed = true, disposed = true, alreadyLoaded = false))
        assertFalse(canLoadReelVideo(ready = true, resumed = true, disposed = false, alreadyLoaded = true))
        assertTrue(canLoadReelVideo(ready = true, resumed = true, disposed = false, alreadyLoaded = false))
    }

    @Test
    fun resumesOnlyWhenAlreadyLoadedResumedAndNotUserPaused() {
        assertFalse(
            canResumeReelVideo(
                ready = false,
                resumed = true,
                disposed = false,
                alreadyLoaded = true,
                userPaused = false,
            ),
        )
        assertFalse(
            canResumeReelVideo(
                ready = true,
                resumed = false,
                disposed = false,
                alreadyLoaded = true,
                userPaused = false,
            ),
        )
        assertFalse(
            canResumeReelVideo(
                ready = true,
                resumed = true,
                disposed = true,
                alreadyLoaded = true,
                userPaused = false,
            ),
        )
        assertFalse(
            canResumeReelVideo(
                ready = true,
                resumed = true,
                disposed = false,
                alreadyLoaded = false,
                userPaused = false,
            ),
        )
        assertFalse(
            canResumeReelVideo(
                ready = true,
                resumed = true,
                disposed = false,
                alreadyLoaded = true,
                userPaused = true,
            ),
        )
        assertTrue(
            canResumeReelVideo(
                ready = true,
                resumed = true,
                disposed = false,
                alreadyLoaded = true,
                userPaused = false,
            ),
        )
    }

    @Test
    fun initialResolutionUsesWarmStreamSynchronouslyWithoutResolvingFlash() {
        val warm = ResolvedReelStream("https://cdn.example/v.mp4", null, expiresAtMs = 5_000L)
        assertEquals(
            StreamResolutionState.NativeReady(warm),
            initialStreamResolutionState(
                directUrl = null,
                peekedStream = warm,
                hasNativeResolver = true,
                hasValidYoutubeId = true,
                nowMs = 1_000L,
            ),
        )
        assertEquals(
            StreamResolutionState.Resolving,
            initialStreamResolutionState(
                directUrl = null,
                peekedStream = warm,
                hasNativeResolver = true,
                hasValidYoutubeId = true,
                nowMs = 5_000L,
            ),
        )
        assertEquals(
            StreamResolutionState.Resolving,
            initialStreamResolutionState(
                directUrl = null,
                peekedStream = null,
                hasNativeResolver = true,
                hasValidYoutubeId = true,
                nowMs = 1_000L,
            ),
        )
    }

    @Test
    fun nativePlaybackRunsDuringTabSlideInAndPausesOnTabLeave() {
        assertTrue(
            shouldPlayNativeReel(
                isTabActive = true,
                isActivePage = true,
                scrollInProgress = false,
                isLifecycleStarted = true,
                userPaused = false,
            ),
        )
        assertFalse(
            shouldPlayNativeReel(
                isTabActive = false,
                isActivePage = true,
                scrollInProgress = false,
                isLifecycleStarted = true,
                userPaused = false,
            ),
        )
        assertFalse(
            shouldPlayNativeReel(
                isTabActive = true,
                isActivePage = true,
                scrollInProgress = true,
                isLifecycleStarted = true,
                userPaused = false,
            ),
        )
        assertFalse(
            shouldPlayNativeReel(
                isTabActive = true,
                isActivePage = true,
                scrollInProgress = false,
                isLifecycleStarted = false,
                userPaused = false,
            ),
        )
    }
}
