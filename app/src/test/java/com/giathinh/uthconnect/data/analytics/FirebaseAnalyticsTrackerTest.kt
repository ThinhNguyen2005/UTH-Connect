package com.giathinh.uthconnect.data.analytics

import android.app.Application
import com.giathinh.uthconnect.domain.analytics.AnalyticsEvent
import com.giathinh.uthconnect.domain.analytics.AnalyticsTracker
import com.giathinh.uthconnect.domain.model.UserRole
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
class FirebaseAnalyticsTrackerTest {
    @Test
    fun `missing Firebase app is safe for every event and role`() {
        val context = RuntimeEnvironment.getApplication()
        assertTrue(FirebaseApp.getApps(context).isEmpty())
        val tracker = FirebaseAnalyticsTracker(context)
        AnalyticsEvent.entries.forEach(tracker::track)
        UserRole.entries.forEach(tracker::setRole)
        tracker.setRole(null)
    }

    @Test
    fun `events are unique fixed snake case names`() {
        val names = AnalyticsEvent.entries.map { it.eventName }
        assertEquals(names.size, names.toSet().size)
        assertTrue(names.all { it.matches(Regex("[a-z][a-z0-9_]{0,39}")) })
    }

    @Test
    fun `public tracker interface only accepts fixed event and role types`() {
        val methods = AnalyticsTracker::class.java.declaredMethods.associateBy { it.name }
        assertEquals(listOf(AnalyticsEvent::class.java), methods.getValue("track").parameterTypes.toList())
        assertEquals(listOf(UserRole::class.java), methods.getValue("setRole").parameterTypes.toList())
    }
}
