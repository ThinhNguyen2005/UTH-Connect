package com.giathinh.uthconnect.data.analytics

import android.content.Context
import android.os.Bundle
import com.giathinh.uthconnect.data.repository.CrashIdentity
import com.giathinh.uthconnect.domain.analytics.AnalyticsEvent
import com.giathinh.uthconnect.domain.analytics.AnalyticsScreen
import com.giathinh.uthconnect.domain.analytics.AnalyticsTracker
import com.giathinh.uthconnect.domain.analytics.CheckInFailureReason
import com.giathinh.uthconnect.domain.model.UserRole
import com.google.firebase.FirebaseApp
import com.google.firebase.analytics.FirebaseAnalytics
import com.google.firebase.crashlytics.FirebaseCrashlytics
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FirebaseAnalyticsTracker @Inject constructor(
    @ApplicationContext private val context: Context,
) : AnalyticsTracker {
    override fun track(event: AnalyticsEvent) {
        runCatching {
            if (FirebaseApp.getApps(context).isNotEmpty()) {
                FirebaseAnalytics.getInstance(context).logEvent(event.eventName, null)
                FirebaseCrashlytics.getInstance().apply {
                    setCustomKey("last_event", event.eventName)
                    log("event:${event.eventName}")
                }
            }
        }
    }

    override fun setRole(role: UserRole?) {
        runCatching {
            if (FirebaseApp.getApps(context).isNotEmpty()) {
                FirebaseAnalytics.getInstance(context).setUserProperty("user_role", role?.name?.lowercase(Locale.ROOT))
            }
        }
    }

    override fun trackScreen(screen: AnalyticsScreen) {
        CrashIdentity.recordScreen(screen)
        runCatching {
            if (FirebaseApp.getApps(context).isNotEmpty()) {
                FirebaseAnalytics.getInstance(context).logEvent(
                    FirebaseAnalytics.Event.SCREEN_VIEW,
                    Bundle().apply {
                        putString(FirebaseAnalytics.Param.SCREEN_NAME, screen.screenName)
                        putString(FirebaseAnalytics.Param.SCREEN_CLASS, screen.screenName)
                    },
                )
            }
        }
    }

    override fun trackCheckInFailure(reason: CheckInFailureReason) {
        runCatching {
            val eventName = AnalyticsEvent.EVENT_CHECKIN_FAILED.eventName
            if (FirebaseApp.getApps(context).isNotEmpty()) {
                FirebaseAnalytics.getInstance(context).logEvent(
                    eventName,
                    Bundle().apply { putString("checkin_reason", reason.wireValue) },
                )
                FirebaseCrashlytics.getInstance().apply {
                    setCustomKey("last_event", eventName)
                    log("event:$eventName reason:${reason.wireValue}")
                }
            }
        }
    }
}
