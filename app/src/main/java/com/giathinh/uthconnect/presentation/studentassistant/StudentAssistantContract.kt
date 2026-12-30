package com.giathinh.uthconnect.presentation.studentassistant

import androidx.compose.runtime.Immutable
import com.giathinh.uthconnect.domain.model.StudentAssistantFailure
import com.giathinh.uthconnect.domain.model.StudentAssistantResponse

@Immutable
data class StudentAssistantTurn(
    val question: String,
    val response: StudentAssistantResponse,
)

@Immutable
data class StudentAssistantUiState(
    val draftQuestion: String = "",
    val submittedQuestion: String? = null,
    val groqConsent: Boolean = false,
    val viettelConsent: Boolean = false,
    val aiAvailable: Boolean = true,
    val isSubmitting: Boolean = false,
    val response: StudentAssistantResponse? = null,
    val failure: StudentAssistantFailure? = null,
    val history: List<StudentAssistantTurn> = emptyList(),
    val hasActiveContext: Boolean = false,
)

sealed interface StudentAssistantAction {
    data class QuestionChanged(val question: String) : StudentAssistantAction
    data class RemoteAiEnabledChanged(val isEnabled: Boolean) : StudentAssistantAction
    data class GroqConsentChanged(val isEnabled: Boolean) : StudentAssistantAction
    data class ViettelConsentChanged(val isEnabled: Boolean) : StudentAssistantAction
    data class SelectFollowUp(val question: String, val clearContext: Boolean = false) : StudentAssistantAction
    data object DismissContext : StudentAssistantAction
    data object Submit : StudentAssistantAction
    data object Retry : StudentAssistantAction
    data object Clear : StudentAssistantAction
}
