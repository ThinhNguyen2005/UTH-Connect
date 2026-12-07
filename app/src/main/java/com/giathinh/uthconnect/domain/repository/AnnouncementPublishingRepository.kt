package com.giathinh.uthconnect.domain.repository

import com.giathinh.uthconnect.domain.model.AnnouncementDraft
import com.giathinh.uthconnect.domain.model.AnnouncementRecipient

interface AnnouncementPublishingRepository {
    suspend fun findRecipient(identifier: String): Result<AnnouncementRecipient?>
    suspend fun publish(draft: AnnouncementDraft, author: String): Result<Unit>
}
