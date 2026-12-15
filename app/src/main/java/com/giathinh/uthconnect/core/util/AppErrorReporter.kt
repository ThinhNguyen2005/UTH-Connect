package com.giathinh.uthconnect.core.util

import android.content.Context
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.crashlytics.FirebaseCrashlytics
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.serialization.SerializationException
import java.io.IOException
import java.security.GeneralSecurityException

/**
 * Logs non-fatal failures and reports unexpected exceptions to Crashlytics.
 * Checks [isFirebaseReady] and wraps SDK calls with [runCatching] so JVM tests
 * without an initialized [FirebaseApp] remain safe no-ops without throwing.
 */
object AppErrorReporter {
    @Volatile
    private var appContext: Context? = null

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    fun warn(tag: String, message: String, throwable: Throwable) {
        runCatching { Log.w(tag, message, throwable) }
        if (isFirebaseReady()) {
            runCatching { FirebaseCrashlytics.getInstance().log("W/$tag: $message") }
        }
    }

    fun recordUnexpected(tag: String, message: String, throwable: Throwable) {
        runCatching { Log.w(tag, message, throwable) }
        if (isFirebaseReady()) {
            runCatching {
                FirebaseCrashlytics.getInstance().apply {
                    log("E/$tag: $message")
                    recordException(throwable)
                }
            }
        }
    }

    private fun isFirebaseReady(): Boolean {
        val context = appContext ?: return false
        return runCatching { FirebaseApp.getApps(context).isNotEmpty() }.getOrDefault(false)
    }

    inline fun <T> runReporting(
        tag: String,
        operation: String,
        onFailure: (Throwable) -> T,
        block: () -> T,
    ): T = try {
        block()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: IOException) {
        warn(tag, "$operation failed due to I/O error", error)
        onFailure(error)
    } catch (error: SerializationException) {
        recordUnexpected(tag, "$operation failed to deserialize payload", error)
        onFailure(error)
    } catch (error: IllegalStateException) {
        recordUnexpected(tag, "$operation failed with unexpected state", error)
        onFailure(error)
    } catch (error: IllegalArgumentException) {
        recordUnexpected(tag, "$operation failed with invalid argument", error)
        onFailure(error)
    } catch (error: GeneralSecurityException) {
        recordUnexpected(tag, "$operation failed with security error", error)
        onFailure(error)
    }
}

fun CoroutineScope.launchReporting(
    tag: String,
    operation: String,
    onFailure: (Throwable) -> Unit,
    block: suspend CoroutineScope.() -> Unit,
): Job = launch {
    AppErrorReporter.runReporting(tag, operation, onFailure) { block() }
}
