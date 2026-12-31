package com.giathinh.uthconnect.data.repository

import com.giathinh.uthconnect.BuildConfig
import com.giathinh.uthconnect.core.util.AppErrorReporter
import com.giathinh.uthconnect.domain.repository.HttpStatusError
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.timeout
import io.ktor.client.request.headers
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.contentType
import io.ktor.http.encodeURLPathPart
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.IOException
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import javax.inject.Inject
import javax.inject.Singleton

/** Minimal PostgREST/GoTrue transport. Only publishable keys are shipped in the APK. */
private const val STORAGE_READ_TIMEOUT_MS = 60_000L
private const val NANOS_PER_MILLISECOND = 1_000_000L
private const val DEFAULT_REQUEST_TIMEOUT_MS = 15_000L
private const val HTTP_OK_MIN = 200
private const val HTTP_OK_MAX = 299
private const val HTTP_BAD_REQUEST = 400
private const val HTTP_UNAUTHORIZED = 401
private const val HTTP_NOT_FOUND = 404
private const val HTTP_REQUEST_TIMEOUT = 408
private const val HTTP_CLIENT_ERROR_MAX = 499
private const val TOKEN_REFRESH_LEAD_MS = 30_000L
private const val DEFAULT_TOKEN_EXPIRES_IN_SECONDS = 3600L
private const val MILLIS_PER_SECOND = 1000L

internal fun isRejectedRefresh(status: Int): Boolean = status == HTTP_BAD_REQUEST || status == HTTP_UNAUTHORIZED

internal data class RejectedSupabaseSession(val userId: String, val identity: Any)

internal data class RawHttpResponse(val status: Int, val body: String)

private fun defaultSupabaseHttpClient(): HttpClient = HttpClient(OkHttp) {
    engine {
        config {
            addInterceptor { chain -> chain.proceed(chain.request().preventReelToggleReplay()) }
        }
    }
    expectSuccess = false
    install(HttpTimeout)
}

