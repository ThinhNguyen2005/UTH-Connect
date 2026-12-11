package com.giathinh.uthconnect.core.util

import android.util.Log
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
 * Guarded with [runCatching] so pure JVM unit tests do not fail on unmocked Android/Firebase APIs.
 */
object AppErrorReporter {
    fun warn(tag: String, message: String, throwable: Throwable) {
        runCatching { Log.w(tag, message, throwable) }
        runCatching { FirebaseCrashlytics.getInstance().log("W/$tag: $message") }
    }

    fun recordUnexpected(tag: String, message: String, throwable: Throwable) {
        runCatching { Log.w(tag, message, throwable) }
        runCatching {
            FirebaseCrashlytics.getInstance().apply {
                log("E/$tag: $message")
                recordException(throwable)
            }
        }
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
