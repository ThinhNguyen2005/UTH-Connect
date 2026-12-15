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
                // A Retry snackbar may remain open indefinitely; never wait for it in the event collector.
                feedbackJob?.cancel()
                feedbackJob = launch { showFeedback(event) }
            }
        }
    }
}
