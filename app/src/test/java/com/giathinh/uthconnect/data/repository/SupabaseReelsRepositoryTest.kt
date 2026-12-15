package com.giathinh.uthconnect.data.repository

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class SupabaseReelsRepositoryTest {
    private val id = "11111111-1111-1111-1111-111111111111"
    private val feed = """[
        {"id":"11111111-1111-1111-1111-111111111111","youtube_video_id":"M7lc1UVf-VE",
        "title":"Demo","author_label":"Author","created_at":"2026-11-29T00:00:00Z",
        "reels_likes":[{"user_id":"me"}]}
    ]"""

    @Test fun `feed maps own like and requests stable published order once`() = runTest {
        val fake = Gateway(feed)
        val rows = fake.repository.loadPublished().getOrThrow()
        assertEquals(1, fake.queries.size)
        assertTrue(fake.queries.single().contains("is_published=eq.true"))
        assertTrue(fake.queries.single().contains("order=sort_order.asc,created_at.desc,id.asc"))
        assertTrue(fake.queries.single().contains("reels_likes(user_id)"))
        assertTrue(rows.single().isLiked)
        assertEquals("Author", rows.single().authorName)
    }

    @Test fun `empty feed succeeds`() = runTest {
        assertTrue(Gateway("[]").repository.loadPublished().getOrThrow().isEmpty())
    }

    @Test fun `network failure is returned`() = runTest {
        val fake = Gateway(feed).apply { failure = IOException("offline") }
        assertTrue(fake.repository.loadPublished().isFailure)
    }

    @Test fun `malformed feed is returned as failure`() = runTest {
        assertTrue(Gateway("[{}]").repository.loadPublished().isFailure)
    }

    @Test fun `missing authentication makes no network requests`() = runTest {
        val fake = Gateway(feed).apply { user = null }
        assertTrue(fake.repository.loadPublished().isFailure)
        assertTrue(fake.repository.toggleLike(id).isFailure)
        assertTrue(fake.queries.isEmpty())
        assertEquals(0, fake.rpcCalls)
    }

    @Test fun `changed session rejects feed response`() = runTest {
        val fake = Gateway(feed).apply { changeSession = true }
        assertTrue(fake.repository.loadPublished().isFailure)
    }

    @Test fun `like RPC forwards caller identity and returns server result`() = runTest {
        val fake = Gateway(feed)
        val result = fake.repository.toggleLike(id).getOrThrow()
        assertEquals(true, result.isLiked)
        assertEquals(8L, result.likeCount)
        assertEquals("toggle_reel_like", fake.rpcName)
        assertEquals("me", fake.rpcOwner)
        assertEquals(id, fake.params?.get("p_reel_id")?.jsonPrimitive?.content)
    }

    @Test fun `unlike RPC returns false without local decrement`() = runTest {
        val fake = Gateway(feed).apply { rpcResult = """{"is_liked":false,"like_count":7}""" }
        val result = fake.repository.toggleLike(id).getOrThrow()
        assertFalse(result.isLiked)
        assertEquals(7L, result.likeCount)
    }

    @Test fun `uncertain RPC response is not retried by repository`() = runTest {
        val fake = Gateway(feed).apply { failure = IOException("response lost after commit") }
        assertTrue(fake.repository.toggleLike(id).isFailure)
        assertEquals(1, fake.rpcCalls)
    }

    @Test fun `invalid reel ID never reaches RPC`() = runTest {
        val fake = Gateway(feed)
        assertTrue(fake.repository.toggleLike("not-a-uuid").isFailure)
        assertEquals(0, fake.rpcCalls)
    }

    @Test fun `malformed RPC result is rejected`() = runTest {
        val fake = Gateway(feed).apply { rpcResult = "{}" }
        assertTrue(fake.repository.toggleLike(id).isFailure)
    }

    @Test fun `changed session rejects RPC response`() = runTest {
        val fake = Gateway(feed).apply { changeSession = true }
        assertTrue(fake.repository.toggleLike(id).isFailure)
    }

    @Test fun `cancellation propagates for both operations`() = runTest {
        val fake = Gateway(feed).apply { failure = CancellationException("cancelled") }
        var cancellations = 0
        try {
            fake.repository.loadPublished()
        } catch (_: CancellationException) {
            cancellations++
        }
        try {
            fake.repository.toggleLike(id)
        } catch (_: CancellationException) {
            cancellations++
        }
        assertEquals(2, cancellations)
    }

    @Test fun `warm feed cache respects ttl, session switch, and like reconciliation`() = runTest {
        val fake = Gateway(feed)
        assertEquals(null, fake.repository.peekCached())

        fake.repository.loadPublished().getOrThrow()
        assertEquals(1, fake.repository.peekCached()?.size)
        assertTrue(fake.repository.peekCached()?.single()?.isLiked == true)

        fake.rpcResult = """{"is_liked":false,"like_count":7}"""
        fake.repository.toggleLike(id).getOrThrow()
        assertFalse(fake.repository.peekCached()?.single()?.isLiked ?: true)
        assertEquals(7L, fake.repository.peekCached()?.single()?.likeCount)

        fake.nowMs += 61_000L
        assertEquals(null, fake.repository.peekCached())

        fake.repository.loadPublished().getOrThrow()
        fake.user = "another-user"
        assertEquals(null, fake.repository.peekCached())
    }
}

private class Gateway(private val feed: String) {
    var user: String? = "me"
    var nowMs: Long = 1_000_000L
    var failure: Exception? = null
    var changeSession = false
    var rpcResult = """{"is_liked":true,"like_count":8}"""
    val queries = mutableListOf<String>()
    var rpcCalls = 0
    var rpcName: String? = null
    var rpcOwner: String? = null
    var params: JsonObject? = null
    val repository = SupabaseReelsRepository(
        userId = { user },
        query = { path ->
            queries.add(path)
            response(feed)
        },
        invoke = { name, body, owner ->
            rpcCalls++
            rpcName = name
            rpcOwner = owner
            params = body
            response(rpcResult)
        },
        clockMs = { nowMs },
    )
    private fun response(value: String): JsonElement {
        failure?.let { throw it }
        if (changeSession) user = "new-user"
        return Json.parseToJsonElement(value)
    }
}
