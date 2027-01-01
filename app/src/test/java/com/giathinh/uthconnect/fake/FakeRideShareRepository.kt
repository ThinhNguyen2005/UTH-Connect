package com.giathinh.uthconnect.fake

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
import com.giathinh.uthconnect.domain.repository.RideShareRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow

class FakeRideShareRepository : RideShareRepository {
    var createPostResult: Result<String> = Result.success("00000000-0000-0000-0000-000000000101")
    var cancelPostResult: Result<Unit> = Result.success(Unit)
    var myPostsResult: Result<List<RidePostSummary>> = Result.success(emptyList())
    var candidatesResult: Result<List<RideCandidate>> = Result.success(emptyList())
    var browsePostsResult: Result<List<RidePostSummary>> = Result.success(emptyList())
    var requestMatchResult: Result<String> = Result.success("00000000-0000-0000-0000-000000000201")
    var respondMatchResult: Result<Unit> = Result.success(Unit)
    var cancelMatchResult: Result<Unit> = Result.success(Unit)
    var completeMatchResult: Result<Unit> = Result.success(Unit)
    var revealDetailsResult: Result<RideMatchDetails> = Result.success(RideMatchDetails())
    var sendMessageResult: Result<String> = Result.success("00000000-0000-0000-0000-000000000301")
    var messagesResult: Result<List<RideMessage>> = Result.success(emptyList())
    var myMatchesResult: Result<List<RideMatchSummary>> = Result.success(emptyList())
    var reportUserResult: Result<String> = Result.success("00000000-0000-0000-0000-000000000401")
    var blockUserResult: Result<Unit> = Result.success(Unit)
    var unblockUserResult: Result<Unit> = Result.success(Unit)

    val matchEventsFlow = MutableSharedFlow<RideMatchEvent>(extraBufferCapacity = 16)

    val createdDrafts = mutableListOf<RidePostDraft>()
    val cancelledPostIds = mutableListOf<String>()
    val requestedCandidatesFor = mutableListOf<String>()
    val matchRequests = mutableListOf<Triple<String, Int, String?>>()
    val matchResponses = mutableListOf<Pair<String, Boolean>>()
    val sentMessages = mutableListOf<Triple<String, String, String?>>()
    val blockedUserIds = mutableListOf<String>()
    val unblockedUserIds = mutableListOf<String>()
    var lastReport: ReportCall? = null

    data class ReportCall(
        val reportedUserId: String,
        val reason: RideReportReason,
        val postId: String?,
        val matchId: String?,
        val details: String,
    )

    override suspend fun createPost(draft: RidePostDraft): Result<String> {
        createdDrafts += draft
        return createPostResult
    }

    override suspend fun cancelPost(postId: String): Result<Unit> {
        cancelledPostIds += postId
        return cancelPostResult
    }

    override suspend fun myPosts(): Result<List<RidePostSummary>> = myPostsResult

    override suspend fun candidatesFor(postId: String): Result<List<RideCandidate>> {
        requestedCandidatesFor += postId
        return candidatesResult
    }

    override suspend fun browsePosts(
        direction: RideDirection,
        campus: UthCampus,
        role: RideRole?,
    ): Result<List<RidePostSummary>> = browsePostsResult

    override suspend fun requestMatch(
        targetPostId: String,
        seats: Int,
        message: String?,
    ): Result<String> {
        matchRequests += Triple(targetPostId, seats, message)
        return requestMatchResult
    }

    override suspend fun respondMatch(matchId: String, accept: Boolean): Result<Unit> {
        matchResponses += matchId to accept
        return respondMatchResult
    }

    override suspend fun cancelMatch(matchId: String, reason: String?): Result<Unit> = cancelMatchResult

    override suspend fun completeMatch(matchId: String): Result<Unit> = completeMatchResult

    override suspend fun revealMatchDetails(matchId: String): Result<RideMatchDetails> = revealDetailsResult

    override suspend fun sendMessage(
        matchId: String,
        content: String,
        quickReplyCode: String?,
    ): Result<String> {
        sentMessages += Triple(matchId, content, quickReplyCode)
        return sendMessageResult
    }

    override suspend fun messages(matchId: String): Result<List<RideMessage>> = messagesResult

    override suspend fun myMatches(): Result<List<RideMatchSummary>> = myMatchesResult

    val inboxEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    override fun inboxChanges(userId: String): Flow<Unit> = inboxEvents

    override fun observeMatchEvents(matchId: String): Flow<RideMatchEvent> = matchEventsFlow

    override suspend fun reportUser(
        reportedUserId: String,
        reason: RideReportReason,
        postId: String?,
        matchId: String?,
        details: String,
    ): Result<String> {
        lastReport = ReportCall(reportedUserId, reason, postId, matchId, details)
        return reportUserResult
    }

    override suspend fun blockUser(blockedUserId: String): Result<Unit> {
        blockedUserIds += blockedUserId
        return blockUserResult
    }

    override suspend fun unblockUser(blockedUserId: String): Result<Unit> {
        unblockedUserIds += blockedUserId
        return unblockUserResult
    }
}
