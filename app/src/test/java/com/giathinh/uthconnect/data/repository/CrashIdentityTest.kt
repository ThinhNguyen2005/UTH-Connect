package com.giathinh.uthconnect.data.repository

import android.app.Application
import com.giathinh.uthconnect.core.util.AppErrorReporter
import com.giathinh.uthconnect.domain.analytics.AnalyticsScreen
import com.google.firebase.FirebaseApp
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
    fun `crash and screen tracking methods are safe no-ops without initialized FirebaseApp`() {
        val context = RuntimeEnvironment.getApplication()
        assertTrue(FirebaseApp.getApps(context).isEmpty())

        AppErrorReporter.init(context)
        CrashIdentity.init(context)
        CrashIdentity.set(role = "STUDENT")
        CrashIdentity.recordScreen(AnalyticsScreen.HOME)
        CrashIdentity.recordBreadcrumb("remote_config", "activated maint=false")
        CrashIdentity.clear()
        AppErrorReporter.warn("TestTag", "warn", IllegalStateException("offline"))
        AppErrorReporter.recordUnexpected("TestTag", "error", IllegalStateException("boom"))
    }
}
