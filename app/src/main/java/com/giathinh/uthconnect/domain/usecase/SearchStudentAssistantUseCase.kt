package com.giathinh.uthconnect.domain.usecase

import com.giathinh.uthconnect.domain.model.StudentAssistantRequest
import com.giathinh.uthconnect.domain.model.StudentAssistantResponse
import com.giathinh.uthconnect.domain.repository.StudentAssistantRepository
import javax.inject.Inject

class SearchStudentAssistantUseCase @Inject constructor(
    private val repository: StudentAssistantRepository,
) {
    suspend operator fun invoke(
        request: StudentAssistantRequest,
    ): Result<StudentAssistantResponse> = repository.search(request)
}
