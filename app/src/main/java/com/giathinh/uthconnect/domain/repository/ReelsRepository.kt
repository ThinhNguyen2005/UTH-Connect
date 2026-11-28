package com.giathinh.uthconnect.domain.repository

import com.giathinh.uthconnect.domain.model.ReelLikeResult
import com.giathinh.uthconnect.domain.model.ReelVideo

interface ReelsRepository {
    val currentUserId: String?
    suspend fun loadPublished(): Result<List<ReelVideo>>
    suspend fun toggleLike(reelId: String): Result<ReelLikeResult>
}
