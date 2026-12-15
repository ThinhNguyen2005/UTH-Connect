package com.giathinh.uthconnect.presentation.studentassistant

import com.giathinh.uthconnect.domain.model.StudentAssistantFailure
import com.giathinh.uthconnect.domain.model.StudentAssistantResponse

data class StudentAssistantUiState(
    val draftQuestion: String = "",
    val submittedQuestion: String? = null,
    val groqConsent: Boolean = false,
    val isSubmitting: Boolean = false,
    val response: StudentAssistantResponse? = null,
    val failure: StudentAssistantFailure? = null,
)

sealed interface StudentAssistantAction {
    data class QuestionChanged(val question: String) : StudentAssistantAction
    data class GroqConsentChanged(val isEnabled: Boolean) : StudentAssistantAction
    data object Submit : StudentAssistantAction
    data object Retry : StudentAssistantAction
    data object Clear : StudentAssistantAction
}
