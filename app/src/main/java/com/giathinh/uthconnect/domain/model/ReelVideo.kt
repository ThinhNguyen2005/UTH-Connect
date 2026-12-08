package com.giathinh.uthconnect.domain.model

import androidx.compose.runtime.Immutable
import java.time.Instant

@Immutable
data class ReelSourceMetadata(
    val title: String? = null,
    val authorName: String? = null,
    val authorAvatarUrl: String? = null,
) {
    val hasAnyField: Boolean
        get() = !title.isNullOrBlank() || !authorName.isNullOrBlank() || !authorAvatarUrl.isNullOrBlank()
}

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
    val directVideoUrl: String? = null,
) {
    val hasValidVideoId: Boolean get() = VIDEO_ID.matches(youtubeVideoId)

    val playableDirectUrl: String?
        get() = directVideoUrl?.trim()?.takeIf { DIRECT_HTTPS_URL.matches(it) }

    val hasPlayableSource: Boolean
        get() = playableDirectUrl != null || hasValidVideoId

    val watchUrl: String
        get() {
            require(hasValidVideoId)
            return "https://www.youtube.com/watch?v=$youtubeVideoId"
        }

    val shareableUrl: String?
        get() = when {
            hasValidVideoId -> watchUrl
            else -> playableDirectUrl
        }

    val thumbnailUrl: String?
        get() = if (hasValidVideoId) {
            "https://i.ytimg.com/vi/$youtubeVideoId/hqdefault.jpg"
        } else {
            null
        }

    fun effectiveTitle(source: ReelSourceMetadata?): String {
        val fallback = source?.title?.trim().orEmpty()
        return title.trim().ifEmpty { fallback }
    }

    fun effectiveAuthorName(source: ReelSourceMetadata?): String {
        val fallback = source?.authorName?.trim().orEmpty()
        return authorName.trim().ifEmpty { fallback }
    }

    private companion object {
        val VIDEO_ID = Regex("[A-Za-z0-9_-]{11}")
        val DIRECT_HTTPS_URL = Regex("^https://\\S+$")
    }
}

data class ReelLikeResult(val isLiked: Boolean, val likeCount: Long)
