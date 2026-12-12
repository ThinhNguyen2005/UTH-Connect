package com.giathinh.uthconnect.domain.usecase

import com.giathinh.uthconnect.domain.repository.AuthRepository
import javax.inject.Inject

class VerifyEmailTokenHashUseCase @Inject constructor(
    private val auth: AuthRepository,
) {
    suspend operator fun invoke(hash: String, type: String) = auth.verifyEmailTokenHash(hash, type)
}
