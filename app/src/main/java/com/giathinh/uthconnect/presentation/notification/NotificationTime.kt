package com.giathinh.uthconnect.presentation.notification

import androidx.annotation.PluralsRes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.structuralEqualityPolicy
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.giathinh.uthconnect.R
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.Instant
import kotlin.time.Duration.Companion.seconds

private const val JUST_NOW_SECONDS = 5
private const val DAYS_PER_WEEK = 7

@Composable
internal fun rememberNotificationClock(): State<Long> {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    return produceState(initialValue = System.currentTimeMillis(), lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                value = System.currentTimeMillis()
                delay(1.seconds)
            }
        }
    }
}

@Composable
internal fun NotificationTimestamp(publishedAt: Long, clock: State<Long>) {
    val age by remember(publishedAt, clock) {
        derivedStateOf(structuralEqualityPolicy()) { relativeNotificationTime(publishedAt, clock.value) }
    }
    val text = age?.let { pluralStringResource(it.resourceId, it.quantity, it.quantity) }
        ?: stringResource(R.string.notification_time_just_now)
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

internal data class RelativeNotificationTime(@PluralsRes val resourceId: Int, val quantity: Int)

internal fun relativeNotificationTime(publishedAt: Long, now: Long): RelativeNotificationTime? {
    val elapsed = Duration.between(Instant.ofEpochMilli(publishedAt), Instant.ofEpochMilli(now))
    if (elapsed.seconds < JUST_NOW_SECONDS) return null

    val (resourceId, quantity) = when {
        elapsed.toDays() >= DAYS_PER_WEEK -> R.plurals.notification_time_weeks_ago to elapsed.toDays() / DAYS_PER_WEEK
        elapsed.toDays() > 0 -> R.plurals.notification_time_days_ago to elapsed.toDays()
        elapsed.toHours() > 0 -> R.plurals.notification_time_hours_ago to elapsed.toHours()
        elapsed.toMinutes() > 0 -> R.plurals.notification_time_minutes_ago to elapsed.toMinutes()
        else -> R.plurals.notification_time_seconds_ago to elapsed.seconds
    }
    return RelativeNotificationTime(resourceId, quantity.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
}
