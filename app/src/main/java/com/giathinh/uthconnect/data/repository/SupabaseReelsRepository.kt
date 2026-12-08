package com.giathinh.uthconnect.data.repository

import com.giathinh.uthconnect.domain.model.ReelLikeResult
import com.giathinh.uthconnect.domain.model.ReelVideo
import com.giathinh.uthconnect.domain.repository.ReelsRepository
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.put
import javax.inject.Inject
import javax.inject.Singleton

private const val FEED_CACHE_TTL_MS = 60_000L

@Singleton
class SupabaseReelsRepository internal constructor(
    private val userId: () -> String?,
    private val query: suspend (String) -> JsonElement,
    private val invoke: suspend (String, JsonObject, String) -> JsonElement,
    private val clockMs: () -> Long = System::currentTimeMillis,
) : ReelsRepository {
    @Inject constructor(client: SupabaseRestClient) : this(
        userId = { client.userIdOrNull },
        query = { client.table(it) },
        invoke = { name, params, owner -> client.rpc(name, params, expectedUserId = owner) },
    )

    private val json = Json { ignoreUnknownKeys = true }

    @Volatile
    private var cachedOwner: String? = null

    @Volatile
    private var cachedVideos: List<ReelVideo>? = null

    @Volatile
    private var cachedAtMs: Long = 0L

    override val currentUserId: String? get() = userId()

    override fun peekCached(): List<ReelVideo>? {
        val owner = currentUserId
        val cached = cachedVideos
        val isFresh = owner != null && cached != null && cachedOwner == owner &&
            clockMs() - cachedAtMs <= FEED_CACHE_TTL_MS
        return if (isFresh) cached else null
    }

    override suspend fun loadPublished(): Result<List<ReelVideo>> = suspendResult {
        val owner = currentUserId ?: error("Sign-in required")
        // RLS restricts the embedded relation to this user's likes. One request, no N+1.
        val response = query(
            "reels_videos?select=*,reels_likes(user_id)&is_published=eq.true" +
                "&order=sort_order.asc,created_at.desc,id.asc&limit=100",
        )
        check(currentUserId == owner) { "Session changed" }
        json.decodeFromJsonElement<List<ReelVideoDto>>(response).map { it.toDomain(owner) }.also { videos ->
            cachedOwner = owner
            cachedVideos = videos
            cachedAtMs = clockMs()
        }
    }

    override suspend fun toggleLike(reelId: String): Result<ReelLikeResult> = suspendResult {
        val owner = currentUserId ?: error("Sign-in required")
        val response = invoke(
            "toggle_reel_like",
            buildJsonObject { put("p_reel_id", uuid(reelId)) },
            owner,
        ).jsonObject
        check(currentUserId == owner) { "Session changed" }
        ReelLikeResult(
            isLiked = response.getValue("is_liked").jsonPrimitive.boolean,
            likeCount = response.getValue("like_count").jsonPrimitive.long.also { require(it >= 0) },
        )
    }.onSuccess { result ->
        val owner = currentUserId
        if (owner != null && cachedOwner == owner) {
            cachedVideos = cachedVideos?.map { video ->
                if (video.id == reelId) {
                    video.copy(isLiked = result.isLiked, likeCount = result.likeCount)
                } else {
                    video
                }
            }
        }
    }.onFailure {
        cachedVideos = null
    }
}
