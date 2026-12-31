package com.giathinh.uthconnect.presentation.rideshare.match

import androidx.annotation.StringRes
import com.giathinh.uthconnect.R

data class RideQuickReply(
    val code: String,
    @param:StringRes val labelRes: Int,
)

object RideQuickReplies {
    const val ON_MY_WAY = "ON_MY_WAY"
    const val MEET_AT_GATE = "MEET_AT_GATE"
    const val I_PASS_HERE = "I_PASS_HERE"
    const val HAVE_HELMET = "HAVE_HELMET"

    val all: List<RideQuickReply> = listOf(
        RideQuickReply(code = ON_MY_WAY, labelRes = R.string.rideshare_quick_on_my_way),
        RideQuickReply(code = MEET_AT_GATE, labelRes = R.string.rideshare_quick_meet_at_gate),
        RideQuickReply(code = I_PASS_HERE, labelRes = R.string.rideshare_quick_i_pass_here),
        RideQuickReply(code = HAVE_HELMET, labelRes = R.string.rideshare_quick_have_helmet),
    )

    @StringRes
    fun labelResFor(code: String): Int? = all.firstOrNull { it.code == code }?.labelRes
}
