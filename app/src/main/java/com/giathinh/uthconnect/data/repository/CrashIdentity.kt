package com.giathinh.uthconnect.data.repository

import android.content.Context
import android.os.Bundle
import com.giathinh.uthconnect.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.analytics.FirebaseAnalytics
import com.google.firebase.crashlytics.FirebaseCrashlytics
import java.util.Locale

private const val MAX_SCREEN_NAME_LENGTH = 40

/**
 * Coordinates Crashlytics user attribution, breadcrumbs, and Analytics user/screen context.
 * All Firebase calls are guarded so JVM unit tests without an initialized [FirebaseApp] remain no-ops.
 */
internal object CrashIdentity {
    @Volatile
    private var appContext: Context? = null

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    fun set(
        userId: String,
        role: String,
        studentId: String = "",
    ) {
        withCrashlytics { crashlytics ->
            crashlytics.setUserId(userId)
            crashlytics.setCustomKey("user_role", role)
            crashlytics.setCustomKey("student_id", studentId)
            crashlytics.setCustomKey("app_version", BuildConfig.VERSION_NAME)
        }
        withAnalytics { analytics ->
            analytics.setUserId(userId.ifBlank { null })
            analytics.setUserProperty("user_role", role.ifBlank { null }?.lowercase(Locale.ROOT))
        }
    }

    fun clear() {
        set(userId = "", role = "", studentId = "")
        withCrashlytics { crashlytics ->
            crashlytics.setCustomKey("current_screen", "")
            crashlytics.setCustomKey("last_event", "")
        }
    }

    fun recordScreen(rawRoute: String?) {
        val screen = sanitizeScreenName(rawRoute)
        withCrashlytics { crashlytics ->
            crashlytics.setCustomKey("current_screen", screen)
            crashlytics.log("screen:$screen")
        }
        withAnalytics { analytics ->
            analytics.logEvent(
                FirebaseAnalytics.Event.SCREEN_VIEW,
                Bundle().apply {
                    putString(FirebaseAnalytics.Param.SCREEN_NAME, screen)
                },
            )
        }
    }

    fun recordBreadcrumb(category: String, message: String) {
        withCrashlytics { crashlytics ->
            crashlytics.log("[$category] $message")
        }
    }

    private fun isFirebaseReady(): Boolean {
        val context = appContext ?: return false
        return runCatching { FirebaseApp.getApps(context).isNotEmpty() }.getOrDefault(false)
    }

    private inline fun withCrashlytics(block: (FirebaseCrashlytics) -> Unit) {
        if (!isFirebaseReady()) return
        runCatching { block(FirebaseCrashlytics.getInstance()) }
    }

    private inline fun withAnalytics(block: (FirebaseAnalytics) -> Unit) {
        val context = appContext ?: return
        if (!isFirebaseReady()) return
        runCatching { block(FirebaseAnalytics.getInstance(context)) }
    }
}

internal fun sanitizeScreenName(rawRoute: String?): String {
    if (rawRoute.isNullOrBlank()) return "unknown"
    val routeHead = rawRoute.substringBefore('?').substringBefore('/')
    val simpleName = routeHead.substringAfterLast('.').ifBlank { "unknown" }
    val cleaned = simpleName.replace(Regex("[^A-Za-z0-9_.]"), "_")
        .take(MAX_SCREEN_NAME_LENGTH)
    return cleaned.ifBlank { "unknown" }
}
