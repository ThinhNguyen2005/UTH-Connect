package com.giathinh.uthconnect.data.repository

import com.giathinh.uthconnect.domain.model.Announcement
import com.giathinh.uthconnect.domain.model.AnnouncementAttachment
import com.giathinh.uthconnect.domain.model.AnnouncementBlock
import com.giathinh.uthconnect.domain.model.AnnouncementCategory
import com.giathinh.uthconnect.domain.model.AnnouncementDetail
import com.giathinh.uthconnect.domain.model.CourseSchedule
import com.giathinh.uthconnect.domain.model.HomeBanner
import com.giathinh.uthconnect.domain.model.HomeFeed
import com.giathinh.uthconnect.domain.model.NotificationCategory
import com.giathinh.uthconnect.domain.model.PostNotification
import com.giathinh.uthconnect.domain.model.SemesterGpa
import com.giathinh.uthconnect.domain.model.StudentGrade
import com.giathinh.uthconnect.domain.model.User
import com.giathinh.uthconnect.domain.repository.AnnouncementRepository
import com.giathinh.uthconnect.domain.repository.InboxReadSnapshot
import com.giathinh.uthconnect.domain.repository.InboxSyncStatus
import com.giathinh.uthconnect.domain.repository.NotificationRepository
import com.giathinh.uthconnect.domain.repository.ScheduleRepository
import com.giathinh.uthconnect.domain.repository.SessionRepository
import com.giathinh.uthconnect.domain.repository.StudentGradeRepository
import com.giathinh.uthconnect.domain.repository.UserRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

private val universityZone = ZoneId.of("Asia/Ho_Chi_Minh")
private const val NOTIFICATION_INBOX_PAGE_SIZE = 500
private const val NOTIFICATION_SOURCE_PAGE_SIZE = 500
private const val NOTIFICATION_SOURCE_CACHE_LIMIT = 1_000
private const val NOTIFICATION_DISMISSAL_PAGE_SIZE = 500
private const val READ_MUTATION_RETRY_DELAY_MS = 1_000L
private const val READ_MUTATION_MAX_DELAY_MS = 60_000L
private const val READ_MUTATION_MAX_ATTEMPTS = 4
private const val HTTP_TOO_MANY_REQUESTS = 429
private const val HTTP_SERVER_ERROR_MIN_STATUS = 500

private fun Throwable.isRetryableReadMutationFailure(): Boolean = when (this) {
    is CancellationException -> false
    is IOException -> true
    is SupabaseHttpException -> status == HTTP_TOO_MANY_REQUESTS || status >= HTTP_SERVER_ERROR_MIN_STATUS
    else -> false
}

private fun JsonObject.decimal(key: String): Float? = get(key)?.jsonPrimitive?.floatOrNull

/** An explicit authenticated user filter complements (never replaces) backend RLS. */
private fun SupabaseRestClient.ownRowsPath(table: String): String = "$table?select=*&user_id=eq.${urlEncode(uuid(userId))}"

@Singleton
class SupabaseStudentGradeRepository @Inject constructor(
    private val client: SupabaseRestClient,
) : StudentGradeRepository {
    private suspend fun loadGrades(): List<StudentGrade> = client.table(client.ownRowsPath("grades"))
        .jsonArray.map { element ->
            val row = element.jsonObject
            StudentGrade(
                id = requireNotNull(row.string("id")),
                courseCode = row.string("course_code").orEmpty(),
                courseName = row.string("course_name").orEmpty(),
                credits = row.int("credits"),
                semester = row.string("semester").orEmpty(),
                attendanceScore = row.decimal("attendance_score"),
                midtermScore = row.decimal("midterm_score"),
                finalScore = row.decimal("final_score"),
                totalScore10 = row.decimal("total_score_10") ?: 0f,
                totalScore4 = row.decimal("total_score_4") ?: 0f,
                letterGrade = row.string("letter_grade").orEmpty(),
            )
        }

    override fun getGrades(semester: String?): Flow<List<StudentGrade>> = flow {
        emit(loadGrades().filter { semester == null || it.semester == semester })
    }

    override fun getSemesterGpaList(): Flow<List<SemesterGpa>> = flow {
        val records = loadGrades().filter { it.credits > 0 && it.letterGrade.isNotBlank() }
        emit(
            records.groupBy { it.semester }.map { (semester, grades) ->
                val credits = grades.sumOf { it.credits }
                SemesterGpa(
                    semester = semester,
                    gpa10 = grades.sumOf { it.totalScore10.toDouble() * it.credits }.div(credits).toFloat(),
                    gpa4 = grades.sumOf { it.totalScore4.toDouble() * it.credits }.div(credits).toFloat(),
                    totalCredits = credits,
                )
            }.sortedBy { it.semester },
        )
    }

    override fun getCumulativeGpa(): Flow<Float> = flow {
        val grades = loadGrades().filter { it.credits > 0 && it.letterGrade.isNotBlank() }
        val totalCredits = grades.sumOf { it.credits }
        emit(if (totalCredits == 0) 0f else grades.sumOf { it.totalScore4.toDouble() * it.credits }.div(totalCredits).toFloat())
    }
}

