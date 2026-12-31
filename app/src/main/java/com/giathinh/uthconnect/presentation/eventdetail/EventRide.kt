package com.giathinh.uthconnect.presentation.eventdetail

import com.giathinh.uthconnect.domain.model.Event
import com.giathinh.uthconnect.domain.model.EventStatus
import com.giathinh.uthconnect.domain.model.RideShareRules
import com.giathinh.uthconnect.domain.model.UthCampus
import com.giathinh.uthconnect.domain.model.effectiveStatus
import java.time.Instant

internal fun Event.rideCampus(now: Long = System.currentTimeMillis()): UthCampus? {
    val zone = RideShareRules.HO_CHI_MINH_ZONE
    val tomorrow = Instant.ofEpochMilli(now).atZone(zone).toLocalDate().plusDays(1)
    val date = Instant.ofEpochMilli(startAt).atZone(zone).toLocalDate()
    if (effectiveStatus(now) != EventStatus.PUBLISHED || startAt <= now || date > tomorrow) return null
    return when (campus.trim().uppercase()) {
        "CƠ SỞ 1", "CS1", "CS1_QUANG_TRUNG" -> UthCampus.CS1_QUANG_TRUNG
        "CƠ SỞ 2", "CS2", "CS2_THU_DUC" -> UthCampus.CS2_THU_DUC
        "CƠ SỞ 3", "CS3", "CS3_TO_KY" -> UthCampus.CS3_TO_KY
        else -> null
    }
}
