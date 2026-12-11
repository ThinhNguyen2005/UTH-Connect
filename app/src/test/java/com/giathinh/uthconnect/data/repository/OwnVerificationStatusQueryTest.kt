package com.giathinh.uthconnect.data.repository

import org.junit.Assert.assertEquals
import org.junit.Test

class OwnVerificationStatusQueryTest {
    @Test
    fun `query filters verification status by current user`() {
        val uid = "11111111-2222-3333-4444-555555555555"

        assertEquals(
            "student_verification_requests?select=status&user_id=eq.$uid&order=created_at.desc&limit=1",
            ownVerificationStatusQuery(uid),
        )
    }
}