@Singleton
class SupabaseScheduleRepository @Inject constructor(
    private val client: SupabaseRestClient,
) : ScheduleRepository {
    private suspend fun load(): List<CourseSchedule> = client.table(client.ownRowsPath("schedules"))
        .jsonArray.map { element ->
            val row = element.jsonObject
            CourseSchedule(
                id = requireNotNull(row.string("id")),
                courseCode = row.string("course_code").orEmpty(),
                courseName = row.string("course_name").orEmpty(),
                lecturerName = row.string("lecturer_name").orEmpty(),
                room = row.string("room").orEmpty(),
                campus = row.string("campus").orEmpty(),
                dayOfWeek = row.int("day_of_week"),
                startPeriod = row.int("start_period"),
                endPeriod = row.int("end_period"),
                startTime = row.string("start_time").orEmpty(),
                endTime = row.string("end_time").orEmpty(),
                // Schema has weekday and semester, but no actual calendar date.
                date = "",
                credits = row.int("credits"),
            )
        }

    override fun getSemesterSchedule(): Flow<List<CourseSchedule>> = flow { emit(load()) }

    override fun getScheduleByDayOfWeek(dayOfWeek: Int): Flow<List<CourseSchedule>> = flow {
        emit(load().filter { it.dayOfWeek == dayOfWeek })
    }

    override fun getScheduleByDate(date: String): Flow<List<CourseSchedule>> = flow {
        LocalDate.parse(date) // Validate the caller's date.
        // Without an academic calendar, a weekday cannot prove the class meets on this date.
        emit(emptyList())
    }
}

@Suppress("CyclomaticComplexMethod")
internal fun JsonObject.toUniversityNotification(
    sourceTable: String = "notifications",
): PostNotification = PostNotification(
    id = requireNotNull(string("id")),
    title = string("title").orEmpty(),
    summary = string("summary").orEmpty(),
    content = string("content").orEmpty(),
    category = NotificationCategory.fromString(
        string("category") ?: when (string("type")) {
            "HOUSING_APPROVED", "HOUSING_REJECTED" -> "GENERAL"
            "EVENT_REMINDER" -> "ACTIVITIES"
            else -> "GENERAL"
        },
    ),
    author = string("author") ?: "UTH Connect",
    publishedAt = Instant.parse(
        requireNotNull(string("published_at") ?: string("created_at")),
    ).toEpochMilli(),
    isPinned = bool("is_pinned"),
    attachmentUrl = string("attachment_url"),
    imageUrl = string("image_url"),
    targetType = when (string("type")) {
        "HOUSING_APPROVED", "HOUSING_REJECTED" -> "HOUSING"

        "EVENT_REMINDER" -> "EVENT"

        "INCIDENT_SUBMITTED",
        "INCIDENT_STATUS_UPDATED",
        "INCIDENT_RESOLVED",
        "INCIDENT_REJECTED",
        -> "INCIDENT"

        else -> null
    },
    targetId = string("target_id"),
    readAt = if (bool("is_read") && (string("user_id") != null || string("recipient_id") != null)) {
        string("created_at")?.let { Instant.parse(it).toEpochMilli() }
    } else {
        null
    },
    sourceTable = sourceTable,
    recipientId = string("recipient_id") ?: string("user_id"),
    isCampusWide = string("user_id") == null && string("recipient_id") == null,
    sourceId = string("source_id"),
    sourceOriginTable = string("source_table"),
)

private fun JsonObject.toInboxNotification(): PostNotification = PostNotification(
    id = requireNotNull(string("id")),
    title = string("title").orEmpty(),
    summary = string("summary").orEmpty(),
    content = string("content").orEmpty(),
    category = NotificationCategory.fromString(string("category")),
    author = string("author").orEmpty(),
    publishedAt = Instant.parse(requireNotNull(string("published_at"))).toEpochMilli(),
    targetType = string("target_type"),
    targetId = string("target_id"),
    readAt = string("read_at")?.let { Instant.parse(it).toEpochMilli() },
    sourceTable = "notification_inbox",
    recipientId = string("recipient_id"),
    // Joined source rows replace this default when their audience is known.
    isCampusWide = true,
    sourceId = string("source_id"),
    sourceOriginTable = string("source_table"),
)

