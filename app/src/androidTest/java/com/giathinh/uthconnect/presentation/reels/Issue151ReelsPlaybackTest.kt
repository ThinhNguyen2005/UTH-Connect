package com.giathinh.uthconnect.presentation.reels

import android.util.Log
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.annotation.OptIn
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.media3.common.util.UnstableApi
import androidx.test.platform.app.InstrumentationRegistry
import com.giathinh.uthconnect.core.designsystem.theme.UTHConnectTheme
import com.giathinh.uthconnect.data.reels.NewPipeReelStreamResolver
import com.giathinh.uthconnect.data.repository.ReelVideoDto
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.PlayerConstants
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.YouTubePlayer
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.listeners.AbstractYouTubePlayerListener
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.views.YouTubePlayerView
import kotlinx.collections.immutable.persistentListOf
import kotlinx.serialization.json.Json
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

@OptIn(UnstableApi::class)
class Issue151ReelsPlaybackTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun requirePlaybackOptIn() {
        assumeTrue(
            "Run with the issue151Playback instrumentation argument set to true",
            InstrumentationRegistry.getArguments().getString("issue151Playback") == "true",
        )
    }

    @Test fun campusTourPlays() = play(0)

    @Test fun studentFestivalPlays() = play(1)

    @Test fun studyAdvicePlays() = play(2)

    @Test fun bridgeSimulatorPlays() = play(3)

    private fun play(index: Int) {
        val instrument = InstrumentationRegistry.getInstrumentation()
        val fixture = instrument.context.assets.open("issue151-reels.json").bufferedReader().use { it.readText() }
        val reel = Json.decodeFromString<List<ReelVideoDto>>(fixture)[index].toDomain(null)
        val resolver = NewPipeReelStreamResolver()
        val pool = NativeReelPlayerPool(compose.activity)
        val embed = EmbedProgress()
        var playerView: YouTubePlayerView? = null
        var nativeTimeMs = 0L
        var nativeShape = ""
        var nativeError = ""
        var resolverIssue = ""
        var playback = ""
        try {
            compose.setContent {
                UTHConnectTheme {
                    ReelsScreen(
                        state = ReelsUiState(isLoading = false, videos = persistentListOf(reel)),
                        onAction = {},
                        nativePool = pool,
                        onPeekStream = resolver::peekStream,
                        onResolveStream = { videoId ->
                            resolver.resolve(videoId).also { result ->
                                resolverIssue = result.exceptionOrNull()?.javaClass?.simpleName.orEmpty()
                            }
                        },
                    )
                }
            }
            compose.onNodeWithText(reel.title).assertIsDisplayed()
            compose.waitUntil(timeoutMillis = 55_000) {
                instrument.runOnMainSync {
                    val player = pool.playerForSlot(0)
                    nativeTimeMs = player.currentPosition
                    val videoSize = player.videoSize
                    nativeShape = "${videoSize.width}x${videoSize.height}"
                    nativeError = player.playerError?.errorCodeName.orEmpty()
                    if (player.isPlaying && videoSize.width > 0 && videoSize.height > videoSize.width &&
                        nativeTimeMs >= 1_500
                    ) {
                        playback = "Media3"
                    }

                    findYouTubeView(compose.activity.window.decorView)?.let { view ->
                        if (view !== playerView) {
                            playerView = view
                            view.addYouTubePlayerListener(embed)
                        }
                    }
                    if (embed.videoId == reel.youtubeVideoId && embed.playing && embed.seconds >= 1.5f) {
                        playback = "YouTube embed"
                    }
                }
                playback.isNotEmpty()
            }
        } finally {
            Log.i(
                "Issue151Playback",
                "${reel.youtubeVideoId} engine=$playback nativeMs=$nativeTimeMs size=$nativeShape " +
                    "embedSeconds=${embed.seconds} resolver=$resolverIssue " +
                    "nativeError=$nativeError embedError=${embed.error}",
            )
            instrument.runOnMainSync { pool.releaseAll() }
        }
    }

    private fun findYouTubeView(view: View): YouTubePlayerView? = when (view) {
        is YouTubePlayerView -> view
        is ViewGroup -> (0 until view.childCount).firstNotNullOfOrNull { findYouTubeView(view.getChildAt(it)) }
        else -> null
    }

    private class EmbedProgress : AbstractYouTubePlayerListener() {
        var videoId: String? = null
        var seconds = 0f
        var playing = false
        var error: PlayerConstants.PlayerError? = null

        override fun onVideoId(youTubePlayer: YouTubePlayer, videoId: String) {
            this.videoId = videoId
        }

        override fun onCurrentSecond(youTubePlayer: YouTubePlayer, second: Float) {
            seconds = second
        }

        override fun onStateChange(youTubePlayer: YouTubePlayer, state: PlayerConstants.PlayerState) {
            playing = state == PlayerConstants.PlayerState.PLAYING
        }

        override fun onError(youTubePlayer: YouTubePlayer, error: PlayerConstants.PlayerError) {
            this.error = error
        }
    }
}
