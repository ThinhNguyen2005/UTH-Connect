package com.giathinh.uthconnect.data.repository

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TimedSessionCacheTest {

    @Test
    fun `returns cached value within ttl and expires at ttl boundary`() = runTest {
        var now = 1_000L
        val cache = TimedSessionCache<String, String>(
            ttlMs = 30_000L,
            clockMillis = { now },
        )

        val gen = cache.currentGeneration()
        cache.putIfCurrent("user-1", gen, "user-1", "feed", "v1")
        assertEquals("v1", cache.get("user-1", "feed"))

        now = 30_999L
        assertEquals("v1", cache.get("user-1", "feed"))

        now = 31_000L
        assertNull(cache.get("user-1", "feed"))
    }

    @Test
    fun `switching account or signing out clears cached entries`() = runTest {
        val cache = TimedSessionCache<String, String>()
        val gen = cache.currentGeneration()

        cache.putIfCurrent("user-1", gen, "user-1", "feed", "user1-data")
        assertEquals("user1-data", cache.get("user-1", "feed"))

        assertNull(cache.get("user-2", "feed"))
        assertNull(cache.get("user-1", "feed"))

        cache.putIfCurrent("user-2", cache.currentGeneration(), "user-2", "feed", "user2-data")
        assertNull(cache.get(null, "feed"))
    }

    @Test
    fun `invalidate clears cache and rejects stale in-flight writes`() = runTest {
        val cache = TimedSessionCache<String, String>()
        val staleGen = cache.currentGeneration()

        cache.putIfCurrent("user-1", staleGen, "user-1", "events", "old")
        cache.invalidate()

        cache.putIfCurrent("user-1", staleGen, "user-1", "events", "stale-inflight")
        assertNull(cache.get("user-1", "events"))

        val freshGen = cache.currentGeneration()
        cache.putIfCurrent("user-1", freshGen, "user-1", "events", "fresh")
        assertEquals("fresh", cache.get("user-1", "events"))
    }

    @Test
    fun `putIfCurrent rejects anonymous or mismatched session writes`() = runTest {
        val cache = TimedSessionCache<String, String>()
        val gen = cache.currentGeneration()

        cache.putIfCurrent(null, gen, null, "feed", "anon")
        assertNull(cache.get(null, "feed"))

        cache.putIfCurrent("user-1", gen, "user-2", "feed", "cross-account")
        assertNull(cache.get("user-2", "feed"))
    }

    @Test
    fun `evicts eldest entry when exceeding maxEntries`() = runTest {
        val cache = TimedSessionCache<String, Int>(maxEntries = 2)
        val gen = cache.currentGeneration()

        cache.putIfCurrent("user-1", gen, "user-1", "k1", 1)
        cache.putIfCurrent("user-1", gen, "user-1", "k2", 2)
        assertEquals(1, cache.get("user-1", "k1"))

        cache.putIfCurrent("user-1", gen, "user-1", "k3", 3)

        assertEquals(1, cache.get("user-1", "k1"))
        assertNull(cache.get("user-1", "k2"))
        assertEquals(3, cache.get("user-1", "k3"))
    }
}
