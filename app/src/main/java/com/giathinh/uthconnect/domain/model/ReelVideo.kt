package com.giathinh.uthconnect.domain.model

import androidx.compose.runtime.Immutable
import java.time.Instant

@Immutable
data class ReelVideo(
    val id: String,
    val youtubeVideoId: String,
    val title: String,
    val description: String,
    val authorName: String,
    val campus: String?,
    val aspectRatio: String,
    val sortOrder: Int,
    val createdAt: Instant,
    val likeCount: Long,
    val isLiked: Boolean,
) {
    val hasValidVideoId: Boolean get() = VIDEO_ID.matches(youtubeVideoId)
    val watchUrl: String get() {
        require(hasValidVideoId)
        return "https://www.youtube.com/watch?v=$youtubeVideoId"
    }
    val thumbnailUrl: String? get() = if (hasValidVideoId) {
        "https://i.ytimg.com/vi/$youtubeVideoId/hqdefault.jpg"
    } else {
        null
    }

    private companion object {
        val VIDEO_ID = Regex("[A-Za-z0-9_-]{11}")
    }
}

data class ReelLikeResult(val isLiked: Boolean, val likeCount: Long)
