package com.giathinh.uthconnect.data.repository

import android.content.Context
import com.giathinh.uthconnect.domain.model.RideDirection
import com.giathinh.uthconnect.domain.model.RideRole
import com.giathinh.uthconnect.domain.model.UthCampus
import com.giathinh.uthconnect.domain.usecase.rideshare.RideSearch
import com.giathinh.uthconnect.domain.usecase.rideshare.RideSearchMemory
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

class LocalRideSearchMemory @Inject constructor(@ApplicationContext context: Context) : RideSearchMemory {
    private val preferences = context.getSharedPreferences("ride_search", Context.MODE_PRIVATE)

    override fun recall(account: String): RideSearch? {
        val parts = preferences.getString(account, null)?.split('|') ?: return null
        val campus = UthCampus.entries.find { it.name == parts.getOrNull(0) }
        val direction = RideDirection.entries.find { it.name == parts.getOrNull(1) }
        val role = RideRole.entries.find { it.name == parts.getOrNull(2) }
        return if (campus != null && direction != null && role != null) {
            RideSearch(campus, direction, role)
        } else {
            null
        }
    }

    override fun remember(account: String, search: RideSearch) {
        val key = listOf(search.campus.name, search.direction.name, search.lookingFor.name).joinToString("|")
        preferences.edit().putString(account, key).apply()
    }
}