@Singleton
@Suppress("TooManyFunctions")
class SupabaseNotificationRepository @Inject constructor(
    private val client: SupabaseRestClient,
    private val localCache: LocalNotificationCache,
) : NotificationRepository {
    private val readMutationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val cachedDetailValidationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _inboxSyncErrors = MutableStateFlow<String?>(null)
    private val _inboxReadSnapshots = MutableSharedFlow<InboxReadSnapshot>(replay = 1)
    private val _inboxSyncStatus = MutableStateFlow<InboxSyncStatus?>(null)
    private val syncStatusLock = Any()
    private var nextSyncRequestId = 0L
    private data class MarkAllReadResults(
        val inbox: Result<Unit>,
        val personal: Result<Unit>,
        val campus: Result<Unit>,
    )

    override val inboxSyncErrors: StateFlow<String?> = _inboxSyncErrors
    override val inboxReadSnapshots: SharedFlow<InboxReadSnapshot> = _inboxReadSnapshots.asSharedFlow()
    override val inboxSyncStatus: StateFlow<InboxSyncStatus?> = _inboxSyncStatus

    override fun getNewsfeed(category: NotificationCategory): Flow<List<PostNotification>> = flow {
        val all = client.table("notifications?select=*&order=is_pinned.desc,published_at.desc")
            .jsonArray.map { it.jsonObject.toUniversityNotification() }
        emit(all.filter { category == NotificationCategory.ALL || it.category == category })
    }

    override suspend fun getNotificationDetail(notificationId: String): Result<PostNotification?> = suspendResult {
        client.table("notifications?select=*&id=eq.${urlEncode(uuid(notificationId))}&limit=1")
            .jsonArray.singleOrNull()?.jsonObject?.toUniversityNotification()
    }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    @Suppress("TooGenericExceptionCaught")
    override fun getInbox(): Flow<List<PostNotification>> = channelFlow {
        val rawUserId = uuid(client.userId)
        val userId = urlEncode(rawUserId)
        val syncRequestId = synchronized(syncStatusLock) {
            (++nextSyncRequestId).also { requestId ->
                _inboxSyncStatus.value = InboxSyncStatus(rawUserId, requestId, isSyncing = true)
            }
        }
        _inboxSyncErrors.value = null
        publishReadSnapshot(rawUserId)
        val cacheJob = launch {
            localCache.observe(rawUserId).distinctUntilChanged().collect { send(it) }
        }
        try {
            try {
                syncInbox(rawUserId, userId)
                finishInboxSync(rawUserId, syncRequestId)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                _inboxSyncErrors.value = error.localizedMessage ?: "Không thể đồng bộ thông báo. Vui lòng thử lại."
                finishInboxSync(rawUserId, syncRequestId)
            }
            resolveCachedPushAudiences(rawUserId)
        } finally {
            finishInboxSync(rawUserId, syncRequestId)
            cacheJob.cancel()
        }
    }

    private suspend fun resolveCachedPushAudiences(userId: String) {
        val attemptedIds = mutableSetOf<String>()
        localCache.observe(userId)
            .map { items ->
                items.filter { it.sourceOriginTable == null && it.inboxAudience == null }
                    .mapTo(mutableSetOf(), PostNotification::id)
            }
            .distinctUntilChanged()
            .collect { unresolvedIds ->
                attemptedIds.retainAll(unresolvedIds)
                for (id in unresolvedIds - attemptedIds) {
                    attemptedIds += id
                    val result = suspendResult {
                        check(client.userIdOrNull == userId) { "Phiên đăng nhập đã thay đổi khi tải thông báo" }
                        loadInboxNotificationFromServer(userId, id)
                    }
                    if (result.isFailure) break
                }
            }
    }

    private fun finishInboxSync(userId: String, requestId: Long) {
        synchronized(syncStatusLock) {
            if (_inboxSyncStatus.value?.requestId == requestId) {
                _inboxSyncStatus.value = InboxSyncStatus(userId, requestId, isSyncing = false)
            }
        }
    }

    private suspend fun syncInbox(rawUserId: String, userId: String) {
        val readVersionAtStart = localCache.currentReadVersion(rawUserId)
        val inboxRows = loadInboxRows(userId)
        val personalRows = loadPersonalNotifications(userId)
        val dismissed = loadDismissedNotificationKeys(userId)
        val loadedSourceIds = personalRows.mapTo(mutableSetOf(), PostNotification::id)
        val missingSourceIds = inboxRows.asSequence()
            .filter { it.sourceOriginTable == "notifications" }
            .mapNotNull { it.sourceId }
            .filterNot { it in loadedSourceIds }
            .toSet()
        val missingSources = loadNotificationsByIds(userId, missingSourceIds)
        val allNotifications = (personalRows + missingSources).distinctBy(PostNotification::id)
        val personalById = allNotifications.associateBy(PostNotification::id)
        val joinedInbox = inboxRows.map { inbox ->
            val sourceNotification = inbox.sourceId?.let(personalById::get)
            if (inbox.sourceOriginTable == "notifications" && sourceNotification != null) {
                sourceNotification.copy(
                    id = inbox.id,
                    targetType = inbox.targetType ?: sourceNotification.targetType,
                    targetId = inbox.targetId ?: sourceNotification.targetId,
                    readAt = inbox.readAt ?: sourceNotification.readAt,
                    sourceTable = "notification_inbox",
                    recipientId = inbox.recipientId,
                    sourceId = inbox.sourceId,
                    sourceOriginTable = inbox.sourceOriginTable,
                    sourceAudience = sourceNotification.inboxAudience,
                )
            } else {
                inbox
            }
        }
        val representedSourceIds = inboxRows.mapNotNullTo(mutableSetOf()) { inbox ->
            inbox.sourceId.takeIf { inbox.sourceOriginTable == "notifications" }
        }
        val standaloneNotifications = allNotifications.filterNot { it.id in representedSourceIds }
        val merged = (joinedInbox + standaloneNotifications)
            .distinctBy { "${it.sourceTable}:${it.id}" }
            .filterNot { item ->
                "${item.sourceTable}:${item.id}" in dismissed ||
                    (
                        item.sourceTable == "notification_inbox" &&
                            item.sourceOriginTable == "notifications" &&
                            "notifications:${item.sourceId}" in dismissed
                        )
            }
        localCache.replaceFromServer(rawUserId, merged, dismissed, readVersionAtStart)
        localCache.confirmRead(rawUserId, merged.filter { it.readAt != null }.mapTo(mutableSetOf()) { it.id })
        publishReadSnapshot(rawUserId)
    }

    private suspend fun loadInboxRows(userId: String): List<PostNotification> = buildList {
        var cursorPublishedAt: String? = null
        var cursorId: String? = null
        while (true) {
            val cursorFilter = if (cursorPublishedAt != null && cursorId != null) {
                val publishedAtCursor = requireNotNull(cursorPublishedAt)
                val idCursor = requireNotNull(cursorId)
                val publishedAt = urlEncode(publishedAtCursor)
                val id = urlEncode(idCursor)
                "&or=(published_at.lt.$publishedAt,and(published_at.eq.$publishedAt,id.lt.$id))"
            } else {
                ""
            }
            val page = client.table(
                "notification_inbox?select=id,title,summary,content,category,author,published_at," +
                    "source_table,source_id,target_type,target_id,read_at&recipient_id=eq.$userId" +
                    "&order=published_at.desc,id.desc&limit=$NOTIFICATION_INBOX_PAGE_SIZE$cursorFilter",
            ).jsonArray
            addAll(page.map { it.jsonObject.toInboxNotification() })
            if (page.size < NOTIFICATION_INBOX_PAGE_SIZE) break
            val last = page.last().jsonObject
            cursorPublishedAt = requireNotNull(last.string("published_at"))
            cursorId = requireNotNull(last.string("id"))
        }
    }

    private suspend fun loadPersonalNotifications(userId: String): List<PostNotification> = buildList {
        var offset = 0
        while (size < NOTIFICATION_SOURCE_CACHE_LIMIT) {
            val pageLimit = minOf(NOTIFICATION_SOURCE_PAGE_SIZE, NOTIFICATION_SOURCE_CACHE_LIMIT - size)
            val page = client.table(
                "notifications?select=*&or=(user_id.eq.$userId,recipient_id.eq.$userId," +
                    "and(user_id.is.null,recipient_id.is.null))&order=is_pinned.desc," +
                    "published_at.desc,id.desc" +
                    "&limit=$pageLimit&offset=$offset",
            ).jsonArray
            val notifications = page.map { it.jsonObject.toUniversityNotification() }
            val campusIds = notifications.filter(PostNotification::isCampusWide).mapTo(mutableSetOf()) { it.id }
            val campusReadAt = loadCampusReadAt(userId, campusIds)
            addAll(
                notifications.map { notification ->
                    campusReadAt[notification.id]?.let { notification.copy(readAt = it) } ?: notification
                },
            )
            if (page.size < pageLimit) break
            offset += page.size
        }
    }

    private suspend fun loadNotificationsByIds(
        userId: String,
        notificationIds: Set<String>,
    ): List<PostNotification> = buildList {
        notificationIds.toList().chunked(NOTIFICATION_SOURCE_PAGE_SIZE).forEach { batch ->
            addAll(loadNotificationsByIdBatch(userId, batch))
        }
    }

    private suspend fun loadNotificationsByIdBatch(userId: String, batch: List<String>): List<PostNotification> {
        val ids = batch.joinToString(",") { uuid(it) }
        val rows = client.table(
            "notifications?select=*&id=in.($ids)&or=(user_id.eq.$userId,recipient_id.eq.$userId," +
                "and(user_id.is.null,recipient_id.is.null))",
        ).jsonArray.map { it.jsonObject.toUniversityNotification() }
        val campusIds = rows.filter(PostNotification::isCampusWide).mapTo(mutableSetOf()) { it.id }
        val campusReadAt = loadCampusReadAt(userId, campusIds)
        return rows.map { row -> campusReadAt[row.id]?.let { row.copy(readAt = it) } ?: row }
    }

    private suspend fun loadCampusReadAt(userId: String, notificationIds: Set<String>): Map<String, Long> {
        if (notificationIds.isEmpty()) return emptyMap()
        val ids = notificationIds.joinToString(",")
        return client.table(
            "notification_read_states?select=notification_id,read_at&user_id=eq.$userId" +
                "&notification_id=in.($ids)",
        ).jsonArray.mapNotNull { element ->
            val row = element.jsonObject
            val id = row.string("notification_id") ?: return@mapNotNull null
            val readAt = row.string("read_at") ?: return@mapNotNull null
            id to Instant.parse(readAt).toEpochMilli()
        }.toMap()
    }

    private suspend fun loadDismissedNotificationKeys(userId: String): Set<String> = buildSet {
        var offset = 0
        while (true) {
            val page = client.table(
                "notification_dismissals?select=source_table,source_id&user_id=eq.$userId" +
                    "&order=source_table.asc,source_id.asc&limit=$NOTIFICATION_DISMISSAL_PAGE_SIZE&offset=$offset",
            ).jsonArray
            page.forEach { row ->
                add("${row.jsonObject.string("source_table")}:${row.jsonObject.string("source_id")}")
            }
            if (page.size < NOTIFICATION_DISMISSAL_PAGE_SIZE) break
            offset += page.size
        }
    }

    override suspend fun markInboxNotificationRead(notificationId: String, expectedUserId: String): Result<Unit> {
        if (client.userIdOrNull != expectedUserId) {
            return Result.failure(IllegalStateException("Supabase session changed before notification was marked read"))
        }
        val userId = uuid(expectedUserId)
        val cached = localCache.current(userId).firstOrNull { it.id == notificationId }
        if (cached != null) localCache.markRead(userId, notificationId)
        val result = when {
            cached?.sourceTable == "notifications" && cached.isCampusWide -> {
                markCampusNotificationsRead(expectedUserId, setOf(notificationId))
            }

            cached?.sourceTable == "notifications" -> suspendResult {
                check(client.userIdOrNull == expectedUserId) {
                    "Supabase session changed before notification was marked read"
                }
                client.patchTable(
                    "notifications?id=eq.${urlEncode(uuid(notificationId))}&is_read=eq.false" +
                        "&or=(user_id.eq.${urlEncode(uuid(userId))},recipient_id.eq.${urlEncode(uuid(userId))})",
                    buildJsonObject { put("is_read", true) },
                )
                Unit
            }

            else -> readMutationScope.async {
                markInboxNotificationReadUntilComplete(notificationId, userId)
            }.await()
        }
        if (result.isFailure && cached != null) {
            localCache.restoreReadState(userId, notificationId, cached.readAt)
        } else if (result.isSuccess) {
            localCache.confirmRead(userId, setOf(notificationId))
            publishReadSnapshot(userId)
        }
        return result
    }

    private suspend fun markCampusNotificationsRead(
        expectedUserId: String,
        notificationIds: Set<String>?,
    ): Result<Unit> = suspendResult {
        check(client.userIdOrNull == expectedUserId) {
            "Supabase session changed before notifications were marked read"
        }
        client.rpc(
            "mark_campus_notifications_read",
            buildJsonObject {
                put(
                    "p_notification_ids",
                    notificationIds?.let { ids ->
                        buildJsonArray { ids.forEach { add(JsonPrimitive(uuid(it))) } }
                    } ?: JsonNull,
                )
            },
            expectedUserId = expectedUserId,
        ).let { }
    }

    private suspend fun markInboxNotificationReadUntilComplete(
        notificationId: String,
        expectedUserId: String,
    ): Result<Unit> {
        val encodedUserId = urlEncode(uuid(expectedUserId))
        val id = urlEncode(uuid(notificationId))
        var retryExponent = 0
        var finalResult: Result<Unit>? = null
        while (client.userIdOrNull == expectedUserId && finalResult == null) {
            val result = suspendResult {
                client.patchTable(
                    "notification_inbox?id=eq.$id&recipient_id=eq.$encodedUserId&read_at=is.null",
                    buildJsonObject { put("read_at", Instant.now().toString()) },
                )
                Unit
            }
            val error = result.exceptionOrNull()
            if (error == null || !error.isRetryableReadMutationFailure()) {
                finalResult = result
            } else if (retryExponent >= READ_MUTATION_MAX_ATTEMPTS - 1) {
                finalResult = result
            } else {
                delay(
                    (READ_MUTATION_RETRY_DELAY_MS * (1L shl retryExponent))
                        .coerceAtMost(READ_MUTATION_MAX_DELAY_MS),
                )
                retryExponent++
            }
        }
        return finalResult
            ?: Result.failure(IllegalStateException("Supabase session changed before notification was marked read"))
    }

    override suspend fun markAllInboxNotificationsRead(expectedUserId: String): Result<Unit> {
        if (client.userIdOrNull != expectedUserId) {
            return Result.failure(
                IllegalStateException("Supabase session changed before notifications were marked read"),
            )
        }
        val rawUserId = uuid(expectedUserId)
        val userId = urlEncode(rawUserId)
        val previous = localCache.current(rawUserId)
        localCache.markAllRead(rawUserId)
        val results = MarkAllReadResults(
            inbox = patchAllInboxRows(expectedUserId, userId),
            personal = patchAllPersonalNotifications(expectedUserId, userId),
            campus = markCampusNotificationsRead(expectedUserId, notificationIds = null),
        )
        restoreFailedMarkAll(rawUserId, previous, results)
        confirmSuccessfulMarkAll(rawUserId, previous, results)
        return results.inbox.exceptionOrNull()?.let { Result.failure(it) }
            ?: results.personal.exceptionOrNull()?.let { Result.failure(it) }
            ?: results.campus
    }

    private suspend fun patchAllInboxRows(expectedUserId: String, userId: String): Result<Unit> = suspendResult {
        check(client.userIdOrNull == expectedUserId) {
            "Supabase session changed before notifications were marked read"
        }
        client.patchTable(
            "notification_inbox?recipient_id=eq.$userId&read_at=is.null",
            buildJsonObject { put("read_at", Instant.now().toString()) },
        ).let { }
    }

    private suspend fun patchAllPersonalNotifications(
        expectedUserId: String,
        userId: String,
    ): Result<Unit> = suspendResult {
        check(client.userIdOrNull == expectedUserId) {
            "Supabase session changed before notifications were marked read"
        }
        client.patchTable(
            "notifications?is_read=eq.false&or=(user_id.eq.$userId,recipient_id.eq.$userId)",
            buildJsonObject { put("is_read", true) },
        ).let { }
    }

    private fun restoreFailedMarkAll(
        userId: String,
        previous: List<PostNotification>,
        results: MarkAllReadResults,
    ) {
        val restore = buildMap<String, Long?> {
            if (results.inbox.isFailure) {
                previous.filter { it.sourceTable == "notification_inbox" }
                    .forEach { put(it.id, it.readAt) }
            }
            if (results.personal.isFailure) {
                previous.filter { it.sourceTable == "notifications" && !it.isCampusWide }
                    .forEach { put(it.id, it.readAt) }
            }
            if (results.campus.isFailure) {
                previous.filter { it.sourceTable == "notifications" && it.isCampusWide }
                    .forEach { put(it.id, it.readAt) }
            }
        }
        localCache.restoreReadStates(userId, restore)
    }

    private suspend fun confirmSuccessfulMarkAll(
        userId: String,
        previous: List<PostNotification>,
        results: MarkAllReadResults,
    ) {
        val campusNotificationIds = previous.filter { it.sourceTable == "notifications" && it.isCampusWide }
            .mapTo(mutableSetOf()) { it.id }
        val personalNotificationIds = previous.filter { it.sourceTable == "notifications" && !it.isCampusWide }
            .mapTo(mutableSetOf()) { it.id }
        val confirmedIds = buildSet {
            if (results.inbox.isSuccess) {
                addAll(previous.filter { it.sourceTable == "notification_inbox" }.map { it.id })
            }
            if (results.personal.isSuccess) addAll(personalNotificationIds)
            if (results.campus.isSuccess) addAll(campusNotificationIds)
        }
        if (confirmedIds.isNotEmpty()) {
            localCache.confirmRead(userId, confirmedIds)
            publishReadSnapshot(userId)
        }
    }

    @Suppress("TooGenericExceptionCaught")
    override suspend fun dismissNotification(notificationId: String): Result<Unit> = suspendResult {
        val rawUserId = uuid(client.userId)
        val item = localCache.current(rawUserId).firstOrNull { it.id == notificationId }
            ?: error("Notification is no longer available")
        localCache.dismiss(rawUserId, notificationId)
        try {
            client.upsertTable(
                "notification_dismissals?on_conflict=user_id,source_table,source_id",
                buildJsonObject {
                    put("user_id", rawUserId)
                    put("source_table", item.sourceTable)
                    put("source_id", notificationId)
                },
            )
        } catch (error: Exception) {
            localCache.restore(rawUserId, item)
            throw error
        }
    }

    override suspend fun getInboxNotification(notificationId: String): Result<PostNotification?> = suspendResult {
        val rawUserId = uuid(client.userId)
        val cached = localCache.current(rawUserId).firstOrNull { it.id == notificationId }
            ?.takeUnless { localCache.isLocallyDismissed(rawUserId, it) }
        if (cached != null && cached.inboxAudience != null) {
            cachedDetailValidationScope.launch {
                try {
                    if (client.userIdOrNull == rawUserId && isDismissed(rawUserId, cached)) {
                        localCache.removeFromCache(rawUserId, cached.id)
                    }
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                    // Keep the cached detail visible when remote validation is unavailable.
                }
            }
            cached
        } else {
            loadInboxNotificationFromServer(rawUserId, notificationId)
        }
    }

    override suspend fun refreshInboxNotification(notificationId: String): Result<PostNotification?> = suspendResult {
        val rawUserId = uuid(client.userId)
        loadInboxNotificationFromServer(rawUserId, notificationId)
    }

    private suspend fun loadInboxNotificationFromServer(
        rawUserId: String,
        notificationId: String,
    ): PostNotification? {
        val readVersionAtStart = localCache.currentReadVersion(rawUserId)
        val userId = urlEncode(rawUserId)
        val id = urlEncode(uuid(notificationId))
        val inboxItem = client.table(
            "notification_inbox?select=*&id=eq.$id&recipient_id=eq.$userId&limit=1",
        ).jsonArray.singleOrNull()?.jsonObject?.toInboxNotification()
        val item = if (inboxItem == null) {
            loadPersonalNotificationById(rawUserId, notificationId)
        } else if (inboxItem.sourceOriginTable == "notifications" && inboxItem.sourceId != null) {
            val source = loadPersonalNotificationById(rawUserId, inboxItem.sourceId)
            source?.copy(
                id = inboxItem.id,
                targetType = inboxItem.targetType ?: source.targetType,
                targetId = inboxItem.targetId ?: source.targetId,
                readAt = inboxItem.readAt ?: source.readAt,
                sourceTable = inboxItem.sourceTable,
                recipientId = inboxItem.recipientId,
                sourceId = inboxItem.sourceId,
                sourceOriginTable = inboxItem.sourceOriginTable,
                sourceAudience = source.inboxAudience,
            ) ?: inboxItem
        } else {
            inboxItem
        }
        check(client.userIdOrNull == rawUserId) { "Phiên đăng nhập đã thay đổi khi tải thông báo" }
        return item?.takeIf { candidate ->
            !localCache.isLocallyDismissed(rawUserId, candidate) &&
                !isDismissed(rawUserId, candidate)
        }?.let { notification ->
            localCache.replaceFromServerItem(rawUserId, notification, readVersionAtStart)
            confirmServerRead(rawUserId, notification)
            localCache.current(rawUserId).firstOrNull { cached ->
                cached.sourceTable == notification.sourceTable && cached.id == notification.id
            } ?: notification
        }
    }

    private suspend fun loadPersonalNotificationById(userId: String, notificationId: String): PostNotification? {
        val encodedUserId = urlEncode(userId)
        val id = urlEncode(uuid(notificationId))
        val notification = client.table(
            "notifications?select=*&id=eq.$id&or=(user_id.eq.$encodedUserId,recipient_id.eq.$encodedUserId," +
                "and(user_id.is.null,recipient_id.is.null))&limit=1",
        ).jsonArray.singleOrNull()?.jsonObject?.toUniversityNotification()
        return notification?.let { item ->
            if (!item.isCampusWide) {
                item
            } else {
                loadCampusReadAt(encodedUserId, setOf(item.id))[item.id]?.let { item.copy(readAt = it) } ?: item
            }
        }
    }

    private suspend fun isDismissed(userId: String, item: PostNotification): Boolean {
        if (isDismissed(userId, item.sourceTable, item.id)) return true
        return item.sourceTable == "notification_inbox" &&
            item.sourceOriginTable == "notifications" &&
            item.sourceId?.let { isDismissed(userId, "notifications", it) } == true
    }

    private suspend fun isDismissed(userId: String, sourceTable: String, sourceId: String): Boolean = client.table(
        "notification_dismissals?select=source_id&user_id=eq.${urlEncode(userId)}" +
            "&source_table=eq.${urlEncode(sourceTable)}&source_id=eq.${urlEncode(uuid(sourceId))}&limit=1",
    ).jsonArray.isNotEmpty()

    private suspend fun publishReadSnapshot(userId: String) {
        _inboxReadSnapshots.emit(InboxReadSnapshot(userId, localCache.confirmedReadIds(userId)))
    }

    private suspend fun confirmServerRead(userId: String, item: PostNotification) {
        if (item.readAt != null) {
            localCache.confirmRead(userId, setOf(item.id))
            publishReadSnapshot(userId)
        }
    }
}

