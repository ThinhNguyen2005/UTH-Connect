package com.giathinh.uthconnect.data.di

import com.giathinh.uthconnect.data.reels.NewPipeReelStreamResolver
import com.giathinh.uthconnect.data.repository.DataStoreHousingDraftStore
import com.giathinh.uthconnect.data.repository.DataStoreHousingImageCleanupStore
import com.giathinh.uthconnect.data.repository.SupabaseBookListingRepository
import com.giathinh.uthconnect.data.repository.SupabaseHousingRepository
import com.giathinh.uthconnect.data.repository.SupabaseIncidentRepository
import com.giathinh.uthconnect.data.repository.SupabaseLostFoundRepository
import com.giathinh.uthconnect.data.repository.SupabaseReelsRepository
import com.giathinh.uthconnect.data.repository.SupabaseStudentAssistantRepository
import com.giathinh.uthconnect.domain.repository.BookListingRepository
import com.giathinh.uthconnect.domain.repository.HousingDraftStore
import com.giathinh.uthconnect.domain.repository.HousingImageCleanupStore
import com.giathinh.uthconnect.domain.repository.HousingRepository
import com.giathinh.uthconnect.domain.repository.IncidentRepository
import com.giathinh.uthconnect.domain.repository.LostFoundRepository
import com.giathinh.uthconnect.domain.repository.ReelStreamResolver
import com.giathinh.uthconnect.domain.repository.ReelsRepository
import com.giathinh.uthconnect.domain.repository.StudentAssistantRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class MarketplaceDataModule {
    @Binds
    @Singleton
    abstract fun bindBookListingRepository(impl: SupabaseBookListingRepository): BookListingRepository

    @Binds
    @Singleton
    abstract fun bindHousingRepository(impl: SupabaseHousingRepository): HousingRepository

    @Binds
    @Singleton
    abstract fun bindHousingDraftStore(impl: DataStoreHousingDraftStore): HousingDraftStore

    @Binds
    @Singleton
    abstract fun bindHousingImageCleanupStore(impl: DataStoreHousingImageCleanupStore): HousingImageCleanupStore

    @Binds
    @Singleton
    abstract fun bindIncidentRepository(impl: SupabaseIncidentRepository): IncidentRepository

    @Binds
    @Singleton
    abstract fun bindLostFoundRepository(impl: SupabaseLostFoundRepository): LostFoundRepository

    @Binds
    abstract fun bindReelsRepository(implementation: SupabaseReelsRepository): ReelsRepository

    @Binds
    abstract fun bindReelStreamResolver(implementation: NewPipeReelStreamResolver): ReelStreamResolver

    @Binds
    @Singleton
    abstract fun bindStudentAssistantRepository(
        implementation: SupabaseStudentAssistantRepository,
    ): StudentAssistantRepository
}
