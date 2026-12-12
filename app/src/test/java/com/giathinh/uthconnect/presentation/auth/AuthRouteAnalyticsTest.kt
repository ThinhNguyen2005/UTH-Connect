package com.giathinh.uthconnect.presentation.auth

import com.giathinh.uthconnect.domain.analytics.AnalyticsScreen
import com.giathinh.uthconnect.presentation.auth.contract.AuthScreenStep
import com.giathinh.uthconnect.presentation.auth.contract.AuthUiState
import com.giathinh.uthconnect.presentation.auth.contract.PendingStudentVerificationNotice
import org.junit.Assert.assertEquals
import org.junit.Test

class AuthRouteAnalyticsTest {

    @Test
    fun `visible auth step maps to stable analytics screen`() {
        val expected = mapOf(
            AuthScreenStep.Identifier to AnalyticsScreen.AUTH_IDENTIFIER,
            AuthScreenStep.Password to AnalyticsScreen.AUTH_PASSWORD,
            AuthScreenStep.FirstTimeSetup to AnalyticsScreen.AUTH_FIRST_TIME_SETUP,
            AuthScreenStep.ResetPassword to AnalyticsScreen.AUTH_RESET_PASSWORD,
            AuthScreenStep.VerifyEmail to AnalyticsScreen.AUTH_VERIFY_EMAIL,
        )

        expected.forEach { (step, screen) ->
            assertEquals(screen, AuthUiState(isRestoring = false, screenStep = step).visibleAnalyticsScreen())
        }
    }

    @Test
    fun `restoration and pending verification map to their visible auth screens`() {
        val restoring = AuthUiState(isRestoring = true).visibleAnalyticsScreen()
        val pending = AuthUiState(
            isRestoring = false,
            pendingStudentVerification = PendingStudentVerificationNotice(email = "x", displayName = "Student"),
        ).visibleAnalyticsScreen()

        assertEquals(AnalyticsScreen.AUTH_RESTORING, restoring)
        assertEquals(AnalyticsScreen.AUTH_PENDING_VERIFICATION, pending)
    }
}