@Singleton
class SupabaseAnnouncementRepository @Inject constructor(
    private val client: SupabaseRestClient,
) : AnnouncementRepository {
    private fun PostNotification.asAnnouncement() = Announcement(
        id = id,
        category = when (category) {
            NotificationCategory.ACADEMIC, NotificationCategory.EXAMINATION -> AnnouncementCategory.TRAINING
            NotificationCategory.TUITION -> AnnouncementCategory.TUITION
            NotificationCategory.ACTIVITIES -> AnnouncementCategory.YOUTH_UNION
            else -> AnnouncementCategory.STUDENT_AFFAIRS
        },
        title = title,
        summary = summary.ifBlank { null },
        publisher = author,
        publishedAt = Instant.ofEpochMilli(publishedAt).atZone(universityZone).toLocalDateTime(),
        imageUrl = imageUrl,
    )

    override suspend fun homeFeed(): Result<HomeFeed> = suspendResult {
        val notices = client.table(
            "notifications?select=*&user_id=is.null&recipient_id=is.null&" +
                "order=is_pinned.desc,published_at.desc&limit=50",
        )
            .jsonArray.map { it.jsonObject.toUniversityNotification() }
        HomeFeed(
            banners = notices.filter { it.isPinned }.take(5).map { HomeBanner(it.asAnnouncement()) },
            latest = notices.map { it.asAnnouncement() },
        )
    }

    override suspend fun detail(id: String): Result<AnnouncementDetail?> = suspendResult {
        val notice = client.table("notifications?select=*&id=eq.${urlEncode(uuid(id))}&limit=1")
            .jsonArray.singleOrNull()?.jsonObject?.toUniversityNotification() ?: return@suspendResult null
        val announcement = notice.asAnnouncement()
        AnnouncementDetail(
            id = announcement.id,
            category = announcement.category,
            title = announcement.title,
            publisher = announcement.publisher,
            publishedAt = announcement.publishedAt,
            lead = notice.summary.ifBlank { null },
            blocks = notice.content.takeIf { it.isNotBlank() }?.let { listOf(AnnouncementBlock.Paragraph(it)) }.orEmpty(),
            imageUrl = notice.imageUrl,
            attachmentUrl = notice.attachmentUrl,
            attachments = notice.attachmentUrl?.let { url ->
                listOf(AnnouncementAttachment(url.substringAfterLast('/'), "", url = url))
            }.orEmpty(),
        )
    }
}

