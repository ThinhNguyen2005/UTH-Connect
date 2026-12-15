package com.giathinh.uthconnect.data.repository

import com.giathinh.uthconnect.core.util.parseSupabaseTimestamp
import com.giathinh.uthconnect.domain.model.ReelVideo
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
internal data class ReelVideoDto(
    val id: String,
    @SerialName("youtube_video_id") val youtubeVideoId: String,
    val title: String = "",
    val description: String? = null,
    @SerialName("author_name") val authorName: String? = null,
    @SerialName("author_label") val authorLabel: String? = null,
    val campus: String? = null,
    @SerialName("aspect_ratio") val aspectRatio: String = "9:16",
    @SerialName("sort_order") val sortOrder: Int = 0,
    @SerialName("created_at") val createdAt: String,
    @SerialName("like_count") val likeCount: Long = 0,
    @SerialName("direct_video_url") val directVideoUrl: String? = null,
    @SerialName("reels_likes") val likes: List<ReelLikeDto> = emptyList(),
) {
    fun toDomain(userId: String?) = ReelVideo(
        id = id,
        youtubeVideoId = youtubeVideoId,
        title = title,
        description = description.orEmpty(),
        authorName = authorName ?: authorLabel.orEmpty(),
        campus = campus,
        aspectRatio = aspectRatio,
        sortOrder = sortOrder,
        createdAt = parseSupabaseTimestamp(createdAt),
        likeCount = likeCount.also { require(it >= 0) },
        isLiked = userId != null && likes.any { it.userId == userId },
        directVideoUrl = directVideoUrl,
    )
}

@Serializable
internal data class ReelLikeDto(@SerialName("user_id") val userId: String)
