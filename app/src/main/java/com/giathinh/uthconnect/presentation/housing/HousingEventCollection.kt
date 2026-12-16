package com.giathinh.uthconnect.presentation.housing

import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

internal suspend fun Flow<HousingEvent>.collectHousingEvents(
    onCall: (String) -> Unit,
    showFeedback: suspend (HousingEvent) -> Unit,
): Unit = coroutineScope {
    var feedbackJob: Job? = null
    collect { event ->
        when (event) {
            is HousingEvent.CallPhone -> onCall(event.phoneNumber)

            else -> {
                // Never block subsequent call or report feedback while a Retry snackbar is open.
                feedbackJob?.cancel()
                feedbackJob = launch { showFeedback(event) }
            }
        }
    }
}
