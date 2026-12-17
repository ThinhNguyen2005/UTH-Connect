package com.giathinh.uthconnect.data.di

import com.giathinh.uthconnect.data.repository.LocalAccountTimetableRepository
import com.giathinh.uthconnect.data.repository.SupabaseAnnouncementPublishingRepository
import com.giathinh.uthconnect.data.repository.SupabaseAnnouncementRepository
import com.giathinh.uthconnect.data.repository.SupabaseAttendanceRosterRepository
import com.giathinh.uthconnect.data.repository.SupabaseEventRepository
import com.giathinh.uthconnect.data.repository.SupabaseNotificationRepository
import com.giathinh.uthconnect.data.repository.SupabasePersonalNotificationRepository
import com.giathinh.uthconnect.data.repository.SupabaseTicketRepository
import com.giathinh.uthconnect.domain.repository.AnnouncementPublishingRepository
import com.giathinh.uthconnect.domain.repository.AnnouncementRepository
import com.giathinh.uthconnect.domain.repository.AttendanceRosterRepository
import com.giathinh.uthconnect.domain.repository.EventRepository
import com.giathinh.uthconnect.domain.repository.NotificationRepository
import com.giathinh.uthconnect.domain.repository.TicketRepository
import com.giathinh.uthconnect.domain.repository.TimetableRepository
import com.giathinh.uthconnect.domain.repository.UserNotificationRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import java.time.Clock
import java.time.ZoneId
import javax.inject.Named
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class CampusDataModule {
    @Binds
    abstract fun bindAnnouncementRepository(implementation: SupabaseAnnouncementRepository): AnnouncementRepository

    @Binds
    abstract fun bindRosterRepository(implementation: SupabaseAttendanceRosterRepository): AttendanceRosterRepository

    @Binds
    @Singleton
    abstract fun bindEventRepository(implementation: SupabaseEventRepository): EventRepository

    @Binds
    @Singleton
    abstract fun bindTicketRepository(implementation: SupabaseTicketRepository): TicketRepository

    @Binds
    @Singleton
    abstract fun bindTimetableRepository(implementation: LocalAccountTimetableRepository): TimetableRepository

    @Binds
    @Singleton
    abstract fun bindNotificationRepository(implementation: SupabaseNotificationRepository): NotificationRepository

    @Binds
    abstract fun bindAnnouncementPublishingRepository(
        implementation: SupabaseAnnouncementPublishingRepository,
    ): AnnouncementPublishingRepository

    @Binds
    @Singleton
    abstract fun bindUserNotificationRepository(
        implementation: SupabasePersonalNotificationRepository,
    ): UserNotificationRepository

    companion object {
        @Provides
        @Singleton
        @Named("timetable")
        fun provideTimetableClock(): Clock = Clock.system(ZoneId.of("Asia/Ho_Chi_Minh"))
    }
}
