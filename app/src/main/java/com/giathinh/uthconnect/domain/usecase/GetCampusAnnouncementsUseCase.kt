package com.giathinh.uthconnect.domain.usecase

import com.giathinh.uthconnect.domain.model.AnnouncementCursor
import com.giathinh.uthconnect.domain.model.AnnouncementPage
import com.giathinh.uthconnect.domain.repository.AnnouncementRepository
import javax.inject.Inject

class GetCampusAnnouncementsUseCase @Inject constructor(
    private val repository: AnnouncementRepository,
) {
    suspend operator fun invoke(
        query: String,
        after: AnnouncementCursor?,
    ): Result<AnnouncementPage> = repository.campusAnnouncements(query.trim(), after)
}
