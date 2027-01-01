package com.giathinh.uthconnect.domain.repository

import com.giathinh.uthconnect.domain.model.CurrentRide
import com.giathinh.uthconnect.domain.model.RideLocation
import com.giathinh.uthconnect.domain.model.RideResult
import com.giathinh.uthconnect.domain.model.RideTracking
import com.giathinh.uthconnect.domain.model.RideUpdate

interface RideTrackingRepository {
    val account: String?
    suspend fun current(user: String): Result<List<CurrentRide>>
    suspend fun read(user: String, id: String): Result<RideTracking>
    suspend fun act(user: String, id: String, update: RideUpdate): Result<RideResult>
    suspend fun locate(user: String, id: String, help: Boolean, fix: RideLocation): Result<Boolean>
}
