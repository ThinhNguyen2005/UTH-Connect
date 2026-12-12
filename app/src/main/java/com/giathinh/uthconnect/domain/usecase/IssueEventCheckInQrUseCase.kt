package com.giathinh.uthconnect.domain.usecase

import com.giathinh.uthconnect.domain.repository.EventCheckInQr
import com.giathinh.uthconnect.domain.repository.TicketRepository
import javax.inject.Inject

class IssueEventCheckInQrUseCase @Inject constructor(
    private val tickets: TicketRepository,
) {
    suspend operator fun invoke(eventId: String): Result<EventCheckInQr> = tickets.issueEventCheckInQr(eventId)
}
