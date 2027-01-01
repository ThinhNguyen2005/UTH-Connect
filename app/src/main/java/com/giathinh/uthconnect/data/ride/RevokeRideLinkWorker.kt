package com.giathinh.uthconnect.data.ride

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.giathinh.uthconnect.data.repository.SupabaseRestClient
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.util.concurrent.TimeUnit

@EntryPoint
@InstallIn(SingletonComponent::class)
interface RevokeRideLinkEntryPoint {
    fun client(): SupabaseRestClient
}

/** The work request holds a revocation id, never the guest token. */
class RevokeRideLinkWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val client = EntryPointAccessors.fromApplication(
            applicationContext,
            RevokeRideLinkEntryPoint::class.java,
        ).client()
        val user = inputData.getString("user")
        val expired = System.currentTimeMillis() >= inputData.getLong("until", 0L)
        return when {
            expired || user == null -> Result.success()

            user != client.userIdOrNull -> Result.retry()

            else -> {
                val body = buildJsonObject {
                    put("p_id", inputData.getString("id"))
                    put("p_op", "REVOKE")
                    put("p_val", inputData.getString("key"))
                }
                val result = com.giathinh.uthconnect.data.repository.suspendResult {
                    client.rpc("ride_action", body, expectedUserId = user)
                }
                if (result.isSuccess) Result.success() else Result.retry()
            }
        }
    }

    companion object {
        private const val MAX_HOURS = 3L

        suspend fun enqueue(context: Context, user: String, id: String, key: String) = withContext(Dispatchers.IO) {
            val until = System.currentTimeMillis() + TimeUnit.HOURS.toMillis(MAX_HOURS)
            val work = OneTimeWorkRequestBuilder<RevokeRideLinkWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setInputData(workDataOf("id" to id, "user" to user, "key" to key, "until" to until))
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                "stop-ride-link-$key",
                ExistingWorkPolicy.KEEP,
                work,
            ).result.get()
        }
    }
}
