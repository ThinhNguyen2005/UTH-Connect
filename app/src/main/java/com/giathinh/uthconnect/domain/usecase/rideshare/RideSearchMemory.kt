package com.giathinh.uthconnect.domain.usecase.rideshare

import com.giathinh.uthconnect.domain.model.RideDirection
import com.giathinh.uthconnect.domain.model.RideRole
import com.giathinh.uthconnect.domain.model.UthCampus

/** Only coarse route choices. Never persist pickup coordinates, names or contact info. */
data class RideSearch(val campus: UthCampus, val direction: RideDirection, val lookingFor: RideRole)

interface RideSearchMemory {
    fun recall(account: String): RideSearch?
    fun remember(account: String, search: RideSearch)
}
