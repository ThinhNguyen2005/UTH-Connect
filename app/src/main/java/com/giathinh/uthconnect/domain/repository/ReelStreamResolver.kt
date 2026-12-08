package com.giathinh.uthconnect.domain.repository

import androidx.compose.runtime.Immutable
import com.giathinh.uthconnect.domain.model.ReelSourceMetadata

@Immutable
data class ResolvedReelStream(
    val videoUrl: String,
    val audioUrl: String?,
    val expiresAtMs: Long,
    val metadata: ReelSourceMetadata = ReelSourceMetadata(),
)

interface ReelStreamResolver {
    fun peekMetadata(youtubeVideoId: String): ReelSourceMetadata? = null

    fun peekStream(youtubeVideoId: String): ResolvedReelStream? = null

    suspend fun resolve(youtubeVideoId: String): Result<ResolvedReelStream>

    suspend fun resolveMetadata(youtubeVideoId: String): ReelSourceMetadata? {
        val meta = resolve(youtubeVideoId).getOrNull()?.metadata
        return meta?.takeIf { it.hasAnyField }
    }
}
