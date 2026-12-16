package com.giathinh.uthconnect.presentation.housing

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HousingEventCollectionTest {
    @Test
    fun callDoesNotWaitForRefreshRetryAndNewFeedbackReplacesIt() = runTest {
        val events = Channel<HousingEvent>(Channel.UNLIMITED)
        val calls = mutableListOf<String>()
        val feedback = mutableListOf<HousingEvent>()
        var retryVisible = false

        backgroundScope.launch {
            events.receiveAsFlow().collectHousingEvents(onCall = { calls.add(it) }) { event ->
                feedback += event
                if (event == HousingEvent.RefreshFailed) {
                    retryVisible = true
                    try {
                        awaitCancellation()
                    } finally {
                        retryVisible = false
                    }
                }
            }
        }

        events.send(HousingEvent.RefreshFailed)
        runCurrent()
        assertTrue(retryVisible)

        events.send(HousingEvent.CallPhone("0000000000"))
        runCurrent()
        assertEquals(listOf("0000000000"), calls)
        assertTrue(retryVisible)

        events.send(HousingEvent.ReportAccepted)
        runCurrent()
        assertFalse(retryVisible)

        events.send(HousingEvent.RefreshSucceeded)
        runCurrent()
        assertEquals(
            listOf(HousingEvent.RefreshFailed, HousingEvent.ReportAccepted, HousingEvent.RefreshSucceeded),
            feedback,
        )
    }
}
