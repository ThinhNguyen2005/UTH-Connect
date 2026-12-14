package com.giathinh.uthconnect.domain.repository

import com.giathinh.uthconnect.domain.model.StudentAssistantRequest
import com.giathinh.uthconnect.domain.model.StudentAssistantResponse

interface StudentAssistantRepository {
    suspend fun search(request: StudentAssistantRequest): Result<StudentAssistantResponse>
}
