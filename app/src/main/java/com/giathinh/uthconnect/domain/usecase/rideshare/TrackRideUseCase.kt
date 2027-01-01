package com.giathinh.uthconnect.domain.usecase.rideshare

import com.giathinh.uthconnect.domain.model.RideUpdate
import com.giathinh.uthconnect.domain.repository.RideTrackingRepository
import javax.inject.Inject

class TrackRideUseCase @Inject constructor(private val repository: RideTrackingRepository) {
    val account get() = repository.account
    suspend fun current(user: String) = repository.current(user)
    suspend fun read(user: String, id: String) = repository.read(user, id)
    suspend fun act(user: String, id: String, update: RideUpdate) = repository.act(user, id, update)
}
