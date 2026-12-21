package com.giathinh.uthconnect.presentation.auth.ui

import com.giathinh.uthconnect.presentation.auth.contract.AuthScreenStep
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AuthMotionTest {
    @Test
    fun setupAdvancesWaveAndBackReversesIt() {
        val entry = AuthScreenStep.Identifier.wavePosition()
        val password = AuthScreenStep.Password.wavePosition()
        val setup = AuthScreenStep.FirstTimeSetup.wavePosition()
        assertTrue(entry < password && password < setup)
        assertEquals(-1, authDirection(AuthScreenStep.FirstTimeSetup, AuthScreenStep.Password))
        assertEquals(1, authDirection(AuthScreenStep.Password, AuthScreenStep.FirstTimeSetup))
    }

    @Test
    fun recoveryStepsKeepTheirFadeOnlyTransition() {
        for (step in listOf(AuthScreenStep.VerifyEmail, AuthScreenStep.ResetPassword)) {
            assertEquals(0, authDirection(step, AuthScreenStep.Password))
            assertEquals(0, authDirection(AuthScreenStep.Password, step))
        }
    }
}
