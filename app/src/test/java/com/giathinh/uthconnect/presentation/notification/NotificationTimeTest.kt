package com.giathinh.uthconnect.presentation.notification

import com.giathinh.uthconnect.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Duration

class NotificationTimeTest {
    @Test
    fun `recent and future timestamps display just now`() {
        assertNull(relativeNotificationTime(publishedAt = 0, now = 4_999))
        assertNull(relativeNotificationTime(publishedAt = 1, now = 0))
    }

    @Test
    fun `display the largest elapsed unit up to weeks`() {
        assertAge(Duration.ofSeconds(5), R.plurals.notification_time_seconds_ago, 5)
        assertAge(Duration.ofSeconds(59), R.plurals.notification_time_seconds_ago, 59)
        assertAge(Duration.ofMinutes(1), R.plurals.notification_time_minutes_ago, 1)
        assertAge(Duration.ofMinutes(59), R.plurals.notification_time_minutes_ago, 59)
        assertAge(Duration.ofHours(1), R.plurals.notification_time_hours_ago, 1)
        assertAge(Duration.ofHours(23), R.plurals.notification_time_hours_ago, 23)
        assertAge(Duration.ofDays(1), R.plurals.notification_time_days_ago, 1)
        assertAge(Duration.ofDays(6), R.plurals.notification_time_days_ago, 6)
        assertAge(Duration.ofDays(7), R.plurals.notification_time_weeks_ago, 1)
        assertAge(Duration.ofDays(42), R.plurals.notification_time_weeks_ago, 6)
    }

    private fun assertAge(elapsed: Duration, resourceId: Int, quantity: Int) {
        assertEquals(
            RelativeNotificationTime(resourceId, quantity),
            relativeNotificationTime(publishedAt = 0, now = elapsed.toMillis()),
        )
    }
}
