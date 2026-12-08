package com.giathinh.uthconnect.presentation.publishannouncement

import android.graphics.Bitmap
import android.util.Base64
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.theme.UTHConnectTheme
import com.giathinh.uthconnect.data.repository.announcementInsertBody
import com.giathinh.uthconnect.data.repository.asAnnouncement
import com.giathinh.uthconnect.data.repository.toAnnouncementDetail
import com.giathinh.uthconnect.data.repository.toUniversityNotification
import com.giathinh.uthconnect.domain.model.AnnouncementAudience
import com.giathinh.uthconnect.domain.model.AnnouncementCoverImage
import com.giathinh.uthconnect.domain.model.AnnouncementDraft
import com.giathinh.uthconnect.domain.model.NotificationCategory
import com.giathinh.uthconnect.domain.model.PostNotification
import com.giathinh.uthconnect.presentation.announcement.AnnouncementScreen
import com.giathinh.uthconnect.presentation.announcement.AnnouncementUiState
import com.giathinh.uthconnect.presentation.home.AnnouncementList
import com.giathinh.uthconnect.presentation.notification.NotificationAction
import com.giathinh.uthconnect.presentation.notification.NotificationScreen
import com.giathinh.uthconnect.presentation.notification.NotificationUiState
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Rule
import org.junit.Test
import java.io.ByteArrayOutputStream
import kotlin.math.abs

class AnnouncementCoverUiTest {
    @get:Rule val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun coverPreviewCanBeSelectedReplacedAndRemoved() {
        val state = mutableStateOf(PublishAnnouncementUiState(access = PublishAnnouncementAccess.ALLOWED))
        val firstCover = AnnouncementCoverImage(magentaImage())
        val nextCover = AnnouncementCoverImage(magentaImage())
        composeRule.setContent {
            UTHConnectTheme {
                PublishAnnouncementScreen(
                    state = state.value,
                    onAction = { action ->
                        if (action == PublishAnnouncementAction.RemoveCover) {
                            state.value = state.value.copy(coverImage = null)
                        }
                    },
                    onBack = {},
                    onPickCover = {
                        val image = if (state.value.coverImage == null) firstCover else nextCover
                        state.value = state.value.copy(coverImage = image)
                    },
                )
            }
        }
        tap(R.string.publish_announcement_cover_choose)
        val preview = composeRule.onNodeWithContentDescription(
            composeRule.activity.getString(R.string.publish_announcement_cover_preview),
        )
        preview.performScrollTo().assertIsDisplayed()
        waitForImageColors(listOf(Color.Magenta)) { preview.captureToImage().toPixelMap() }

        tap(R.string.publish_announcement_cover_change)
        composeRule.runOnIdle { check(state.value.coverImage === nextCover) }
        tap(R.string.publish_announcement_cover_remove)
        preview.assertDoesNotExist()
    }

    @Test
    fun publishedPosterIsRenderedInHomeCardAndShowsBothEdgesInDetail() {
        val notification = postedPoster()
        val openDetail = mutableStateOf(false)
        composeRule.setContent {
            UTHConnectTheme {
                if (openDetail.value) {
                    AnnouncementScreen(
                        uiState = AnnouncementUiState(isLoading = false, detail = notification.toAnnouncementDetail()),
                        onAction = {},
                        onBack = {},
                        onShare = {},
                    )
                } else {
                    Box(Modifier.testTag(HOME_CARD)) {
                        AnnouncementList(listOf(notification.asAnnouncement()), onOpen = { openDetail.value = true })
                    }
                }
            }
        }

        waitForImageColors(listOf(Color.Magenta)) { composeRule.onNodeWithTag(HOME_CARD).captureToImage().toPixelMap() }
        composeRule.onNodeWithText(notification.title).performClick()

        val cover = composeRule.onNodeWithContentDescription(notification.title)
        cover.assertIsDisplayed()
        waitForImageColors(listOf(Color.Red, Color.Cyan)) { cover.captureToImage().toPixelMap() }
    }

    @Test
    fun expandedInboxNotificationShowsBothPosterEdges() {
        val notification = postedPoster()
        val state = mutableStateOf(NotificationUiState(notifications = listOf(notification)))
        composeRule.setContent {
            UTHConnectTheme {
                NotificationScreen(
                    uiState = state.value,
                    onAction = { action ->
                        if (action is NotificationAction.ClickNotification) {
                            state.value = state.value.copy(detailId = action.notificationId)
                        }
                    },
                )
            }
        }

        composeRule.onNodeWithText(notification.title).performClick()
        val cover = composeRule.onNodeWithContentDescription(notification.title, useUnmergedTree = true)
        cover.performScrollTo().assertIsDisplayed()
        waitForImageColors(listOf(Color.Red, Color.Cyan)) { cover.captureToImage().toPixelMap() }
    }

    private fun postedPoster(): PostNotification {
        val coverUrl = "data:image/png;base64,${Base64.encodeToString(posterImage(), Base64.NO_WRAP)}"
        val draft = AnnouncementDraft(
            title = "Exam schedule",
            content = "Exams on Monday",
            category = NotificationCategory.ACADEMIC,
            audience = AnnouncementAudience.Campus,
        )
        return buildJsonObject {
            announcementInsertBody(draft, "UTH", coverUrl).forEach { (key, value) -> put(key, value) }
            put("id", "scheduled-exam")
            put("published_at", "2026-12-09T08:00:00+00:00")
        }.toUniversityNotification()
    }

    private fun tap(resource: Int) {
        composeRule.onNodeWithText(composeRule.activity.getString(resource)).performScrollTo().performClick()
    }

    private fun waitForImageColors(colors: List<Color>, pixels: () -> PixelMap) {
        composeRule.waitUntil(timeoutMillis = 5_000) {
            val image = pixels()
            colors.all { expected ->
                (0 until image.width step 4).any { x ->
                    (0 until image.height step 4).any { y ->
                        val pixel = image[x, y]
                        abs(pixel.red - expected.red) < 0.1f &&
                            abs(pixel.green - expected.green) < 0.1f &&
                            abs(pixel.blue - expected.blue) < 0.1f
                    }
                }
            }
        }
    }

    private fun magentaImage(): ByteArray = testImage(width = 32, height = 32) { android.graphics.Color.MAGENTA }

    private fun posterImage(): ByteArray = testImage(width = 32, height = 64) { row ->
        when {
            row < 16 -> android.graphics.Color.RED
            row >= 48 -> android.graphics.Color.CYAN
            else -> android.graphics.Color.MAGENTA
        }
    }

    private fun testImage(width: Int, height: Int, colorAtRow: (Int) -> Int): ByteArray {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        try {
            val colors = IntArray(width * height) { colorAtRow(it / width) }
            bitmap.setPixels(colors, 0, width, 0, 0, width, height)
            return ByteArrayOutputStream().use { output ->
                check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, output))
                output.toByteArray()
            }
        } finally {
            bitmap.recycle()
        }
    }

    private companion object {
        const val HOME_CARD = "announcement-card"
    }
}
