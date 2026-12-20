package com.giathinh.uthconnect.data.repository

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.jsonArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

private const val EXPECTED_HOME_PREVIEW_LIMIT = 5

class SupabaseRestClientAuthTest {
    private fun authPayload(
        userId: String = "00000000-0000-0000-0000-000000000001",
        accessToken: String = "access-1",
        refreshToken: String = "refresh-1",
        expiresIn: Long = 3600L,
    ): String = """{"user":{"id":"$userId"},"access_token":"$accessToken",""" +
        """"refresh_token":"$refreshToken","expires_in":$expiresIn}"""

    @Test
    fun `signInWithGoogleIdToken exchanges via GoTrue id_token grant and owns session`() = runTest {
        var capturedPath: String? = null
        var capturedProvider: String? = null
        val client = SupabaseRestClient(clockMillis = { 1_000L }) { request ->
            capturedPath = request.path
            capturedProvider = request.body?.get("provider")?.toString()
            RawHttpResponse(200, authPayload(accessToken = "google-access", refreshToken = "google-refresh"))
        }

        client.signInWithGoogleIdToken(idToken = "id-tok", rawNonce = "nonce-1")

        assertEquals("/auth/v1/token?grant_type=id_token", capturedPath)
        assertEquals("\"google\"", capturedProvider)
        assertEquals("00000000-0000-0000-0000-000000000001", client.userIdOrNull)
    }

    @Test
    fun `authorized retries once after forced refresh on HTTP 401`() = runTest {
        val refreshCalls = AtomicInteger(0)
        val tableCalls = AtomicInteger(0)
        val client = SupabaseRestClient(clockMillis = { 1_000L }) { request ->
            when {
                request.path == "/auth/v1/token?grant_type=refresh_token" -> {
                    refreshCalls.incrementAndGet()
                    RawHttpResponse(200, authPayload(accessToken = "access-2", refreshToken = "refresh-2"))
                }

                request.path.startsWith("/rest/v1/events") -> {
                    val attempt = tableCalls.incrementAndGet()
                    if (attempt == 1 && request.bearer == "access-1") {
                        RawHttpResponse(401, """{"message":"JWT expired"}""")
                    } else {
                        assertEquals("access-2", request.bearer)
                        RawHttpResponse(200, """[]""")
                    }
                }

                else -> RawHttpResponse(404, """{}""")
            }
        }
        client.attachSession(
            userId = "00000000-0000-0000-0000-000000000001",
            accessToken = "access-1",
            refreshToken = "refresh-1",
            expiresInSeconds = 3600L,
        )

        val rows = client.table("events?select=id").jsonArray

        assertTrue(rows.isEmpty())
        assertEquals(1, refreshCalls.get())
        assertEquals(2, tableCalls.get())
    }

    @Test
    fun `concurrent HTTP 401 failures rotate refresh token only once`() = runTest {
        val refreshCalls = AtomicInteger(0)
        val client = SupabaseRestClient(clockMillis = { 1_000L }) { request ->
            when {
                request.path == "/auth/v1/token?grant_type=refresh_token" -> {
                    delay(20)
                    refreshCalls.incrementAndGet()
                    RawHttpResponse(200, authPayload(accessToken = "access-fresh", refreshToken = "refresh-fresh"))
                }

                request.path.startsWith("/rest/v1/events") -> {
                    if (request.bearer == "access-stale") {
                        RawHttpResponse(401, """{"message":"JWT expired"}""")
                    } else {
                        RawHttpResponse(200, """[]""")
                    }
                }

                else -> RawHttpResponse(404, """{}""")
            }
        }
        client.attachSession(
            userId = "00000000-0000-0000-0000-000000000001",
            accessToken = "access-stale",
            refreshToken = "refresh-1",
            expiresInSeconds = 3600L,
        )

        val results = listOf(
            async { client.table("events?select=id") },
            async { client.table("events?select=id") },
        ).awaitAll()

        assertEquals(2, results.size)
        assertEquals(1, refreshCalls.get())
    }

