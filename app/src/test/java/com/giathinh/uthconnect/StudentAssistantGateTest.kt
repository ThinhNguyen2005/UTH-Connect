package com.giathinh.uthconnect

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StudentAssistantGateTest {
    @Test
    fun releaseBuildNeverEnablesAssistant() {
        assertFalse(studentAssistantGate(isDebugBuild = false, remoteFlag = true))
    }

    @Test
    fun debugBuildStillRequiresRemoteFlag() {
        assertFalse(studentAssistantGate(isDebugBuild = true, remoteFlag = false))
        assertTrue(studentAssistantGate(isDebugBuild = true, remoteFlag = true))
    }

    @Test
    fun releaseVisibilityUsesOnlyTheProductionFlag() {
        assertFalse(
            studentAssistantVisibilityGate(
                isDebugBuild = false,
                debugRemoteFlag = true,
                productionRemoteFlag = false,
            ),
        )
        assertTrue(
            studentAssistantVisibilityGate(
                isDebugBuild = false,
                debugRemoteFlag = false,
                productionRemoteFlag = true,
            ),
        )
        assertFalse(
            studentAssistantVisibilityGate(
                isDebugBuild = true,
                debugRemoteFlag = false,
                productionRemoteFlag = true,
            ),
        )
    }
}
