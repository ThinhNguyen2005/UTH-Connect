package com.giathinh.uthconnect.presentation.studentassistant

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Reactive bridge for the Firebase Remote Config `student_assistant_ai_enabled` flag so live
 * realtime updates reach an already-open [StudentAssistantViewModel] immediately without
 * depending on [androidx.navigation.compose.NavHost] builder lambda recomposition.
 */
@Singleton
class StudentAssistantAiModeState @Inject constructor() {
    private val _enabled = MutableStateFlow(true)
    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()

    fun update(isEnabled: Boolean) {
        _enabled.value = isEnabled
    }
}
