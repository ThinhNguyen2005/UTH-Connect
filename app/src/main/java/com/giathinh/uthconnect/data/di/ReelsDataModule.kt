package com.giathinh.uthconnect.data.di

import com.giathinh.uthconnect.data.reels.NewPipeReelStreamResolver
import com.giathinh.uthconnect.data.repository.SupabaseReelsRepository
import com.giathinh.uthconnect.domain.repository.ReelStreamResolver
import com.giathinh.uthconnect.domain.repository.ReelsRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
abstract class ReelsDataModule {
    @Binds
    abstract fun bindReelsRepository(implementation: SupabaseReelsRepository): ReelsRepository

    @Binds
    abstract fun bindReelStreamResolver(implementation: NewPipeReelStreamResolver): ReelStreamResolver
}
