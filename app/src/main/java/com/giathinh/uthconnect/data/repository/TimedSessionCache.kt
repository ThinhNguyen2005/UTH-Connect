package com.giathinh.uthconnect.data.repository

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.atomic.AtomicLong

/**
 * Lightweight, thread-safe, session-scoped in-memory TTL cache.
 * Clears automatically when the active account changes, signs out, or [invalidate] is called.
 */
internal class TimedSessionCache<K, V>(
    private val ttlMs: Long = DEFAULT_TTL_MS,
    private val maxEntries: Int = DEFAULT_MAX_ENTRIES,
    private val clockMillis: () -> Long = ::monotonicMillis,
) {
    private data class Entry<V>(val value: V, val cachedAtMs: Long)

    private val mutex = Mutex()
    private val generation = AtomicLong(0L)
    private var observedGeneration = 0L
    private var ownerSession: Any? = null
    private val entries = object : LinkedHashMap<K, Entry<V>>(maxEntries, LOAD_FACTOR, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<K, Entry<V>>?): Boolean = size > maxEntries
    }

    fun currentGeneration(): Long = generation.get()

    fun invalidate() {
        generation.incrementAndGet()
    }

    suspend fun get(session: Any?, key: K): V? = mutex.withLock {
        ensureStateLocked(session)
        val entry = entries[key] ?: return@withLock null
        if (clockMillis() - entry.cachedAtMs >= ttlMs) {
            entries.remove(key)
            return@withLock null
        }
        entry.value
    }

    suspend fun putIfCurrent(
        requestSession: Any?,
        requestGeneration: Long,
        currentSession: Any?,
        key: K,
        value: V,
    ) = mutex.withLock {
        ensureStateLocked(currentSession)
        val matchesSession = requestSession != null && requestSession == currentSession
        if (!matchesSession || requestGeneration != generation.get()) return@withLock
        entries[key] = Entry(value, clockMillis())
    }

    private fun ensureStateLocked(session: Any?) {
        val currentGen = generation.get()
        if (ownerSession != session || observedGeneration != currentGen) {
            ownerSession = session
            observedGeneration = currentGen
            entries.clear()
        }
    }

    companion object {
        const val DEFAULT_TTL_MS = 30_000L
        private const val DEFAULT_MAX_ENTRIES = 32
        private const val LOAD_FACTOR = 0.75f
    }
}

private const val NANOS_PER_MILLISECOND = 1_000_000L

internal fun monotonicMillis(): Long = System.nanoTime() / NANOS_PER_MILLISECOND
