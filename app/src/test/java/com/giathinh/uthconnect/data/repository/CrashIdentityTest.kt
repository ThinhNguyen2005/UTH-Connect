package com.giathinh.uthconnect.data.repository

import android.app.Application
import com.giathinh.uthconnect.core.util.AppErrorReporter
import com.google.firebase.FirebaseApp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31], manifest = Config.NONE, application = Application::class)
class CrashIdentityTest {
    @Test
    fun `sanitizeScreenName strips package names, path params, and query strings`() {
        assertEquals("unknown", sanitizeScreenName(null))
        assertEquals("unknown", sanitizeScreenName("   "))
        assertEquals(
            "LostFoundDestination",
            sanitizeScreenName("com.giathinh.uthconnect.presentation.lostfound.LostFoundDestination"),
        )
        assertEquals(
            "EventDetailDestination",
            sanitizeScreenName(
                "com.giathinh.uthconnect.presentation.eventdetail.EventDetailDestination/{eventId}?from=push",
            ),
        )
        assertEquals("events", sanitizeScreenName("events/123e4567-e89b-12d3-a456-426614174000?tab=1"))
    }

    @Test
    fun `crash and screen tracking methods are safe no-ops without initialized FirebaseApp`() {
        val context = RuntimeEnvironment.getApplication()
        assertTrue(FirebaseApp.getApps(context).isEmpty())

        AppErrorReporter.init(context)
        CrashIdentity.init(context)
        CrashIdentity.set(userId = "user-123", role = "STUDENT")
        CrashIdentity.recordScreen("com.giathinh.uthconnect.presentation.home.HomeDestination")
        CrashIdentity.recordBreadcrumb("remote_config", "activated maint=false")
        CrashIdentity.clear()
        AppErrorReporter.warn("TestTag", "warn", IllegalStateException("offline"))
        AppErrorReporter.recordUnexpected("TestTag", "error", IllegalStateException("boom"))
    }
}
