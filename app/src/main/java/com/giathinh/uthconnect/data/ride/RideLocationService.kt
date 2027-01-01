package com.giathinh.uthconnect.data.ride

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.IBinder
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.data.repository.SupabaseRestClient
import com.giathinh.uthconnect.domain.model.GeoPoint
import com.giathinh.uthconnect.domain.model.RideLocation
import com.giathinh.uthconnect.domain.model.RideOperation
import com.giathinh.uthconnect.domain.model.RideUpdate
import com.giathinh.uthconnect.domain.repository.RideTrackingRepository
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import javax.inject.Inject

private const val CHANNEL = "ride_location"
private const val NOTIFICATION = 7042
private const val INTERVAL = 12_000L
private const val INCIDENT_SECONDS = 900L
private const val TRIP_SECONDS = 10_800L
private const val ALL = "stop_all"

private data class Audience(val id: String, val help: Boolean)

@AndroidEntryPoint
class RideLocationService :
    Service(),
    LocationListener {
    @Inject lateinit var repository: RideTrackingRepository

    @Inject lateinit var client: SupabaseRestClient

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val jobs = mutableMapOf<Audience, Job>()
    private val manager by lazy { getSystemService(LocationManager::class.java) }
    private var latest: RideLocation? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val owner = repository.account
        scope.launch {
            client.userIds.collect { if (it == null || it != owner) stopSelf() }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val audience = Audience(intent?.getStringExtra("id").orEmpty(), intent?.getBooleanExtra("help", false) == true)
        val user = repository.account
        when {
            user == null -> stopSelf()

            intent?.action == ALL -> stopAll(user)

            intent?.action == "stop" -> remove(audience)

            intent?.getStringExtra("user") == user && audience.id.isNotBlank() ->
                begin(user, audience, intent.getBooleanExtra("once", false))

            else -> stopSelf()
        }
        return START_NOT_STICKY
    }

    @SuppressLint("MissingPermission")
    private fun begin(user: String, key: Audience, once: Boolean) {
        try {
            startForeground(NOTIFICATION, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
            if (jobs.isEmpty()) {
                listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
                    .filter { manager.isProviderEnabled(it) }
                    .forEach { manager.requestLocationUpdates(it, INTERVAL, 0f, this) }
            }
            jobs.remove(key)?.cancel()
            jobs[key] = scope.launch { sendUpdates(user, key, once) }
        } catch (ignored: SecurityException) {
            stopAll(user)
        }
    }

    private suspend fun sendUpdates(user: String, key: Audience, once: Boolean) {
        val start = Instant.now()
        val limit = start.plusSeconds(if (key.help) INCIDENT_SECONDS else TRIP_SECONDS)
        var sent: Instant? = null
        while (Instant.now().isBefore(limit) && user == repository.account) {
            delay(INTERVAL)
            val fix = latest?.takeIf { it.at >= start && it.at != sent && it.visibleAt(Instant.now()) }
            val keepSharing = if (fix == null) {
                stillActive(user, key)
            } else {
                val delivered = repository.locate(user, key.id, key.help, fix).getOrNull()
                if (delivered == true) sent = fix.at
                delivered == null || (delivered && !once)
            }
            if (!keepSharing) break
        }
        remove(key)
    }

    private suspend fun stillActive(user: String, key: Audience): Boolean {
        val state = repository.read(user, key.id).getOrNull() ?: return true
        return if (key.help) state.sharing else state.gps && state.phase.active
    }

    private fun remove(key: Audience) {
        jobs.remove(key)?.cancel()
        if (jobs.isEmpty()) stopSelf()
    }

    private fun stopAll(user: String) {
        manager.removeUpdates(this)
        val targets = jobs.keys.toList()
        jobs.values.forEach { it.cancel() }
        jobs.clear()
        latest = null
        scope.launch {
            targets.forEach {
                val action = if (it.help) RideOperation.STOP_HELP else RideOperation.STOP_GPS
                repository.act(user, it.id, RideUpdate(action))
            }
            if (jobs.isEmpty()) stopSelf()
        }
    }

    override fun onLocationChanged(location: Location) {
        latest = RideLocation(GeoPoint(location.latitude, location.longitude), Instant.ofEpochMilli(location.time))
    }

    override fun onDestroy() {
        manager.removeUpdates(this)
        scope.cancel()
        super.onDestroy()
    }
}

private fun RideLocationService.notification(): Notification {
    val title = getString(R.string.rt_service)
    getSystemService(NotificationManager::class.java)
        .createNotificationChannel(NotificationChannel(CHANNEL, title, NotificationManager.IMPORTANCE_LOW))
    val stop = PendingIntent.getService(
        this,
        0,
        Intent(this, RideLocationService::class.java).setAction(ALL),
        PendingIntent.FLAG_IMMUTABLE,
    )
    return Notification.Builder(this, CHANNEL)
        .setSmallIcon(R.drawable.ic_ride_location)
        .setContentTitle(title)
        .setVisibility(Notification.VISIBILITY_PRIVATE)
        .setOngoing(true)
        .addAction(Notification.Action.Builder(null, getString(R.string.rt_stop_all), stop).build())
        .build()
}
