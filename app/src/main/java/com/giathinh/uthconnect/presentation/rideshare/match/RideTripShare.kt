package com.giathinh.uthconnect.presentation.rideshare.match

/** Never embed trip details in the message. The fragment is not sent to the web host. */
object RideTripShare {
    private val capability = Regex("[a-f0-9]{64}")

    fun link(origin: String, token: String): String? = if (capability.matches(token)) {
        "${origin.trimEnd('/')}/trip#$token"
    } else {
        null
    }
}
