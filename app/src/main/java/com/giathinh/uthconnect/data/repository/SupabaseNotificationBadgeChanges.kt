package com.giathinh.uthconnect.data.repository

import android.util.Log
import com.giathinh.uthconnect.BuildConfig
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.logging.LogLevel
import io.github.jan.supabase.realtime.PostgresAction
import io.github.jan.supabase.realtime.Realtime
import io.github.jan.supabase.realtime.RealtimeChannel
import io.github.jan.supabase.realtime.channel
import io.github.jan.supabase.realtime.postgresChangeFlow
import io.github.jan.supabase.realtime.realtime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject

class SupabaseNotificationBadgeChanges @Inject constructor(private val client: SupabaseRestClient) {
    fun observe(userId: String): Flow<Unit> = channelFlow {
        if (client.userIdOrNull != userId) return@channelFlow

        val supabase = createSupabaseClient(BuildConfig.SUPABASE_URL, BuildConfig.SUPABASE_PUBLISHABLE_KEY) {
            defaultLogLevel = LogLevel.WARNING
            install(Realtime) {
                accessToken = { client.realtimeAccessToken(userId) }
            }
        }
        try {
            val channel = supabase.channel("notification-badge")
            // Use RLS on both public notices and rows owned by the signed-in user.
            for (tableName in BADGE_TABLES) {
                val inserts = channel.postgresChangeFlow<PostgresAction.Insert>("public") { table = tableName }
                launch(start = CoroutineStart.UNDISPATCHED) { inserts.collect { send(Unit) } }
            }
            for (tableName in MUTABLE_BADGE_TABLES) {
                val updates = channel.postgresChangeFlow<PostgresAction.Update>("public") { table = tableName }
                launch(start = CoroutineStart.UNDISPATCHED) { updates.collect { send(Unit) } }
            }
            launch(start = CoroutineStart.UNDISPATCHED) {
                channel.status.collect {
                    if (it == RealtimeChannel.Status.SUBSCRIBED) send(Unit)
                }
            }
            val joined = withTimeoutOrNull(SUBSCRIBE_TIMEOUT_MS) {
                channel.subscribe(blockUntilSubscribed = true)
            }
            check(joined != null) { "Notification badge subscription timed out" }
            while (true) {
                delay(TOKEN_CHECK_INTERVAL_MS)
                // Recover a channel the SDK stopped rejoining after repeated failures.
                val status = withTimeoutOrNull(SUBSCRIBE_TIMEOUT_MS) {
                    channel.status.first { it == RealtimeChannel.Status.SUBSCRIBED }
                }
                check(status != null) { "Notification badge resubscription timed out" }
                supabase.realtime.setAuth()
                // Postgres Changes does not enforce RLS on DELETE events. Recount through the RPC.
                send(Unit)
            }
        } finally {
            withContext(NonCancellable) { supabase.close() }
        }
    }.retryWhen { error, _ ->
        if (error is CancellationException) throw error
        if (client.userIdOrNull != userId) {
            false
        } else {
            Log.w(TAG, "Notification badge connection interrupted")
            delay(RECONNECT_DELAY_MS)
            true
        }
    }.catch { error ->
        if (error is CancellationException) throw error
        // The retry policy forwards non-cancellation errors only after the account has changed.
        Log.d(TAG, "Notification badge observation ended with the session")
    }.conflate()

    private companion object {
        const val TAG = "NotificationBadge"
        const val SUBSCRIBE_TIMEOUT_MS = 30_000L
        const val TOKEN_CHECK_INTERVAL_MS = 60_000L
        const val RECONNECT_DELAY_MS = 5_000L
        val MUTABLE_BADGE_TABLES = listOf("notifications", "notification_inbox")
        val BADGE_TABLES = MUTABLE_BADGE_TABLES + listOf("notification_read_states", "notification_dismissals")
    }
}