@Singleton
class SupabaseRestClient internal constructor(
    private val httpClient: HttpClient,
    initialStore: SecureSessionStore?,
    private val clockMillis: () -> Long,
    private val customExecutor: (suspend (RestRequest) -> RawHttpResponse)?,
) {
    @Inject
    constructor(secureStore: SecureSessionStore) : this(
        httpClient = defaultSupabaseHttpClient(),
        initialStore = secureStore,
        clockMillis = System::currentTimeMillis,
        customExecutor = null,
    )

    internal constructor() : this(
        httpClient = defaultSupabaseHttpClient(),
        initialStore = null,
        clockMillis = System::currentTimeMillis,
        customExecutor = null,
    )

    internal constructor(
        clockMillis: () -> Long = System::currentTimeMillis,
        executor: suspend (RestRequest) -> RawHttpResponse,
    ) : this(
        httpClient = defaultSupabaseHttpClient(),
        initialStore = null,
        clockMillis = clockMillis,
        customExecutor = executor,
    )

    private val json = Json { ignoreUnknownKeys = true }
    private val sessionMutex = SessionMutationGate()

    @Volatile private var sessionStore: SecureSessionStore? = initialStore

    @Volatile private var rememberSession = false

    private val authenticatedUid = MutableStateFlow<String?>(null)
    val userIds = authenticatedUid.asStateFlow()

    @Volatile private var credentials: Credentials? = null
        set(value) {
            field = value
            authenticatedUid.value = value?.userId
        }

    @Volatile private var onTerminalRefreshRejection: ((RejectedSupabaseSession) -> Unit)? = null

    val userId: String get() = credentials?.userId ?: error("Supabase sign-in required")
    val userIdOrNull: String? get() = credentials?.userId
    internal val sessionIdentity: RejectedSupabaseSession?
        get() = credentials?.let { RejectedSupabaseSession(it.userId, it.sessionIdentity) }

    /** Called by the session repository, which owns the remember-me decision. */
    fun attachSecureStore(store: SecureSessionStore) {
        sessionStore = store
    }

    /** The handler must only enqueue work and must not block or call back into this client. */
    internal fun attachTerminalRefreshRejectionHandler(handler: (RejectedSupabaseSession) -> Unit) {
        onTerminalRefreshRejection = handler
    }

    /** Restores a persisted session, clearing it only when the refresh token is rejected. */
    suspend fun restoreSavedSession(requestTimeoutMs: Int? = null): Boolean = withContext(Dispatchers.IO) {
        sessionMutex.withLock {
            val saved = sessionStore?.load() ?: return@withLock false
            if (credentials != null) return@withLock true
            try {
                val deadlineNanos = requestTimeoutMs?.let { System.nanoTime() + it * NANOS_PER_MILLISECOND }
                val updated = refreshSession(saved.userId, saved.refreshToken, deadlineNanos)
                // Once refresh succeeds, finish persisting the rotated token even if the caller timed out.
                withContext(NonCancellable) {
                    sessionStore?.save(updated.userId, updated.refreshToken)
                    rememberSession = true
                    credentials = updated
                }
                true
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: SupabaseHttpException) {
                if (error.status == 400 || error.status == 401) {
                    sessionStore?.clear()
                    rememberSession = false
                    false
                } else {
                    throw error
                }
            }
        }
    }

    /** Updates whether the current refresh token should be persisted across launches. */
    suspend fun setRememberSession(remember: Boolean) {
        sessionMutex.withLock {
            rememberSession = remember
            if (remember) {
                val current = credentials ?: error("No authenticated Supabase session")
                sessionStore?.save(current.userId, current.refreshToken)
            } else {
                sessionStore?.clear()
            }
        }
    }

    /** Authenticates with Supabase and replaces any prior in-memory session. */
    suspend fun signIn(email: String, password: String) {
        sessionMutex.withLock {
            // A failed login must not accidentally leave the previous user's tokens active.
            // Password confirmation is a separate flow and must preserve the current session on failure.
            credentials = null
            CrashIdentity.clear()
            rememberSession = false
            sessionStore?.clear()
            val data = send(
                "/auth/v1/token?grant_type=password",
                "POST",
                buildJsonObject {
                    put("email", email)
                    put("password", password)
                },
                bearer = null,
            ).jsonObject
            credentials = parseCredentials(data)
        }
    }

    /** Exchanges a Google ID token + raw nonce directly with GoTrue so only this client owns the refresh token. */
    suspend fun signInWithGoogleIdToken(idToken: String, rawNonce: String) {
        sessionMutex.withLock {
            credentials = null
            CrashIdentity.clear()
            rememberSession = false
            sessionStore?.clear()
            val data = send(
                "/auth/v1/token?grant_type=id_token",
                "POST",
                buildJsonObject {
                    put("provider", "google")
                    put("id_token", idToken)
                    put("nonce", rawNonce)
                },
                bearer = null,
            ).jsonObject
            credentials = parseCredentials(data)
        }
    }

    /** Validate the old password without replacing or rotating the active session. */
    suspend fun verifyCurrentPassword(email: String, password: String): Boolean {
        val currentUserId = userId
        val response = send(
            "/auth/v1/token?grant_type=password",
            "POST",
            buildJsonObject {
                put("email", email)
                put("password", password)
            },
            bearer = null,
        ).jsonObject
        return parseCredentials(response).userId == currentUserId
    }

    private fun urlEncode(value: String): String = URLEncoder.encode(value, StandardCharsets.UTF_8.name())

    /** Creates an account and returns the authentication response. */
    suspend fun signUp(
        email: String,
        password: String,
        displayName: String,
        faculty: String,
        redirectTo: String = "",
        studentId: String? = null,
    ): JsonObject = sessionMutex.withLock {
        val encodedRedirect = urlEncode(redirectTo)
        val payload = buildJsonObject {
            put("email", email)
            put("password", password)
            put(
                "data",
                buildJsonObject {
                    put("display_name", displayName)
                    put("faculty", faculty)
                    studentId?.trim()?.takeIf(String::isNotBlank)?.let { put("student_id", it) }
                },
            )
        }
        val response = send(if (redirectTo.isBlank()) "/auth/v1/signup" else "/auth/v1/signup?redirect_to=$encodedRedirect", "POST", payload, bearer = null).jsonObject
        val hasAccessToken = (response["access_token"] as? JsonPrimitive)?.contentOrNull?.isNotBlank() == true
        if (hasAccessToken && response["user"] is JsonObject) {
            credentials = parseCredentials(response)
        }
        response
    }

    /** Verifies a 6–8 digit signup/email OTP and stores the resulting session if returned. */
    suspend fun verifySignupOtp(email: String, token: String): JsonObject = sessionMutex.withLock {
        val response = send(
            "/auth/v1/verify",
            "POST",
            buildJsonObject {
                put("type", "email")
                put("email", email)
                put("token", token)
            },
            bearer = null,
        ).jsonObject
        if (response.containsKey("access_token") && response.containsKey("user")) {
            credentials = parseCredentials(response)
        }
        response
    }

    /** Requests a password recovery message for the supplied email. */
    suspend fun recoverPassword(email: String, redirectTo: String = "") {
        val payload = buildJsonObject { put("email", email) }
        val path = if (redirectTo.isBlank()) {
            "/auth/v1/recover"
        } else {
            val encodedRedirect = urlEncode(redirectTo)
            "/auth/v1/recover?redirect_to=$encodedRedirect"
        }
        send(path, "POST", payload, bearer = null)
    }

    /**
     * One-shot recovery: use the access token returned by GoTrue OTP verification
     * exclusively for updating that account's password. Never adopt or persist it.
     */
    suspend fun resetPasswordWithOtp(email: String, otp: String, password: String) {
        val verified = send(
            "/auth/v1/verify",
            "POST",
            buildJsonObject {
                put("type", "recovery")
                put("email", email)
                put("token", otp)
            },
            bearer = null,
        ).jsonObject
        val recoveryAccessToken = verified["access_token"]?.jsonPrimitive?.content
            ?: error("Supabase recovery verification did not return a session")
        resetPasswordWithToken(recoveryAccessToken, password)
    }

    /** Updates the user's password using a recovery access token obtained via deep link. */
    suspend fun resetPasswordWithToken(recoveryAccessToken: String, password: String) {
        send(
            "/auth/v1/user",
            "PUT",
            buildJsonObject { put("password", password) },
            bearer = recoveryAccessToken,
        )
        try {
            send(
                "/auth/v1/logout?scope=local",
                "POST",
                bearer = recoveryAccessToken,
                deadlineNanos = System.nanoTime() + 5_000 * NANOS_PER_MILLISECOND,
            )
        } catch (_: SupabaseHttpException) {
            android.util.Log.w("SupabaseRestClient", "Unable to revoke the recovery session")
        } catch (_: IOException) {
            android.util.Log.w("SupabaseRestClient", "Recovery session revocation could not reach the server")
        }
    }

    /** Verifies a token hash from email link (recovery or signup) and returns access token if present. */
    suspend fun verifyEmailTokenHash(tokenHash: String, type: String): JsonObject = send(
        "/auth/v1/verify",
        "POST",
        buildJsonObject {
            put("type", type)
            put("token_hash", tokenHash)
        },
        bearer = null,
    ).jsonObject

    /** Sends a signup verification email, never a password-recovery email. */
    suspend fun resendSignupConfirmation(email: String, redirectTo: String = "") {
        val path = if (redirectTo.isBlank()) {
            "/auth/v1/resend"
        } else {
            "/auth/v1/resend?redirect_to=${urlEncode(redirectTo)}"
        }
        send(
            path,
            "POST",
            buildJsonObject {
                put("type", "signup")
                put("email", email)
            },
            bearer = null,
        )
    }

    /** Clears the active credentials and any persisted refresh token. */
    suspend fun signOut() = sessionMutex.withLock {
        val old = credentials
        credentials = null
        CrashIdentity.clear()
        rememberSession = false
        sessionStore?.clear()
        if (old != null) {
            try {
                send("/auth/v1/logout", "POST", bearer = old.accessToken)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: SupabaseHttpException) {
                AppErrorReporter.warn("SupabaseRestClient", "Remote sign-out rejected with HTTP ${error.status}", error)
            } catch (error: IOException) {
                AppErrorReporter.warn("SupabaseRestClient", "Remote sign-out failed while offline or timed out", error)
            } catch (error: SerializationException) {
                AppErrorReporter.recordUnexpected("SupabaseRestClient", "Remote sign-out payload error", error)
            } catch (error: IllegalStateException) {
                AppErrorReporter.recordUnexpected("SupabaseRestClient", "Remote sign-out unexpected state", error)
            }
        }
    }

    /**
     * Adopts a session that was established outside this client — today only the
     * supabase-kt native Google exchange. The tokens behave identically to a password
     * login, so [freshToken] can still refresh them through `grant_type=refresh_token`.
     *
     * The session repository subsequently applies the user's remember-me choice.
     */
    suspend fun attachSession(
        userId: String,
        accessToken: String,
        refreshToken: String,
        expiresInSeconds: Long,
    ) = withSessionMutation {
        attachSessionLocked(userId, accessToken, refreshToken, expiresInSeconds)
    }

    /** Runs an external auth exchange in order with restores and other session changes. */
    internal suspend fun <T> withSessionMutation(block: suspend () -> T): T = sessionMutex.withLock { block() }

    /** Installs credentials while the caller already owns [sessionMutex]. */
    internal fun attachSessionLocked(
        userId: String,
        accessToken: String,
        refreshToken: String,
        expiresInSeconds: Long,
    ) {
        credentials = Credentials(
            userId = userId,
            accessToken = accessToken,
            refreshToken = refreshToken,
            expiresAtMillis = clockMillis() + expiresInSeconds.coerceAtLeast(0L) * MILLIS_PER_SECOND,
        )
        rememberSession = false
        sessionStore?.clear()
    }

    suspend fun table(
        path: String,
        allowAnonymous: Boolean = false,
    ): JsonElement = authorized("/rest/v1/$path", "GET", allowAnonymous = allowAnonymous)

    /** Updates matching rows through PostgREST. */
    suspend fun patchTable(
        path: String,
        body: JsonObject,
        expectedUserId: String? = null,
    ): JsonElement = authorized("/rest/v1/$path", "PATCH", body, expectedUserId = expectedUserId)

    /** Inserts a row through PostgREST and returns the server response. */
    suspend fun insertTable(path: String, body: JsonObject): JsonElement = authorized("/rest/v1/$path", "POST", body)

    /** Inserts without requesting the row back, so only INSERT permission is needed. */
    suspend fun insertTableMinimal(path: String, body: JsonObject, expectedUserId: String) {
        authorized("/rest/v1/$path", "POST", body, prefer = "return=minimal", expectedUserId = expectedUserId)
    }

    /** Deletes matching rows through PostgREST. */
    suspend fun deleteTable(path: String, requestTimeoutMs: Int? = null): JsonElement = authorized("/rest/v1/$path", "DELETE", requestTimeoutMs = requestTimeoutMs)

    /** Inserts or updates a row using a PostgREST unique constraint as the conflict key. */
    suspend fun upsertTable(path: String, body: JsonObject): JsonElement = authorized("/rest/v1/$path", "POST", body, "resolution=merge-duplicates,return=minimal")

    /** Invokes an authenticated Postgres RPC function. */
    suspend fun rpc(
        function: String,
        params: JsonObject,
        expectedUserId: String? = null,
    ): JsonElement = authorized(
        "/rest/v1/rpc/$function",
        "POST",
        params,
        expectedUserId = expectedUserId,
    )

    /** Calls the read-only student assistant with the session identity checked at send time. */
    suspend fun studentAssistant(
        body: JsonObject,
        expectedUserId: String,
        requestTimeoutMs: Int = 10_000,
    ): JsonElement = authorized(
        "/functions/v1/student-assistant?documentCitations=1&smartClarify=1&aiAnswer=1" +
            "&regulationHints=1&tuitionClarification=1&academicClarification=1&academicAnswer=1",
        "POST",
        body,
        requestTimeoutMs = requestTimeoutMs,
        expectedUserId = expectedUserId,
    )

    /** Returns the public object URL for a bucket and path. */
    fun publicStorageUrl(bucket: String, path: String): String {
        val cleanPath = path.trimStart('/')
        return "${BuildConfig.SUPABASE_URL}/storage/v1/object/public/$bucket/$cleanPath"
    }

    /** Upload nhị phân lên Storage qua Ktor; path phải thuộc thư mục `auth.uid()` để qua RLS. */
    suspend fun uploadStorageObject(
        bucket: String,
        path: String,
        bytes: ByteArray,
        contentType: String,
        expectedUserId: String? = null,
        upsert: Boolean = false,
    ): String {
        val cleanPath = path.trimStart('/')
        storageRequest(
            StorageOperation(
                encodedEndpoint = encodedStorageObjectPath(bucket, cleanPath),
                method = "POST",
                body = bytes,
                contentType = contentType,
                expectedUserId = expectedUserId,
                upsert = upsert,
                ignoreNotFound = false,
            ),
        )
        return publicStorageUrl(bucket, cleanPath)
    }

    suspend fun deleteStorageObject(
        bucket: String,
        path: String,
        ignoreNotFound: Boolean = false,
    ) {
        storageRequest(
            StorageOperation(
                encodedEndpoint = encodedStorageObjectPath(bucket, path.trimStart('/')),
                method = "DELETE",
                ignoreNotFound = ignoreNotFound,
            ),
        )
    }

    /** Updates the password for the currently authenticated user. */
    suspend fun updatePassword(password: String, expectedUserId: String? = null): JsonElement {
        val body = buildJsonObject { put("password", password) }
        val initial = freshBearer(expectedUserId = expectedUserId)
        return try {
            send("/auth/v1/user", "PUT", body, bearer = initial.accessToken)
        } catch (error: SupabaseHttpException) {
            if (error.status != HTTP_UNAUTHORIZED) throw error
            val pinnedUserId = expectedUserId ?: initial.userId
            val refreshed = freshBearer(
                expectedUserId = pinnedUserId,
                forceRefresh = true,
                rejectedAccessToken = initial.accessToken,
            )
            send("/auth/v1/user", "PUT", body, bearer = refreshed.accessToken)
        }
    }

    private suspend fun authorized(
        path: String,
        method: String,
        body: JsonObject? = null,
        prefer: String? = null,
        allowAnonymous: Boolean = false,
        requestTimeoutMs: Int? = null,
        expectedUserId: String? = null,
    ): JsonElement {
        val deadlineNanos = requestTimeoutMs?.let { System.nanoTime() + it * NANOS_PER_MILLISECOND }
        val initial = if (allowAnonymous) {
            freshBearerOrNull(deadlineNanos = deadlineNanos, expectedUserId = expectedUserId)
        } else {
            freshBearer(deadlineNanos = deadlineNanos, expectedUserId = expectedUserId)
        }
        return try {
            send(path, method, body, bearer = initial?.accessToken, prefer = prefer, deadlineNanos = deadlineNanos)
        } catch (error: SupabaseHttpException) {
            if (error.status != HTTP_UNAUTHORIZED || initial == null) throw error
            val pinnedUserId = expectedUserId ?: initial.userId
            val refreshed = if (allowAnonymous) {
                freshBearerOrNull(
                    deadlineNanos = deadlineNanos,
                    expectedUserId = pinnedUserId,
                    forceRefresh = true,
                    rejectedAccessToken = initial.accessToken,
                )
            } else {
                freshBearer(
                    deadlineNanos = deadlineNanos,
                    expectedUserId = pinnedUserId,
                    forceRefresh = true,
                    rejectedAccessToken = initial.accessToken,
                )
            }
            send(path, method, body, bearer = refreshed?.accessToken, prefer = prefer, deadlineNanos = deadlineNanos)
        }
    }

    private suspend fun freshBearerOrNull(
        deadlineNanos: Long? = null,
        expectedUserId: String? = null,
        forceRefresh: Boolean = false,
        rejectedAccessToken: String? = null,
    ): AcquiredBearer? = AppErrorReporter.runReporting(
        tag = "SupabaseRestClient",
        operation = "freshBearerOrNull",
        onFailure = { null },
    ) {
        freshBearer(
            deadlineNanos = deadlineNanos,
            expectedUserId = expectedUserId,
            forceRefresh = forceRefresh,
            rejectedAccessToken = rejectedAccessToken,
        )
    }

    private fun encodedStorageObjectPath(bucket: String, cleanPath: String): String {
        val encodedBucket = bucket.encodeURLPathPart()
        val encodedPath = cleanPath.split('/').joinToString("/") { it.encodeURLPathPart() }
        return "/storage/v1/object/$encodedBucket/$encodedPath"
    }

    private data class StorageOperation(
        val encodedEndpoint: String,
        val method: String,
        val body: ByteArray? = null,
        val contentType: String? = null,
        val expectedUserId: String? = null,
        val upsert: Boolean = false,
        val ignoreNotFound: Boolean = false,
    )

    private suspend fun storageRequest(op: StorageOperation) {
        require(BuildConfig.USE_SUPABASE) { "Supabase is disabled" }
        val initial = freshBearer(expectedUserId = op.expectedUserId)
        try {
            sendStorage(op, initial.accessToken)
        } catch (error: SupabaseHttpException) {
            if (error.status != HTTP_UNAUTHORIZED) throw error
            val pinnedUserId = op.expectedUserId ?: initial.userId
            val refreshed = freshBearer(
                expectedUserId = pinnedUserId,
                forceRefresh = true,
                rejectedAccessToken = initial.accessToken,
            )
            sendStorage(op, refreshed.accessToken)
        }
    }

    private suspend fun sendStorage(op: StorageOperation, accessToken: String) {
        val request = RestRequest(
            path = op.encodedEndpoint,
            method = op.method,
            body = null,
            rawBody = op.body,
            rawContentType = op.contentType,
            bearer = accessToken,
            prefer = null,
            upsert = op.upsert,
            timeoutMs = STORAGE_READ_TIMEOUT_MS,
        )
        val raw = runRequest(request)
        if (raw.status in HTTP_OK_MIN..HTTP_OK_MAX) return
        if (op.ignoreNotFound && isStorageNotFound(raw.status, raw.body, json)) return
        val parsed = parseSupabaseError(raw.body, raw.status, json)
        throw SupabaseHttpException(raw.status, parsed.message, parsed.errorCode)
    }

    /** Returns the current access token, refreshing it when it is close to expiration. */
    internal suspend fun realtimeAccessToken(userId: String): String = freshBearer(expectedUserId = userId).accessToken

    private fun Credentials.isFresh(): Boolean = clockMillis() < expiresAtMillis - TOKEN_REFRESH_LEAD_MS

    private fun Credentials.canReuse(forceRefresh: Boolean, rejectedAccessToken: String?): Boolean {
        val rotated = forceRefresh && rejectedAccessToken != null && accessToken != rejectedAccessToken
        return rotated || (!forceRefresh && isFresh())
    }

    private suspend fun freshBearer(
        deadlineNanos: Long? = null,
        expectedUserId: String? = null,
        forceRefresh: Boolean = false,
        rejectedAccessToken: String? = null,
    ): AcquiredBearer {
        val session = credentials ?: error("Supabase sign-in required")
        expectedUserId?.let { check(session.userId == it) { "Supabase session changed" } }
        if (!forceRefresh && session.isFresh()) return AcquiredBearer(session.userId, session.accessToken)
        return sessionMutex.withLock {
            val latest = credentials ?: error("Supabase session expired")
            expectedUserId?.let { check(latest.userId == it) { "Supabase session changed" } }
            if (latest.canReuse(forceRefresh, rejectedAccessToken)) {
                return@withLock AcquiredBearer(latest.userId, latest.accessToken)
            }
            AcquiredBearer(latest.userId, rotateSessionLocked(latest, deadlineNanos))
        }
    }

    private suspend fun rotateSessionLocked(latest: Credentials, deadlineNanos: Long?): String = try {
        val updated = refreshSession(latest.userId, latest.refreshToken, deadlineNanos)
            .copy(sessionIdentity = latest.sessionIdentity)
        if (rememberSession) sessionStore?.save(updated.userId, updated.refreshToken)
        credentials = updated
        updated.accessToken
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: SupabaseHttpException) {
        if (isRejectedRefresh(error.status)) {
            clearRejectedSessionLocked(latest)
            throw normalizeRejectedRefreshError(error)
        }
        throw error
    }

    private fun normalizeRejectedRefreshError(error: SupabaseHttpException): SupabaseHttpException {
        if (error.status == HTTP_UNAUTHORIZED) return error
        return SupabaseHttpException(
            status = HTTP_UNAUTHORIZED,
            message = error.message ?: "Supabase session expired",
            errorCode = error.errorCode,
        ).apply { initCause(error) }
    }

    private fun clearRejectedSessionLocked(latest: Credentials) {
        credentials = null
        CrashIdentity.clear()
        rememberSession = false
        AppErrorReporter.runReporting(
            tag = "SupabaseRestClient",
            operation = "clearRejectedRefreshToken",
            onFailure = { Unit },
        ) { sessionStore?.clear() }
        notifyTerminalRefreshRejection(RejectedSupabaseSession(latest.userId, latest.sessionIdentity))
    }

    private fun notifyTerminalRefreshRejection(rejected: RejectedSupabaseSession) {
        runCatching { onTerminalRefreshRejection?.invoke(rejected) }
            .exceptionOrNull()
            ?.let {
                AppErrorReporter.recordUnexpected("SupabaseRestClient", "Unable to queue rejected session cleanup", it)
            }
    }

    /** Rotates a refresh token and rejects a response for a different authenticated user. */
    private suspend fun refreshSession(
        expectedUserId: String,
        refreshToken: String,
        deadlineNanos: Long? = null,
    ): Credentials {
        val updated = parseCredentials(
            send(
                "/auth/v1/token?grant_type=refresh_token",
                "POST",
                buildJsonObject { put("refresh_token", refreshToken) },
                bearer = null,
                deadlineNanos = deadlineNanos,
            ).jsonObject,
        )
        check(updated.userId == expectedUserId) { "Session user changed" }
        return updated
    }

    /** Parses the session fields returned by the Supabase Auth API. */
    private fun parseCredentials(payload: JsonObject): Credentials {
        val id = payload["user"]?.jsonObject?.get("id")?.jsonPrimitive?.content
            ?: error("Auth response missing user ID")
        val access = payload["access_token"]?.jsonPrimitive?.content
            ?: error("Auth response missing access token")
        val refresh = payload["refresh_token"]?.jsonPrimitive?.content
            ?: error("Auth response missing refresh token")
        val expiresIn = payload["expires_in"]?.jsonPrimitive?.content?.toLongOrNull()
            ?: DEFAULT_TOKEN_EXPIRES_IN_SECONDS
        return Credentials(id, access, refresh, clockMillis() + expiresIn * MILLIS_PER_SECOND)
    }

    /** Performs one HTTP request and converts non-success responses to [SupabaseHttpException]. */
    private suspend fun send(
        path: String,
        method: String,
        body: JsonObject? = null,
        bearer: String?,
        prefer: String? = null,
        deadlineNanos: Long? = null,
    ): JsonElement {
        require(BuildConfig.USE_SUPABASE) { "Supabase is disabled" }
        val request = RestRequest(
            path = path,
            method = method,
            body = body,
            rawBody = null,
            rawContentType = null,
            bearer = bearer,
            prefer = prefer,
            upsert = false,
            timeoutMs = requestTimeoutMs(deadlineNanos),
        )
        val raw = runRequest(request)
        val responseBody = raw.body
        val status = raw.status
        if (status !in HTTP_OK_MIN..HTTP_OK_MAX) {
            val parsed = parseSupabaseError(responseBody, status, json)
            val exception = SupabaseHttpException(status, parsed.message, parsed.errorCode)
            if (path.startsWith("/auth/v1/")) {
                val endpointPath = path.substringBefore('?')
                val codeSuffix = parsed.errorCode?.let { " error_code=$it" }.orEmpty()
                AppErrorReporter.warn(
                    "SupabaseRestClient",
                    "Auth request failed: $method $endpointPath HTTP $status$codeSuffix",
                    exception,
                )
            }
            throw exception
        }
        return if (responseBody.isBlank()) JsonNull else json.parseToJsonElement(responseBody)
    }

    private suspend fun runRequest(request: RestRequest): RawHttpResponse {
        customExecutor?.let { return it(request) }
        val response = executeRequest(request)
        return RawHttpResponse(status = response.status.value, body = response.bodyAsText())
    }

    private suspend fun executeRequest(request: RestRequest) = httpClient.request(
        BuildConfig.SUPABASE_URL + request.path,
    ) {
        method = HttpMethod(request.method)
        timeout {
            requestTimeoutMillis = request.timeoutMs
            socketTimeoutMillis = request.timeoutMs
            connectTimeoutMillis = minOf(request.timeoutMs, DEFAULT_REQUEST_TIMEOUT_MS)
        }
        headers {
            append("apikey", BuildConfig.SUPABASE_PUBLISHABLE_KEY)
            if (request.rawBody == null) {
                append(HttpHeaders.Accept, ContentType.Application.Json.toString())
            }
            request.bearer?.let { append(HttpHeaders.Authorization, "Bearer $it") }
            if (request.upsert) {
                append("x-upsert", "true")
            }
            requestPrefer(request.method, request.path, request.prefer)
                ?.let { append(HttpHeaders.Prefer, it) }
        }
        when {
            request.rawBody != null -> {
                contentType(ContentType.parse(request.rawContentType ?: "application/octet-stream"))
                setBody(request.rawBody)
            }

            request.body != null -> {
                contentType(ContentType.Application.Json)
                setBody(request.body.toString())
            }
        }
    }

    private fun requestTimeoutMs(deadlineNanos: Long?): Long = deadlineNanos?.let { deadline ->
        ((deadline - System.nanoTime()) / NANOS_PER_MILLISECOND)
            .coerceAtLeast(1L)
            .coerceAtMost(Int.MAX_VALUE.toLong())
    } ?: DEFAULT_REQUEST_TIMEOUT_MS

    private fun requestPrefer(method: String, path: String, prefer: String?): String? = prefer ?: when {
        method == "PATCH" -> "return=representation"
        method == "POST" && path.startsWith("/rest/v1/") -> "return=representation"
        else -> null
    }

    internal data class RestRequest(
        val path: String,
        val method: String,
        val body: JsonObject?,
        val rawBody: ByteArray? = null,
        val rawContentType: String? = null,
        val bearer: String?,
        val prefer: String?,
        val upsert: Boolean = false,
        val timeoutMs: Long,
    )

    private data class AcquiredBearer(
        val userId: String,
        val accessToken: String,
    )

    private data class Credentials(
        val userId: String,
        val accessToken: String,
        val refreshToken: String,
        val expiresAtMillis: Long,
        val sessionIdentity: Any = Any(),
    )
}

