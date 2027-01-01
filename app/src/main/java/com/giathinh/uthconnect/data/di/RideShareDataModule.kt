package com.giathinh.uthconnect.data.di

import com.giathinh.uthconnect.data.repository.LocalRideSearchMemory
import com.giathinh.uthconnect.data.repository.OsrmRideRouteEstimator
import com.giathinh.uthconnect.data.repository.SupabaseRideExtrasRepository
import com.giathinh.uthconnect.data.repository.SupabaseRideShareRepository
import com.giathinh.uthconnect.data.repository.SupabaseRideTrackingRepository
import com.giathinh.uthconnect.domain.repository.RideExtrasRepository
import com.giathinh.uthconnect.domain.repository.RideRouteEstimator
import com.giathinh.uthconnect.domain.repository.RideShareRepository
import com.giathinh.uthconnect.domain.repository.RideTrackingRepository
import com.giathinh.uthconnect.domain.usecase.rideshare.RideSearchMemory
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class RideShareDataModule {
    @Binds
    abstract fun bindRideSearchMemory(impl: LocalRideSearchMemory): RideSearchMemory

    @Binds
    abstract fun tracking(impl: SupabaseRideTrackingRepository): RideTrackingRepository

    @Binds
    abstract fun bindRideExtrasRepository(impl: SupabaseRideExtrasRepository): RideExtrasRepository

    @Binds
    @Singleton
    abstract fun bindRideShareRepository(impl: SupabaseRideShareRepository): RideShareRepository

    @Binds
    @Singleton
    abstract fun bindRideRouteEstimator(impl: OsrmRideRouteEstimator): RideRouteEstimator
}
