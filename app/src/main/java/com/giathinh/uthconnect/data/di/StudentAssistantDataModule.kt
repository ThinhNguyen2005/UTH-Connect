package com.giathinh.uthconnect.data.di

import com.giathinh.uthconnect.data.repository.SupabaseStudentAssistantRepository
import com.giathinh.uthconnect.domain.repository.StudentAssistantRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class StudentAssistantDataModule {
    @Binds
    @Singleton
    abstract fun bindStudentAssistantRepository(
        implementation: SupabaseStudentAssistantRepository,
    ): StudentAssistantRepository
}
