package com.giathinh.uthconnect.data.di

import com.giathinh.uthconnect.data.analytics.FirebaseAnalyticsTracker
import com.giathinh.uthconnect.domain.analytics.AnalyticsTracker
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
abstract class AnalyticsDataModule {
    @Binds abstract fun bindAnalyticsTracker(implementation: FirebaseAnalyticsTracker): AnalyticsTracker
}
