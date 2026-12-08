package com.giathinh.uthconnect.presentation.schedule

import com.giathinh.uthconnect.domain.model.Course
import com.giathinh.uthconnect.domain.model.EventCategory
import java.time.LocalDate

sealed interface ScheduleAction {
    data class SelectDate(val value: LocalDate) : ScheduleAction
    data class SelectPeriod(val value: SchedulePeriod) : ScheduleAction
    data class SelectTab(val value: ScheduleTab) : ScheduleAction
    data object OpenForm : ScheduleAction
    data object CloseForm : ScheduleAction
    data object Save : ScheduleAction
    data class Title(val value: String) : ScheduleAction
    data class Date(val value: String) : ScheduleAction
    data class Time(val value: String) : ScheduleAction
    data class SelectCourse(val value: Course) : ScheduleAction
    data class Complete(val id: String) : ScheduleAction
    data class RegisterEvent(val id: String) : ScheduleAction
    data class FilterCategory(val value: EventCategory?) : ScheduleAction
    data object RetrySchedule : ScheduleAction
    data class OpenTicket(val id: String) : ScheduleAction
    data object CloseTicket : ScheduleAction
    data object JumpToToday : ScheduleAction
}
