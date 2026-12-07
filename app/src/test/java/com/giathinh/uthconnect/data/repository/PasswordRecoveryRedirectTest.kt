package com.giathinh.uthconnect.data.repository

import org.junit.Assert.assertEquals
import org.junit.Test

class PasswordRecoveryRedirectTest {
    @Test
    fun `uses the configured web origin and auth callback`() {
        assertEquals(
            "https://portal.example.invalid/auth/callback?next=/reset-password",
            passwordRecoveryRedirect("https://portal.example.invalid/"),
        )
    }
}
