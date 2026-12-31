package com.giathinh.uthconnect.presentation.studentassistant

import android.os.SystemClock
import javax.inject.Inject

private const val MAX_CONTEXT_AGE_MS = 5 * 60 * 1000L
private const val MAX_CONTEXT_LENGTH = 3_072
private const val CONTEXT_SEGMENT_COUNT = 4
private const val MAX_SERVER_EXPIRY = 9_007_199_254_740_991L
private val TOKEN_SEGMENT = Regex("[A-Za-z0-9_-]+")
private val EXPIRY_SEGMENT = Regex("[0-9]+")

/**
 * In-memory receipt lifetime only. The signed expiry belongs to the server's
 * clock and is authenticated and enforced there; never trust device wall time
 * or decode the opaque conversation payload.
 */
class StudentAssistantContextReceipt internal constructor(
    private val elapsedMillis: () -> Long,
) {
    @Inject
    constructor() : this(SystemClock::elapsedRealtime)

    private var receivedToken: String? = null
    private var receivedAtMillis = 0L
    private var expired = false

    internal fun receive(token: String?): String? {
        if (token == null || !structurallyValid(token)) {
            clear()
            return null
        }
        // Returning the same signed token is not a new issuance. Do not
        // refresh its local lifetime, including after it has aged out.
        if (receivedToken != token) {
            receivedToken = token
            receivedAtMillis = elapsedMillis()
            expired = false
        }
        return activeToken()
    }

    internal fun activeToken(): String? = receivedToken?.takeIf { remainingMillis() > 0L }

    internal fun remainingMillis(): Long {
        if (receivedToken == null || expired) return 0L
        val age = elapsedMillis() - receivedAtMillis
        return if (age in 0L until MAX_CONTEXT_AGE_MS) {
            MAX_CONTEXT_AGE_MS - age
        } else {
            expired = true
            0L
        }
    }

    internal fun isExpired(): Boolean = receivedToken != null && remainingMillis() == 0L

    internal fun clear() {
        receivedToken = null
        receivedAtMillis = 0L
        expired = false
    }

    private fun structurallyValid(token: String): Boolean {
        if (token.length !in 1..MAX_CONTEXT_LENGTH) return false
        val parts = token.split('.', limit = CONTEXT_SEGMENT_COUNT + 1)
        return if (parts.size == CONTEXT_SEGMENT_COUNT) {
            val (expiry, payload, signature) = parts.drop(1)
            parts.first() in setOf("v1", "v2") &&
                EXPIRY_SEGMENT.matches(expiry) &&
                (expiry.toLongOrNull() ?: 0L) in 1L..MAX_SERVER_EXPIRY &&
                TOKEN_SEGMENT.matches(payload) &&
                TOKEN_SEGMENT.matches(signature)
        } else {
            false
        }
    }
}
