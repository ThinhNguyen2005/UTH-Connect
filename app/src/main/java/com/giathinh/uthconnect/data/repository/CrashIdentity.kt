package com.giathinh.uthconnect.data.repository

import android.content.Context
import com.giathinh.uthconnect.BuildConfig
import com.giathinh.uthconnect.domain.analytics.AnalyticsScreen
import com.google.firebase.FirebaseApp
import com.google.firebase.analytics.FirebaseAnalytics
import com.google.firebase.crashlytics.FirebaseCrashlytics

/**
 * Coordinates Crashlytics role attribution and screen breadcrumbs.
 * All Firebase calls are guarded so JVM unit tests without an initialized [FirebaseApp] remain no-ops.
 */
internal object CrashIdentity {
    @Volatile
    private var appContext: Context? = null

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    fun set(role: String) {
        withCrashlytics { crashlytics ->
            crashlytics.setCustomKey("user_role", role)
            crashlytics.setCustomKey("app_version", BuildConfig.VERSION_NAME)
        }
    }

    fun clear() {
        // Clear identifiers persisted by prior app versions on startup and sign-out.
        withAnalytics { analytics -> analytics.setUserId(null) }
        withCrashlytics { crashlytics ->
            crashlytics.setUserId("")
            crashlytics.setCustomKey("user_role", "")
            crashlytics.setCustomKey("app_version", "")
            crashlytics.setCustomKey("current_screen", "")
            crashlytics.setCustomKey("last_event", "")
        }
    }

    fun recordScreen(screen: AnalyticsScreen) {
        withCrashlytics { crashlytics ->
            crashlytics.setCustomKey("current_screen", screen.screenName)
            crashlytics.log("screen:${screen.screenName}")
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
