package com.giathinh.uthconnect.data.repository

import com.giathinh.uthconnect.core.util.AppErrorReporter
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
import com.giathinh.uthconnect.domain.model.RideShareException
import com.giathinh.uthconnect.domain.model.UthCampus
import com.giathinh.uthconnect.domain.repository.RideShareRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.IOException
import java.time.format.DateTimeParseException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
@Suppress("TooManyFunctions")
class SupabaseRideShareRepository internal constructor(
    private val client: SupabaseRestClient,
    private val inbox: (String) -> Flow<Unit> = { emptyFlow() },
    private val realtimeEventsProvider: (String) -> Flow<RideMatchEvent>,
) : RideShareRepository {

    @Inject
    constructor(
        client: SupabaseRestClient,
        realtimeSource: SupabaseRideRealtimeSource,
    ) : this(
        client = client,
        inbox = realtimeSource::inboxChanges,
        realtimeEventsProvider = realtimeSource::observeMatchEvents,
    )

    override suspend fun createPost(draft: RidePostDraft): Result<String> = rideResult {
        val response = client.rpc(
            "create_ride_post",
            buildJsonObject { put("p_payload", draft.toCreateRidePostPayload()) },
        )
        response.jsonPrimitive.content
    }

    override suspend fun cancelPost(postId: String): Result<Unit> = rideResult {
        client.rpc(
            "cancel_ride_post",
            buildJsonObject { put("p_post_id", uuid(postId)) },
        )
    }

    override suspend fun myPosts(): Result<List<RidePostSummary>> = rideResult {
        val query = "ride_posts?select=*&author_id=eq.${urlEncode(client.userId)}" +
            "&order=created_at.desc&limit=$MY_POSTS_LIMIT"
        client.table(query).jsonArray.map { it.jsonObject.toRidePostSummary() }
    }

    override suspend fun candidatesFor(postId: String): Result<List<RideCandidate>> = rideResult {
        val response = client.rpc(
            "find_ride_candidates",
            buildJsonObject { put("p_post_id", uuid(postId)) },
        )
        response.jsonArray.map { it.jsonObject.toRideCandidate() }
    }

    override suspend fun browsePosts(
        direction: RideDirection,
        campus: UthCampus,
        role: RideRole?,
    ): Result<List<RidePostSummary>> = rideResult {
        val response = client.rpc(
            "browse_ride_posts",
            buildJsonObject {
                put("p_direction", direction.name)
                put("p_campus", campus.name)
                put("p_role", role?.name?.let(::JsonPrimitive) ?: JsonNull)
            },
        )
        val fallbackOrigin = campus.takeIf { direction == RideDirection.FROM_CAMPUS }
        val fallbackDestination = campus.takeIf { direction == RideDirection.TO_CAMPUS }
        response.jsonArray.map { element ->
            element.jsonObject.toRidePostSummary(
                fallbackDirection = direction,
                fallbackOriginCampus = fallbackOrigin,
                fallbackDestinationCampus = fallbackDestination,
            )
        }
    }

    override suspend fun requestMatch(
        targetPostId: String,
        seats: Int,
        message: String?,
    ): Result<String> = rideResult {
        val response = client.rpc(
            "request_ride_match",
            buildJsonObject {
                put("p_target_post_id", uuid(targetPostId))
                put("p_seats", seats)
                put("p_message", message?.trim()?.takeIf { it.isNotEmpty() }?.let(::JsonPrimitive) ?: JsonNull)
            },
        )
        response.jsonPrimitive.content
    }

    override suspend fun respondMatch(matchId: String, accept: Boolean): Result<Unit> = rideResult {
        client.rpc(
            "respond_ride_match",
            buildJsonObject {
                put("p_match_id", uuid(matchId))
                put("p_accept", accept)
            },
        )
    }

    override suspend fun cancelMatch(matchId: String, reason: String?): Result<Unit> = rideResult {
        client.rpc(
            "cancel_ride_match",
            buildJsonObject {
                put("p_match_id", uuid(matchId))
                put("p_reason", reason?.trim()?.takeIf { it.isNotEmpty() }?.let(::JsonPrimitive) ?: JsonNull)
            },
        )
    }

    override suspend fun completeMatch(matchId: String): Result<Unit> = rideResult {
        client.rpc(
            "complete_ride_match",
            buildJsonObject { put("p_match_id", uuid(matchId)) },
        )
    }

    override suspend fun revealMatchDetails(matchId: String): Result<RideMatchDetails> = rideResult {
        val response = client.rpc(
            "reveal_ride_match_details",
            buildJsonObject { put("p_match_id", uuid(matchId)) },
        )
        response.jsonObject.toRideMatchDetails()
    }

    override suspend fun sendMessage(
        matchId: String,
        content: String,
        quickReplyCode: String?,
    ): Result<String> = rideResult {
        val response = client.rpc(
            "send_ride_message",
            buildJsonObject {
                put("p_match_id", uuid(matchId))
                put("p_content", content.trim())
                put(
                    "p_quick_reply_code",
                    quickReplyCode?.trim()?.takeIf { it.isNotEmpty() }?.let(::JsonPrimitive) ?: JsonNull,
                )
            },
        )
        response.jsonPrimitive.content
    }

    override suspend fun messages(matchId: String): Result<List<RideMessage>> = rideResult {
        val query = "ride_messages?select=*&match_id=eq.${urlEncode(uuid(matchId))}" +
            "&order=created_at.asc&limit=$MESSAGES_LIMIT"
        client.table(query).jsonArray.map { it.jsonObject.toRideMessage() }
    }

    override suspend fun myMatches(): Result<List<RideMatchSummary>> = rideResult {
        client.rpc("list_my_ride_matches", buildJsonObject {})
            .jsonArray.map { it.jsonObject.toRideMatchSummary() }
    }

    override fun inboxChanges(userId: String): Flow<Unit> = inbox(userId)

    override fun observeMatchEvents(matchId: String): Flow<RideMatchEvent> = realtimeEventsProvider(matchId)

    override suspend fun reportUser(
        reportedUserId: String,
        reason: RideReportReason,
        postId: String?,
        matchId: String?,
        details: String,
    ): Result<String> = rideResult {
        val response = client.rpc(
            "report_ride_user",
            buildJsonObject {
                put("p_reported_user_id", uuid(reportedUserId))
                put("p_post_id", postId?.let(::uuid)?.let(::JsonPrimitive) ?: JsonNull)
                put("p_match_id", matchId?.let(::uuid)?.let(::JsonPrimitive) ?: JsonNull)
                put("p_reason", reason.name)
                put("p_details", details.trim())
            },
        )
        response.jsonPrimitive.content
    }

    override suspend fun blockUser(blockedUserId: String): Result<Unit> = rideResult {
        client.rpc(
            "block_ride_user",
            buildJsonObject { put("p_blocked_id", uuid(blockedUserId)) },
        )
    }

    override suspend fun unblockUser(blockedUserId: String): Result<Unit> = rideResult {
        client.rpc(
            "unblock_ride_user",
            buildJsonObject { put("p_blocked_id", uuid(blockedUserId)) },
        )
    }

    private suspend inline fun <T> rideResult(block: suspend () -> T): Result<T> = try {
        Result.success(block())
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: RideShareException) {
        Result.failure(error)
    } catch (error: SupabaseHttpException) {
        Result.failure(error.toRideShareException())
    } catch (error: IOException) {
        Result.failure(error.toRideShareException())
    } catch (error: SerializationException) {
        AppErrorReporter.warn(LOG_TAG, "Failed to decode ride share payload", error)
        Result.failure(error.toRideShareException())
    } catch (error: IllegalArgumentException) {
        Result.failure(error.toRideShareException())
    } catch (error: IllegalStateException) {
        Result.failure(error.toRideShareException())
    } catch (error: DateTimeParseException) {
        Result.failure(error.toRideShareException())
    }

    private companion object {
        const val LOG_TAG = "RideShareRepo"
        const val MY_POSTS_LIMIT = 50
        const val MESSAGES_LIMIT = 200
    }
}
