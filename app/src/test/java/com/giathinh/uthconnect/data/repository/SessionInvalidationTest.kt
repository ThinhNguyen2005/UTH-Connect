package com.giathinh.uthconnect.data.repository

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionInvalidationTest {
    @Test
    fun onlyBadRequestAndUnauthorizedTerminateRefreshSessions() {
        assertTrue(isRejectedRefresh(400))
        assertTrue(isRejectedRefresh(401))
        assertFalse(isRejectedRefresh(403))
        assertFalse(isRejectedRefresh(500))
    }

    @Test
    fun rejectedAccountCannotInvalidateAReplacementSession() {
        val rejected = RejectedSupabaseSession("user-a", Any())
        val newAccount = RejectedSupabaseSession("user-b", Any())
        val reloggedAccount = RejectedSupabaseSession("user-a", Any())
        assertFalse(shouldInvalidateCurrentSession(rejected, newAccount))
        assertFalse(shouldInvalidateCurrentSession(rejected, reloggedAccount))
        assertFalse(shouldInvalidateCurrentSession(rejected, null))
        assertTrue(shouldInvalidateCurrentSession(rejected, rejected))
    }
}
