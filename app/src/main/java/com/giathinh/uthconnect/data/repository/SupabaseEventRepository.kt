package com.giathinh.uthconnect.data.repository

import android.os.SystemClock
import com.giathinh.uthconnect.domain.analytics.AnalyticsEvent
import com.giathinh.uthconnect.domain.analytics.AnalyticsTracker
import com.giathinh.uthconnect.domain.model.Event
import com.giathinh.uthconnect.domain.model.EventDraft
import com.giathinh.uthconnect.domain.model.EventStatus
import com.giathinh.uthconnect.domain.repository.EventRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import java.time.Instant
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

private const val MEDIA_UPLOADS_BUCKET = "media_uploads"
private const val EVENTS_CACHE_KEY = "all"
private const val REGISTRATIONS_CACHE_KEY = "me"
private const val SMALL_CACHE_MAX_ENTRIES = 2

@Singleton
class SupabaseEventRepository internal constructor(
    private val client: SupabaseRestClient,
    private val analytics: AnalyticsTracker,
    private val clockMillis: () -> Long = ::monotonicMillis,
) : EventRepository {
    @Inject
    constructor(
        client: SupabaseRestClient,
        analytics: AnalyticsTracker,
    ) : this(client = client, analytics = analytics, clockMillis = SystemClock::elapsedRealtime)

    private val revision = MutableStateFlow(0L)
    private val eventsCache = TimedSessionCache<String, List<Event>>(
        maxEntries = SMALL_CACHE_MAX_ENTRIES,
        clockMillis = clockMillis,
    )
    private val detailCache = TimedSessionCache<String, Event>(
        clockMillis = clockMillis,
    )
    private val registrationsCache = TimedSessionCache<String, Set<String>>(
        maxEntries = SMALL_CACHE_MAX_ENTRIES,
        clockMillis = clockMillis,
    )

    override fun getEvents(campus: String?): Flow<List<Event>> = revision.map {
        val requestSession = client.sessionIdentity
        val requestGen = eventsCache.currentGeneration()
        val allEvents = eventsCache.get(requestSession, EVENTS_CACHE_KEY) ?: run {
            val rows = client.table("events?select=*&status=neq.DRAFT&order=start_at.asc").jsonArray
            rows.map { row -> row.jsonObject.toDomainEvent() }.also { fetched ->
                eventsCache.putIfCurrent(
                    requestSession,
                    requestGen,
                    client.sessionIdentity,
                    EVENTS_CACHE_KEY,
                    fetched,
                )
            }
        }
        allEvents.filter { campus.isNullOrBlank() || campus == "Tất cả" || it.campus == campus }
    }

    override suspend fun getEventDetail(eventId: String): Result<Event?> = suspendResult {
        val requestSession = client.sessionIdentity
        val requestGen = detailCache.currentGeneration()
        detailCache.get(requestSession, eventId)?.let { return@suspendResult it }
        client.table("events?select=*&id=eq.${urlEncode(uuid(eventId))}").jsonArray
            .singleOrNull()?.jsonObject?.toDomainEvent()?.also { event ->
                detailCache.putIfCurrent(requestSession, requestGen, client.sessionIdentity, eventId, event)
            }
    }

    override suspend fun registerEvent(
        eventId: String,
        uid: String,
        studentId: String,
        studentName: String,
    ): Result<Unit> = suspendResult {
        check(uid == client.userId) { "Cannot register for another user" }
        client.rpc("register_for_event", buildJsonObject { put("p_event_id", uuid(eventId)) })
        analytics.track(AnalyticsEvent.EVENT_REGISTERED)
        refresh()
    }

    override suspend fun cancelRegistration(eventId: String, uid: String): Result<Unit> = suspendResult {
        check(uid == client.userId) { "Cannot cancel another user's registration" }
        client.rpc("cancel_event_registration", buildJsonObject { put("p_event_id", uuid(eventId)) })
        refresh()
    }

    override fun isRegistered(eventId: String, uid: String): Flow<Boolean> = revision.map {
        val session = client.sessionIdentity
        if (uid != session?.userId) return@map false
        registrationsCache.get(session, REGISTRATIONS_CACHE_KEY)?.let { return@map eventId in it }
        client.table("registrations?select=status&event_id=eq.${urlEncode(uuid(eventId))}&user_id=eq.${urlEncode(uuid(uid))}")
            .jsonArray.any { row -> row.jsonObject.string("status") == "REGISTERED" }
    }

    override suspend fun registerCurrentUser(eventId: String): Result<Unit> = suspendResult {
        val uid = client.userId
        registerEvent(eventId = eventId, uid = uid, studentId = "", studentName = "").getOrThrow()
    }

    override suspend fun cancelCurrentRegistration(eventId: String): Result<Unit> = suspendResult {
        val uid = client.userId
        cancelRegistration(eventId, uid).getOrThrow()
    }

    override fun currentUserRegistrations(): Flow<Set<String>> = revision.map {
        val requestSession = client.sessionIdentity
        val requestGen = registrationsCache.currentGeneration()
        registrationsCache.get(requestSession, REGISTRATIONS_CACHE_KEY)?.let { return@map it }
        client.table("registrations?select=event_id&status=eq.REGISTERED&user_id=eq.${urlEncode(uuid(client.userId))}")
            .jsonArray.mapNotNull { row -> row.jsonObject.string("event_id") }.toSet()
            .also { ids ->
                registrationsCache.putIfCurrent(
                    requestSession,
                    requestGen,
                    client.sessionIdentity,
                    REGISTRATIONS_CACHE_KEY,
                    ids,
                )
            }
    }

    override fun refresh() {
        eventsCache.invalidate()
        detailCache.invalidate()
        registrationsCache.invalidate()
        revision.value++
    }

    override fun currentUserId(): String? = client.userIdOrNull

    override suspend fun saveEvent(eventId: String?, draft: EventDraft): Result<Unit> = suspendResult {
        val inputs = buildJsonObject {
            if (eventId != null) put("p_event_id", uuid(eventId))
            draft.category?.let { put("p_category", it.name) }
            put("p_title", draft.title)
            put("p_description", draft.description)
            put("p_location", draft.location)
            put("p_campus", draft.campus)
            put("p_start_at", Instant.ofEpochMilli(draft.startAt).toString())
            put("p_end_at", Instant.ofEpochMilli(draft.endAt).toString())
            put("p_max_participants", draft.capacity)
            put("p_banner_url", draft.bannerUrl)
            put(
                "p_registration_deadline",
                draft.registrationDeadline?.let { JsonPrimitive(Instant.ofEpochMilli(it).toString()) } ?: JsonNull,
            )
        }
        val operation = when {
            draft.category != null -> "save_event_with_category"
            eventId == null -> "create_event"
            else -> "edit_event"
        }
        client.rpc(operation, inputs)
        refresh()
    }

    override suspend fun uploadEventBanner(bytes: ByteArray): Result<String> = suspendResult {
        require(bytes.isNotEmpty()) { "EVENT_IMAGE_REQUIRED" }
        val ownerId = uuid(client.userId)
        client.uploadStorageObject(
            bucket = MEDIA_UPLOADS_BUCKET,
            path = "$ownerId/${UUID.randomUUID()}.webp",
            bytes = bytes,
            contentType = "image/webp",
        )
    }

    override suspend fun setStatus(eventId: String, status: EventStatus): Result<Unit> = suspendResult {
        client.rpc(
            "set_event_status",
            buildJsonObject {
                put("p_event_id", uuid(eventId))
                put("p_status", status.name)
            },
        )
        refresh()
    }
}
