package com.giathinh.uthconnect.domain.usecase

import com.giathinh.uthconnect.domain.repository.TicketQrCheckIn
import com.giathinh.uthconnect.domain.repository.TicketRepository
import javax.inject.Inject

class SelfCheckInEventQrUseCase @Inject constructor(
    private val tickets: TicketRepository,
) {
    suspend operator fun invoke(token: String): Result<TicketQrCheckIn> = tickets.selfCheckInEventQr(token)
}