    @Test
    fun `HTTP 401 with rejected refresh clears credentials and notifies handler`() = runTest {
        var rejectedUserId: String? = null
        val client = SupabaseRestClient(clockMillis = { 1_000L }) { request ->
            when {
                request.path == "/auth/v1/token?grant_type=refresh_token" ->
                    RawHttpResponse(400, """{"error":"invalid_grant","error_description":"Invalid Refresh Token"}""")

                request.path.startsWith("/rest/v1/events") ->
                    RawHttpResponse(401, """{"message":"JWT expired"}""")

                else -> RawHttpResponse(404, """{}""")
            }
        }
        client.attachTerminalRefreshRejectionHandler { rejectedUserId = it.userId }
        client.attachSession(
            userId = "00000000-0000-0000-0000-000000000001",
            accessToken = "access-1",
            refreshToken = "refresh-revoked",
            expiresInSeconds = 3600L,
        )

        val failure = runCatching { client.table("events?select=id") }.exceptionOrNull()

        assertTrue(failure is SupabaseHttpException)
        assertEquals(401, (failure as SupabaseHttpException).status)
        assertNull(client.userIdOrNull)
        assertEquals("00000000-0000-0000-0000-000000000001", rejectedUserId)
    }

    @Test
    fun `HTTP 401 retry refuses to replay under a different signed-in account`() = runTest {
        lateinit var client: SupabaseRestClient
        val requestBearers = mutableListOf<String?>()
        client = SupabaseRestClient(clockMillis = { 1_000L }) { request ->
            requestBearers += request.bearer
            if (request.path.startsWith("/rest/v1/events") && request.bearer == "access-a") {
                client.attachSession(
                    userId = "00000000-0000-0000-0000-000000000002",
                    accessToken = "access-b",
                    refreshToken = "refresh-b",
                    expiresInSeconds = 3600L,
                )
                RawHttpResponse(401, """{"message":"JWT expired"}""")
            } else {
                RawHttpResponse(200, """[]""")
            }
        }
        client.attachSession(
            userId = "00000000-0000-0000-0000-000000000001",
            accessToken = "access-a",
            refreshToken = "refresh-a",
            expiresInSeconds = 3600L,
        )

        val failure = runCatching { client.table("events?select=id") }.exceptionOrNull()

        assertTrue(failure is IllegalStateException)
        assertEquals(listOf("access-a"), requestBearers)
    }

    @Test
    fun `allowAnonymous falls back to unauthenticated request when stale token fails 401 refresh`() = runTest {
        val bearers = mutableListOf<String?>()
        val client = SupabaseRestClient(clockMillis = { 1_000L }) { request ->
            when {
                request.path == "/auth/v1/token?grant_type=refresh_token" ->
                    RawHttpResponse(400, """{"error":"invalid_grant"}""")

                request.path.startsWith("/rest/v1/lost_found_items") -> {
                    bearers += request.bearer
                    if (request.bearer != null) {
                        RawHttpResponse(401, """{"message":"JWT expired"}""")
                    } else {
                        RawHttpResponse(200, """[]""")
                    }
                }

                else -> RawHttpResponse(404, """{}""")
            }
        }
        client.attachSession(
            userId = "00000000-0000-0000-0000-000000000001",
            accessToken = "stale-access",
            refreshToken = "revoked-refresh",
            expiresInSeconds = 3600L,
        )

        val rows = client.table("lost_found_items?select=id", allowAnonymous = true).jsonArray

        assertTrue(rows.isEmpty())
        assertEquals(listOf("stale-access", null), bearers)
    }

    @Test
    fun `lost found detail and home preview use bounded server side queries`() = runTest {
        val paths = mutableListOf<String>()
        val client = SupabaseRestClient(clockMillis = { 1_000L }) { request ->
            paths += request.path
            RawHttpResponse(200, "[]")
        }
        val repository = SupabaseLostFoundRepository(client)

        repository.getListings("00000000-0000-0000-0000-000000000001").getOrThrow()
        repository.getListings(homePreview = true).getOrThrow()

        assertEquals(
            listOf(
                "/rest/v1/lost_found_items?select=*&id=eq.00000000-0000-0000-0000-000000000001&limit=1",
                "/rest/v1/lost_found_items?select=id,title,kind,category,location,is_resolved" +
                    "&is_resolved=eq.false&order=created_at.desc&limit=$EXPECTED_HOME_PREVIEW_LIMIT",
            ),
            paths,
        )
    }
}
