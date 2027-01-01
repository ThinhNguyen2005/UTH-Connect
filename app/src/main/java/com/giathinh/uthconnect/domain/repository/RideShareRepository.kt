package com.giathinh.uthconnect.domain.repository

import com.giathinh.uthconnect.domain.model.RideCandidate
import com.giathinh.uthconnect.domain.model.RideDirection
import com.giathinh.uthconnect.domain.model.RideMatchDetails
import com.giathinh.uthconnect.domain.model.RideMatchEvent
import com.giathinh.uthconnect.domain.model.RideMatchSummary
import com.giathinh.uthconnect.domain.model.RideMessage
import com.giathinh.uthconnect.domain.model.RidePostDraft
import com.giathinh.uthconnect.domain.model.RidePostSummary
import com.giathinh.uthconnect.domain.model.RideReportReason
import com.giathinh.uthconnect.domain.model.RideRole
import com.giathinh.uthconnect.domain.model.UthCampus
import kotlinx.coroutines.flow.Flow

@Suppress("TooManyFunctions")
interface RideShareRepository {
    suspend fun createPost(draft: RidePostDraft): Result<String>
    suspend fun cancelPost(postId: String): Result<Unit>
    suspend fun myPosts(): Result<List<RidePostSummary>>
    suspend fun candidatesFor(postId: String): Result<List<RideCandidate>>
    suspend fun browsePosts(
        direction: RideDirection,
        campus: UthCampus,
        role: RideRole? = null,
    ): Result<List<RidePostSummary>>
    suspend fun requestMatch(
        targetPostId: String,
        seats: Int = 1,
        message: String? = null,
    ): Result<String>
    suspend fun respondMatch(matchId: String, accept: Boolean): Result<Unit>
    suspend fun cancelMatch(matchId: String, reason: String? = null): Result<Unit>
    suspend fun completeMatch(matchId: String): Result<Unit>
    suspend fun revealMatchDetails(matchId: String): Result<RideMatchDetails>
    suspend fun sendMessage(
        matchId: String,
        content: String,
        quickReplyCode: String? = null,
    ): Result<String>
    suspend fun messages(matchId: String): Result<List<RideMessage>>
    suspend fun myMatches(): Result<List<RideMatchSummary>>
    fun inboxChanges(userId: String): Flow<Unit>
    fun observeMatchEvents(matchId: String): Flow<RideMatchEvent>
    suspend fun reportUser(
        reportedUserId: String,
        reason: RideReportReason,
        postId: String? = null,
        matchId: String? = null,
        details: String = "",
    ): Result<String>
    suspend fun blockUser(blockedUserId: String): Result<Unit>
    suspend fun unblockUser(blockedUserId: String): Result<Unit>
}