internal fun isStorageNotFound(status: Int, responseBody: String, json: Json): Boolean = when (status) {
    HTTP_NOT_FOUND -> true

    HTTP_BAD_REQUEST -> {
        val obj = runCatching { json.parseToJsonElement(responseBody) as? JsonObject }.getOrNull()
        val statusCode = obj?.nonBlankPrimitive("statusCode")
        val error = obj?.nonBlankPrimitive("error")
        val message = obj?.nonBlankPrimitive("message").orEmpty()
        statusCode == HTTP_NOT_FOUND.toString() ||
            error.equals("not_found", ignoreCase = true) ||
            message.contains("Object not found", ignoreCase = true)
    }

    else -> false
}

internal data class ParsedSupabaseError(
    val message: String,
    val errorCode: String? = null,
)

internal fun parseSupabaseError(
    responseBody: String,
    status: Int,
    json: Json = Json { ignoreUnknownKeys = true },
): ParsedSupabaseError {
    val errorObj = runCatching { json.parseToJsonElement(responseBody) as? JsonObject }.getOrNull()
    val errorCode = errorObj?.nonBlankPrimitive("error_code")
    val rawMessage = errorObj?.let { obj ->
        obj.nonBlankPrimitive("error_description")
            ?: obj.nonBlankPrimitive("message")
            ?: obj.nonBlankPrimitive("msg")
            ?: obj.nonBlankPrimitive("error")
    }
    val message = when {
        rawMessage != null && errorCode != null && !rawMessage.contains(errorCode, ignoreCase = true) ->
            "$rawMessage ($errorCode)"

        rawMessage != null -> rawMessage

        errorCode != null -> errorCode

        else -> "Supabase HTTP $status"
    }
    return ParsedSupabaseError(message = message, errorCode = errorCode)
}

private fun JsonObject.nonBlankPrimitive(key: String): String? {
    val value = (this[key] as? JsonPrimitive)?.contentOrNull
    return value?.takeIf(String::isNotBlank)
}

class SupabaseHttpException(
    override val status: Int,
    message: String,
    override val errorCode: String? = null,
) : IllegalStateException(message),
    HttpStatusError

internal fun SupabaseHttpException.isConfirmedClientRejection(): Boolean {
    val isClientError = status in HTTP_BAD_REQUEST..HTTP_CLIENT_ERROR_MAX
    return isClientError && status != HTTP_REQUEST_TIMEOUT
}