@Singleton
class SupabaseUserRepository @Inject constructor(
    private val client: SupabaseRestClient,
    private val session: SessionRepository,
) : UserRepository {
    private suspend fun currentProfile(): User? = client.table(
        "profiles?select=*&id=eq.${urlEncode(uuid(client.userId))}&limit=1",
    ).jsonArray.singleOrNull()?.jsonObject?.let { row ->
        User(
            uid = client.userId,
            studentId = row.string("student_id").orEmpty(),
            email = row.string("email").orEmpty(),
            displayName = row.string("display_name").orEmpty(),
            className = row.string("class_name").orEmpty(),
            major = row.string("major").orEmpty(),
            faculty = row.string("faculty").orEmpty(),
            avatarUrl = row.string("avatar_url"),
            phoneNumber = row.string("phone_number"),
            role = row.string("role") ?: "student",
        )
    }

    override fun getUserProfile(uid: String): Flow<User?> = flow {
        emit(if (uid == client.userId) currentProfile() else null)
    }

    override fun getCurrentUser(): Flow<User?> = session.session.map { value ->
        if (value.profile == null) null else currentProfile()
    }

    override suspend fun updateProfile(user: User): Result<Unit> = suspendResult {
        check(user.uid == client.userId) { "Cannot update another user's profile" }
        val body = buildJsonObject {
            put("display_name", user.displayName)
            put("phone_number", user.phoneNumber ?: "")
            user.avatarUrl?.let { put("avatar_url", it) }
        }
        client.patchTable("profiles?id=eq.${urlEncode(uuid(client.userId))}", body)
        Unit
    }
}
