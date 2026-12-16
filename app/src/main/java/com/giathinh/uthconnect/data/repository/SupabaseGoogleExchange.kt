package com.giathinh.uthconnect.data.repository

import android.util.Log
import com.giathinh.uthconnect.BuildConfig
import kotlinx.coroutines.CancellationException
import javax.inject.Inject
import javax.inject.Singleton

/** Log tag for the Google ID-token exchange; visible with `adb logcat -s SupabaseGoogleExchange`. */
internal const val GOOGLE_EXCHANGE_LOG_TAG = "SupabaseGoogleExchange"

/**
 * Native Google sign-in (ID token flow) routed directly through [SupabaseRestClient] so exactly
 * one client owns the session and refresh-token rotation lifecycle.
 */
@Singleton
class SupabaseGoogleExchange @Inject constructor(
    private val client: SupabaseRestClient,
) {
    /**
     * @param idToken the raw Google ID token from Credential Manager.
     * @param rawNonce the unhashed nonce that produced it; Supabase hashes it itself and
     * compares the result with the token's `nonce` claim.
     */
    suspend fun exchange(idToken: String, rawNonce: String) {
        require(BuildConfig.USE_SUPABASE) { "Google sign-in requires the Supabase backend" }
        try {
            client.signInWithGoogleIdToken(idToken = idToken, rawNonce = rawNonce)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            // Exception text and stack traces may contain provider responses or sensitive claims.
            runCatching { Log.w(GOOGLE_EXCHANGE_LOG_TAG, "Google ID-token exchange rejected") }
            throw error
        }
    }
}
