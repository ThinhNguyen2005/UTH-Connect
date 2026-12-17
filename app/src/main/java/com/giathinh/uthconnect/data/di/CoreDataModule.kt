package com.giathinh.uthconnect.data.di

import com.giathinh.uthconnect.data.analytics.FirebaseAnalyticsTracker
import com.giathinh.uthconnect.data.network.ConnectivityManagerNetworkMonitor
import com.giathinh.uthconnect.data.network.NetworkMonitor
import com.giathinh.uthconnect.data.repository.PreferencesSessionRepository
import com.giathinh.uthconnect.data.repository.PreferencesSettingsRepository
import com.giathinh.uthconnect.data.repository.StaticUtilityModuleRepository
import com.giathinh.uthconnect.data.repository.SupabaseAuthRepository
import com.giathinh.uthconnect.data.repository.UnavailableTrainingPointRepository
import com.giathinh.uthconnect.data.repository.UnavailableTuitionRepository
import com.giathinh.uthconnect.domain.analytics.AnalyticsTracker
import com.giathinh.uthconnect.domain.repository.AuthRepository
import com.giathinh.uthconnect.domain.repository.SessionRepository
import com.giathinh.uthconnect.domain.repository.SettingsRepository
import com.giathinh.uthconnect.domain.repository.StudentContactRepository
import com.giathinh.uthconnect.domain.repository.TrainingPointRepository
import com.giathinh.uthconnect.domain.repository.TuitionRepository
import com.giathinh.uthconnect.domain.repository.UtilityModuleRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class CoreDataModule {
    @Binds
    abstract fun bindAnalyticsTracker(implementation: FirebaseAnalyticsTracker): AnalyticsTracker

    @Binds
    @Singleton
    abstract fun bindNetworkMonitor(networkMonitor: ConnectivityManagerNetworkMonitor): NetworkMonitor

    @Binds
    abstract fun bindSession(implementation: PreferencesSessionRepository): SessionRepository

    @Binds
    abstract fun bindAuth(implementation: SupabaseAuthRepository): AuthRepository

    @Binds
    abstract fun bindContacts(implementation: SupabaseAuthRepository): StudentContactRepository

    @Binds
    abstract fun bindUtilityModuleRepository(implementation: StaticUtilityModuleRepository): UtilityModuleRepository

    @Binds
    abstract fun bindTuitionRepository(implementation: UnavailableTuitionRepository): TuitionRepository

    @Binds
    abstract fun bindTrainingPointRepository(
        implementation: UnavailableTrainingPointRepository,
    ): TrainingPointRepository

    @Binds
    abstract fun bindSettingsRepository(implementation: PreferencesSettingsRepository): SettingsRepository
}
