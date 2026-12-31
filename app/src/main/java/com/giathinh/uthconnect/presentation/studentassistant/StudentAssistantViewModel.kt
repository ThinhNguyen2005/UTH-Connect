package com.giathinh.uthconnect.presentation.studentassistant

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.giathinh.uthconnect.domain.model.LANGUAGE_TAG_ENGLISH
import com.giathinh.uthconnect.domain.model.StudentAssistantError
import com.giathinh.uthconnect.domain.model.StudentAssistantFailure
import com.giathinh.uthconnect.domain.model.StudentAssistantLocale
import com.giathinh.uthconnect.domain.model.StudentAssistantRequest
import com.giathinh.uthconnect.domain.model.StudentProfile
import com.giathinh.uthconnect.domain.repository.SessionRepository
import com.giathinh.uthconnect.domain.usecase.GetSettingsUseCase
import com.giathinh.uthconnect.domain.usecase.SearchStudentAssistantUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

private const val MAX_CONTEXT_AGE_MS = 5 * 60 * 1000L
private const val MAX_CONTEXT_LENGTH = 3_072
private const val MAX_HISTORY_TURNS = 4
internal const val MAX_QUESTION_LENGTH = 400

@HiltViewModel
class StudentAssistantViewModel @Inject constructor(
    private val searchAssistant: SearchStudentAssistantUseCase,
    private val sessions: SessionRepository,
    getSettings: GetSettingsUseCase,
    aiModeState: StudentAssistantAiModeState,
) : ViewModel() {
    private val _uiState = MutableStateFlow(StudentAssistantUiState())
    val uiState: StateFlow<StudentAssistantUiState> = _uiState.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        StudentAssistantUiState(),
    )

    private var observedProfile: StudentProfile? = null
    private var observedSession = false
    private var activeRequestId: String? = null
    private var locale = StudentAssistantLocale.Vietnamese
    private var remoteAiEnabled = true
    private var contextToken: String? = null
    private var contextExpiresAtMillis = 0L
    private var searchJob: Job? = null
    private var pendingRetry: StudentAssistantRequest? = null
    private var draftStartsNewContext = false

    init {
        viewModelScope.launch {
            sessions.session.collect { session ->
                val profile = session.profile?.takeUnless { session.isRestoring }
                if (!observedSession || session.isRestoring || profile != observedProfile) {
                    clear()
                    observedProfile = profile
                    observedSession = !session.isRestoring
                }
            }
        }
        viewModelScope.launch {
            aiModeState.enabled.collect { isEnabled ->
                remoteAiEnabled = isEnabled
                _uiState.update { it.copy(aiAvailable = isEnabled) }
            }
        }
        viewModelScope.launch {
            getSettings().collect { settings ->
                locale = if (settings.languageTag == LANGUAGE_TAG_ENGLISH) {
                    StudentAssistantLocale.English
                } else {
                    StudentAssistantLocale.Vietnamese
                }
            }
        }
    }

    fun onAction(action: StudentAssistantAction) {
        when (action) {
            is StudentAssistantAction.QuestionChanged -> _uiState.update { state ->
                state.copy(
                    draftQuestion = action.question,
                    failure = state.failure.takeUnless { it == StudentAssistantFailure.InvalidRequest },
                )
            }

            is StudentAssistantAction.RemoteAiEnabledChanged -> {
                remoteAiEnabled = action.isEnabled
                _uiState.update { it.copy(aiAvailable = action.isEnabled) }
            }

            is StudentAssistantAction.GroqConsentChanged -> _uiState.update {
                it.copy(groqConsent = action.isEnabled)
            }

            is StudentAssistantAction.ViettelConsentChanged -> _uiState.update {
                it.copy(viettelConsent = action.isEnabled)
            }

            is StudentAssistantAction.SelectFollowUp -> selectFollowUp(action)

            StudentAssistantAction.DismissContext -> if (!_uiState.value.isSubmitting) dismissActiveContext()

            StudentAssistantAction.Submit -> submit(_uiState.value.draftQuestion.trim(), clearDraft = true)

            StudentAssistantAction.Retry -> retry()

            StudentAssistantAction.Clear -> clear(preserveConsent = true)
        }
    }

    private fun selectFollowUp(action: StudentAssistantAction.SelectFollowUp) {
        if (_uiState.value.isSubmitting) return
        val session = sessions.session.value
        val profile = session.profile?.takeUnless { session.isRestoring }
        if (profile != observedProfile) {
            clear()
            return
        }
        val question = action.question.trim()
        if (profile == null || question.length !in 1..MAX_QUESTION_LENGTH) return
        draftStartsNewContext = action.clearContext
        onAction(StudentAssistantAction.QuestionChanged(question))
    }

    private fun retry() {
        val state = _uiState.value
        val request = pendingRetry
        val session = sessions.session.value
        val profile = session.profile?.takeUnless { session.isRestoring }
        if (request == null || profile == null) return
        if (state.isSubmitting || state.failure?.isRetryable != true || profile != observedProfile) return
        val groqRevoked = request.groqConsent && (!state.groqConsent || !remoteAiEnabled)
        val viettelRevoked = request.viettelConsent && (!state.viettelConsent || !remoteAiEnabled)
        if (groqRevoked || viettelRevoked) {
            pendingRetry = null
            _uiState.update {
                it.copy(
                    draftQuestion = it.draftQuestion.ifBlank { request.question },
                    failure = StudentAssistantFailure.InvalidRequest,
                )
            }
        } else {
            activeRequestId = request.requestId
            _uiState.update { it.copy(isSubmitting = true, failure = null) }
            runSearch(request, profile)
        }
    }

    private fun submit(question: String, clearDraft: Boolean) {
        if (!_uiState.value.isSubmitting) {
            val session = sessions.session.value
            val profile = session.profile?.takeUnless { session.isRestoring }
            val sessionChanged = profile != observedProfile
            when {
                sessionChanged -> clear()

                profile == null || question.length !in 1..MAX_QUESTION_LENGTH -> {
                    val failure = if (profile == null) {
                        StudentAssistantFailure.NotAuthenticated
                    } else {
                        StudentAssistantFailure.InvalidRequest
                    }
                    _uiState.update { state ->
                        val keepsConversationFailure = failure == StudentAssistantFailure.InvalidRequest &&
                            state.failure != null && state.failure != StudentAssistantFailure.InvalidRequest
                        if (keepsConversationFailure) state else state.copy(failure = failure)
                    }
                }

                else -> submitValidQuestion(question, clearDraft, profile)
            }
        }
    }

    private fun submitValidQuestion(question: String, clearDraft: Boolean, profile: StudentProfile) {
        val validContext = activeContext().takeUnless { draftStartsNewContext }
        draftStartsNewContext = false
        if (validContext == null) {
            contextToken = null
            contextExpiresAtMillis = 0L
        }
        val requestId = UUID.randomUUID().toString()
        val request = StudentAssistantRequest(
            question = question,
            locale = locale,
            requestId = requestId,
            context = validContext,
            groqConsent = remoteAiEnabled && _uiState.value.groqConsent,
            viettelConsent = remoteAiEnabled && _uiState.value.viettelConsent,
        )
        activeRequestId = requestId
        pendingRetry = request
        _uiState.update { state ->
            val archivedHistory = if (state.submittedQuestion != null && state.response != null) {
                (state.history + StudentAssistantTurn(state.submittedQuestion, state.response))
                    .takeLast(MAX_HISTORY_TURNS)
            } else {
                state.history
            }
            state.copy(
                draftQuestion = if (clearDraft) "" else state.draftQuestion,
                submittedQuestion = question,
                isSubmitting = true,
                response = null,
                failure = null,
                history = archivedHistory,
                hasActiveContext = validContext != null,
            )
        }
        runSearch(request, profile)
    }

    private fun runSearch(request: StudentAssistantRequest, profile: StudentProfile) {
        val requestId = request.requestId
        searchJob = viewModelScope.launch {
            val requestJob = currentCoroutineContext()[Job]
            try {
                if (!isCurrentRequest(requestId, profile)) return@launch
                searchAssistant(request).fold(
                    onSuccess = { response ->
                        if (!isCurrentRequest(requestId, profile)) return@fold
                        pendingRetry = null
                        contextToken = response.context?.takeIf(::isValidContext)
                        contextExpiresAtMillis = contextToken?.let(::contextExpiry) ?: 0L
                        _uiState.update {
                            it.copy(
                                isSubmitting = false,
                                response = response,
                                failure = null,
                                hasActiveContext = contextToken != null,
                            )
                        }
                    },
                    onFailure = { error ->
                        if (!isCurrentRequest(requestId, profile)) return@fold
                        _uiState.update {
                            it.copy(
                                isSubmitting = false,
                                response = null,
                                failure = (error as? StudentAssistantError)?.failure
                                    ?: StudentAssistantFailure.Unavailable,
                            )
                        }
                    },
                )
            } finally {
                if (isCurrentRequest(requestId, profile)) {
                    _uiState.update { it.copy(isSubmitting = false) }
                    activeRequestId = null
                    if (searchJob === requestJob) searchJob = null
                }
            }
        }
    }

    private fun activeContext(): String? = contextToken?.takeIf { contextExpiresAtMillis > System.currentTimeMillis() }

    private fun isCurrentRequest(requestId: String, profile: StudentProfile): Boolean {
        val session = sessions.session.value
        return activeRequestId == requestId && !session.isRestoring && session.profile == profile
    }

    private fun dismissActiveContext() {
        draftStartsNewContext = false
        contextToken = null
        contextExpiresAtMillis = 0L
        _uiState.update { it.copy(hasActiveContext = false) }
    }

    private fun clear(preserveConsent: Boolean = false) {
        draftStartsNewContext = false
        val state = _uiState.value
        pendingRetry = null
        activeRequestId = null
        searchJob?.cancel()
        searchJob = null
        contextToken = null
        contextExpiresAtMillis = 0L
        _uiState.value = StudentAssistantUiState(
            groqConsent = preserveConsent && state.groqConsent,
            viettelConsent = preserveConsent && state.viettelConsent,
            aiAvailable = remoteAiEnabled,
        )
    }
}

private fun isValidContext(token: String): Boolean {
    if (token.length > MAX_CONTEXT_LENGTH) return false
    val expiry = contextExpiry(token)
    val now = System.currentTimeMillis()
    val validVersion = token.startsWith("v1.") || token.startsWith("v2.")
    return validVersion && expiry in (now + 1)..(now + MAX_CONTEXT_AGE_MS)
}

private fun contextExpiry(token: String): Long = token.split('.', limit = 3).getOrNull(1)?.toLongOrNull() ?: 0L
