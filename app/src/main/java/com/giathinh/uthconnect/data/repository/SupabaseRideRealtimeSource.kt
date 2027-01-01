package com.giathinh.uthconnect.data.repository

import android.util.Log
import com.giathinh.uthconnect.BuildConfig
import com.giathinh.uthconnect.domain.model.RideMatchEvent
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
import kotlinx.coroutines.channels.ProducerScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.SerializationException
import java.time.format.DateTimeParseException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SupabaseRideRealtimeSource @Inject constructor(
    private val client: SupabaseRestClient,
) {
    fun observeMatchEvents(matchId: String): Flow<RideMatchEvent> {
        val userId = client.userIdOrNull ?: return emptyFlow()
        val normalizedMatchId = uuid(matchId)
        return observeForUser(normalizedMatchId, userId)
    }

    fun inboxChanges(userId: String): Flow<Unit> = observeForUser(null, userId).map { Unit }

    private fun observeForUser(normalizedMatchId: String?, userId: String): Flow<RideMatchEvent> = channelFlow {
        if (client.userIdOrNull != userId) return@channelFlow

        val supabase = createSupabaseClient(BuildConfig.SUPABASE_URL, BuildConfig.SUPABASE_PUBLISHABLE_KEY) {
            defaultLogLevel = LogLevel.WARNING
            install(Realtime) {
                accessToken = { client.realtimeAccessToken(userId) }
            }
        }
        try {
            val channel = supabase.channel("ride-match-${normalizedMatchId ?: "inbox"}")
            if (normalizedMatchId == null) {
                observeInbox(channel)
            } else {
                observeMatchChanges(channel, normalizedMatchId)
            }
            launch(start = CoroutineStart.UNDISPATCHED) {
                channel.status.collect { status ->
                    if (status == RealtimeChannel.Status.SUBSCRIBED) {
                        send(RideMatchEvent.Reconnected)
                    }
                }
            }
            val joined = withTimeoutOrNull(SUBSCRIBE_TIMEOUT_MS) {
                channel.subscribe(blockUntilSubscribed = true)
            }
            check(joined != null) { "Ride match subscription timed out" }
            while (true) {
                delay(TOKEN_CHECK_INTERVAL_MS)
                val status = withTimeoutOrNull(SUBSCRIBE_TIMEOUT_MS) {
                    channel.status.first { it == RealtimeChannel.Status.SUBSCRIBED }
                }
                check(status != null) { "Ride match resubscription timed out" }
                supabase.realtime.setAuth()
                send(RideMatchEvent.Reconnected)
            }
        } finally {
            withContext(NonCancellable) { supabase.close() }
        }
    }.retryWhen { error, _ ->
        if (error is CancellationException) throw error
        if (client.userIdOrNull != userId) {
            false
        } else {
            runCatching { Log.w(TAG, "Ride match realtime interrupted") }
            delay(RECONNECT_DELAY_MS)
            true
        }
    }.catch { error ->
        if (error is CancellationException) throw error
        runCatching { Log.d(TAG, "Ride match observation ended") }
    }

    // RLS limits these changes to participants. Reload via list_my_ride_matches for name and role.
    private fun ProducerScope<RideMatchEvent>.observeInbox(channel: RealtimeChannel) {
        val inserts = channel.postgresChangeFlow<PostgresAction.Insert>("public") { table = RIDE_MATCHES_TABLE }
        val updates = channel.postgresChangeFlow<PostgresAction.Update>("public") { table = RIDE_MATCHES_TABLE }
        launch(start = CoroutineStart.UNDISPATCHED) {
            inserts.collect { send(RideMatchEvent.Reconnected) }
        }
        launch(start = CoroutineStart.UNDISPATCHED) {
            updates.collect { send(RideMatchEvent.Reconnected) }
        }
    }

    private fun ProducerScope<RideMatchEvent>.observeMatchChanges(
        channel: RealtimeChannel,
        matchId: String,
    ) {
        val messageInserts = channel.postgresChangeFlow<PostgresAction.Insert>("public") {
            table = RIDE_MESSAGES_TABLE
            filter = "match_id=eq.$matchId"
        }
        launch(start = CoroutineStart.UNDISPATCHED) {
            messageInserts.collect { change ->
                parseMessageSafely(change)?.let { send(RideMatchEvent.MessageInserted(it)) }
            }
        }
        val matchUpdates = channel.postgresChangeFlow<PostgresAction.Update>("public") {
            table = RIDE_MATCHES_TABLE
            filter = "id=eq.$matchId"
        }
        launch(start = CoroutineStart.UNDISPATCHED) {
            matchUpdates.collect { change ->
                parseMatchSafely(change)?.let { send(RideMatchEvent.MatchUpdated(it)) }
            }
        }
    }

    private fun parseMessageSafely(change: PostgresAction.Insert) = try {
        change.record.toRideMessage()
    } catch (error: IllegalArgumentException) {
        runCatching { Log.w(TAG, "Skipped invalid ride message event: ${error.message}") }
        null
    } catch (error: SerializationException) {
        runCatching { Log.w(TAG, "Skipped malformed ride message event: ${error.message}") }
        null
    } catch (error: DateTimeParseException) {
        runCatching { Log.w(TAG, "Skipped ride message with invalid timestamp: ${error.message}") }
        null
    }

    private fun parseMatchSafely(change: PostgresAction.Update) = try {
        change.record.toRideMatchSummary()
    } catch (error: IllegalArgumentException) {
        runCatching { Log.w(TAG, "Skipped invalid ride match update: ${error.message}") }
        null
    } catch (error: SerializationException) {
        runCatching { Log.w(TAG, "Skipped malformed ride match update: ${error.message}") }
        null
    } catch (error: DateTimeParseException) {
        runCatching { Log.w(TAG, "Skipped ride match update with invalid timestamp: ${error.message}") }
        null
    }

    private companion object {
        const val TAG = "RideRealtime"
        const val RIDE_MESSAGES_TABLE = "ride_messages"
        const val RIDE_MATCHES_TABLE = "ride_matches"
        const val SUBSCRIBE_TIMEOUT_MS = 30_000L
        const val TOKEN_CHECK_INTERVAL_MS = 60_000L
        const val RECONNECT_DELAY_MS = 5_000L
    }
}
