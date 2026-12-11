package com.giathinh.uthconnect.presentation.incidents

import com.giathinh.uthconnect.core.designsystem.component.isDeviceHapticAllowed
import com.giathinh.uthconnect.domain.model.IncidentCategory
import com.giathinh.uthconnect.domain.model.IncidentDraft
import com.giathinh.uthconnect.domain.model.IncidentReport
import com.giathinh.uthconnect.domain.model.IncidentSeverity
import com.giathinh.uthconnect.domain.model.IncidentStatus
import com.giathinh.uthconnect.domain.model.IncidentStatusLog
import com.giathinh.uthconnect.domain.model.IncidentSummary
import com.giathinh.uthconnect.domain.repository.IncidentRepository
import com.giathinh.uthconnect.domain.usecase.CreateIncidentReportUseCase
import com.giathinh.uthconnect.testing.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class IncidentsFeedbackAndStatesTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun `initial load error enters ERROR state instead of EMPTY and retry success clears loadError`() = runTest {
        val repo = StatefulFakeIncidentRepository(loadError = IllegalStateException("network down"))
        val vm = IncidentsViewModel(repo, CreateIncidentReportUseCase(repo))
        advanceUntilIdle()

        assertEquals(IncidentListState.ERROR, vm.uiState.value.activeListState)
        assertEquals(IncidentErrorCode.LOAD_FAILED, vm.uiState.value.loadError)
        assertFalse(vm.uiState.value.hasLoadedOnce)

        repo.loadError = null
        repo.reports = listOf(sampleReport())
        vm.onAction(IncidentsAction.Refresh)
        advanceUntilIdle()

        assertEquals(IncidentListState.CONTENT, vm.uiState.value.activeListState)
        assertNull(vm.uiState.value.loadError)
        assertTrue(vm.uiState.value.hasLoadedOnce)
        assertEquals(1, vm.uiState.value.myReports.size)
    }

    @Test
    fun `refresh error preserves existing data and successful empty load enters EMPTY state`() = runTest {
        val repo = StatefulFakeIncidentRepository(reports = listOf(sampleReport()))
        val vm = IncidentsViewModel(repo, CreateIncidentReportUseCase(repo))
        advanceUntilIdle()

        assertEquals(IncidentListState.CONTENT, vm.uiState.value.activeListState)

        repo.loadError = IllegalStateException("timeout")
        vm.onAction(IncidentsAction.Refresh)
        advanceUntilIdle()

        assertEquals(IncidentListState.CONTENT, vm.uiState.value.activeListState)
        assertEquals(1, vm.uiState.value.myReports.size)
        assertEquals(IncidentErrorCode.LOAD_FAILED, vm.uiState.value.loadError)

        repo.loadError = null
        repo.reports = emptyList()
        vm.onAction(IncidentsAction.Refresh)
        advanceUntilIdle()

        assertEquals(IncidentListState.EMPTY, vm.uiState.value.activeListState)
        assertNull(vm.uiState.value.loadError)
    }

    @Test
    fun `submit, confirm, cancel, close and reopen emit one-shot feedback cleared by ConsumeFeedback`() = runTest {
        val repo = StatefulFakeIncidentRepository(
            reports = listOf(sampleReport(status = IncidentStatus.RESOLVED)),
            feed = listOf(sampleSummary()),
        )
        val vm = IncidentsViewModel(repo, CreateIncidentReportUseCase(repo))
        advanceUntilIdle()

        vm.onAction(IncidentsAction.OpenCreateSheet)
        vm.onAction(IncidentsAction.RoomCodeChanged("B204"))
        vm.onAction(IncidentsAction.TitleChanged("Hỏng khóa cửa phòng B204"))
        vm.onAction(IncidentsAction.DescriptionChanged("Khóa cửa chính phòng B204 bị kẹt không đóng được"))
        vm.onAction(IncidentsAction.SubmitReport)
        advanceUntilIdle()

        val submitEvent = vm.uiState.value.feedbackEvent
        assertNotNull(submitEvent)
        assertEquals(IncidentFeedbackKind.REPORT_SUBMITTED, submitEvent?.kind)
        assertFalse(submitEvent!!.isError)

        vm.onAction(IncidentsAction.ConsumeFeedback(submitEvent.id))
        assertNull(vm.uiState.value.feedbackEvent)

        vm.onAction(IncidentsAction.ConfirmOpenIncident("feed-1"))
        advanceUntilIdle()
        val confirmEvent = vm.uiState.value.feedbackEvent
        assertEquals(IncidentFeedbackKind.REPORT_CONFIRMED, confirmEvent?.kind)
        vm.onAction(IncidentsAction.ConsumeFeedback(confirmEvent!!.id))

        vm.onAction(IncidentsAction.CloseResolvedReport(sampleReport(status = IncidentStatus.RESOLVED)))
        advanceUntilIdle()
        val closeEvent = vm.uiState.value.feedbackEvent
        assertEquals(IncidentFeedbackKind.REPORT_CLOSED, closeEvent?.kind)
        vm.onAction(IncidentsAction.ConsumeFeedback(closeEvent!!.id))

        vm.onAction(IncidentsAction.CancelReport(sampleReport(status = IncidentStatus.SUBMITTED)))
        advanceUntilIdle()
        val cancelEvent = vm.uiState.value.feedbackEvent
        assertEquals(IncidentFeedbackKind.REPORT_CANCELLED, cancelEvent?.kind)
        vm.onAction(IncidentsAction.ConsumeFeedback(cancelEvent!!.id))

        vm.onAction(IncidentsAction.ReopenNoteChanged("Vẫn còn kẹt khóa sau sửa"))
        vm.onAction(IncidentsAction.ReopenResolvedReport(sampleReport(status = IncidentStatus.RESOLVED)))
        advanceUntilIdle()
        val reopenEvent = vm.uiState.value.feedbackEvent
        assertEquals(IncidentFeedbackKind.REPORT_REOPENED, reopenEvent?.kind)
        vm.onAction(IncidentsAction.ConsumeFeedback(reopenEvent!!.id))
    }

    @Test
    fun `retry from ERROR transitions into LOADING before settling and tabs track error independently`() = runTest {
        val repo = StatefulFakeIncidentRepository(
            myReportsError = IllegalStateException("my reports offline"),
            feed = listOf(sampleSummary()),
        )
        val vm = IncidentsViewModel(repo, CreateIncidentReportUseCase(repo))
        advanceUntilIdle()

        // Tab 1 (MY_REPORTS) is ERROR while Tab 2 (CAMPUS_FEED) loaded CONTENT independently
        assertEquals(IncidentListState.ERROR, vm.uiState.value.activeListState)
        vm.onAction(IncidentsAction.SelectTab(IncidentTab.CAMPUS_FEED))
        assertEquals(IncidentListState.CONTENT, vm.uiState.value.activeListState)
        assertNull(vm.uiState.value.loadError)

        // Switching campus filter resets feed and loads for the requested campus
        repo.feed = emptyList()
        vm.onAction(IncidentsAction.SelectCampusFilter("CS2"))
        advanceUntilIdle()
        assertEquals("CS2", repo.lastCampusFilter)
        assertEquals(IncidentListState.EMPTY, vm.uiState.value.activeListState)

        // Switch back to MY_REPORTS and verify Retry enters LOADING before settling
        vm.onAction(IncidentsAction.SelectTab(IncidentTab.MY_REPORTS))
        assertEquals(IncidentListState.ERROR, vm.uiState.value.activeListState)

        val observed = mutableListOf<IncidentListState>()
        val collectJob = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            vm.uiState.collect { observed.add(it.activeListState) }
        }
        vm.onAction(IncidentsAction.Refresh)
        advanceUntilIdle()
        collectJob.cancel()

        assertTrue(
            "Retry from ERROR must enter LOADING before settling, observed=$observed",
            IncidentListState.LOADING in observed,
        )
    }

    @Test
    fun `failed transition emits error feedback without false success`() = runTest {
        val repo = StatefulFakeIncidentRepository(
            reports = listOf(sampleReport()),
            transitionError = IllegalStateException("INCIDENT_CONFLICT"),
        )
        val vm = IncidentsViewModel(repo, CreateIncidentReportUseCase(repo))
        advanceUntilIdle()

        vm.onAction(IncidentsAction.CancelReport(sampleReport()))
        advanceUntilIdle()

        val event = vm.uiState.value.feedbackEvent
        assertNotNull(event)
        assertTrue(event!!.isError)
        assertEquals(IncidentErrorCode.CONFLICT, event.errorCode)
        assertNull(event.kind)
    }

    @Test
    fun `multi-image batch preserves error when first image fails and second succeeds`() = runTest {
        val repo = StatefulFakeIncidentRepository(
            uploadResults = ArrayDeque(
                listOf(
                    Result.failure(IllegalStateException("upload A failed")),
                    Result.success("user-1/photo-b.webp"),
                    Result.success("user-1/photo-c.webp"),
                ),
            ),
        )
        val vm = IncidentsViewModel(repo, CreateIncidentReportUseCase(repo))
        advanceUntilIdle()

        vm.onAction(IncidentsAction.OpenCreateSheet)
        vm.onAction(IncidentsAction.ImagePreparationChanged(true))
        vm.onAction(IncidentsAction.UploadCompressedImage(byteArrayOf(1)))
        vm.onAction(IncidentsAction.UploadCompressedImage(byteArrayOf(2)))
        vm.onAction(IncidentsAction.ImagePreparationChanged(false))
        advanceUntilIdle()

        // Photo B succeeded, while Photo A's error is preserved through the batch
        assertEquals(listOf("user-1/photo-b.webp"), vm.uiState.value.form.imagePaths)
        assertEquals(IncidentErrorCode.UPLOAD_FAILED, vm.uiState.value.error)

        // Starting a new selection batch clears the stale error from the previous batch
        vm.onAction(IncidentsAction.ImagePreparationChanged(true))
        vm.onAction(IncidentsAction.UploadCompressedImage(byteArrayOf(3)))
        vm.onAction(IncidentsAction.ImagePreparationChanged(false))
        advanceUntilIdle()

        assertEquals(listOf("user-1/photo-b.webp", "user-1/photo-c.webp"), vm.uiState.value.form.imagePaths)
        assertNull(vm.uiState.value.error)
    }

    @Test
    fun `haptics only allowed when both hardware vibrator and system setting are enabled`() {
        assertTrue(isDeviceHapticAllowed(hasVibrator = true, systemHapticEnabled = true))
        assertFalse(isDeviceHapticAllowed(hasVibrator = false, systemHapticEnabled = true))
        assertFalse(isDeviceHapticAllowed(hasVibrator = true, systemHapticEnabled = false))
        assertFalse(isDeviceHapticAllowed(hasVibrator = false, systemHapticEnabled = false))
    }
}

private fun sampleReport(status: IncidentStatus = IncidentStatus.SUBMITTED) = IncidentReport(
    id = "inc-1",
    code = "INC-2026-000165",
    campus = "CS1",
    roomCode = "B204",
    locationDetail = null,
    category = IncidentCategory.DOOR_LOCK,
    severity = IncidentSeverity.MEDIUM,
    title = "Hỏng khóa cửa",
    description = "Khóa cửa chính bị kẹt",
    imagePaths = emptyList(),
    isAnonymousPublic = false,
    status = status,
    createdAt = "2026-12-10T00:00:00Z",
    updatedAt = "2026-12-10T00:00:00Z",
    rowVersion = 1,
)

private fun sampleSummary() = IncidentSummary(
    id = "feed-1",
    code = "INC-2026-000165",
    campus = "CS1",
    roomCode = "B204",
    category = IncidentCategory.DOOR_LOCK,
    severity = IncidentSeverity.MEDIUM,
    title = "Hỏng khóa cửa",
    status = IncidentStatus.SUBMITTED,
    createdAt = "2026-12-10T00:00:00Z",
    confirmationCount = 1,
)

private class StatefulFakeIncidentRepository(
    var reports: List<IncidentReport> = emptyList(),
    var feed: List<IncidentSummary> = emptyList(),
    var loadError: Throwable? = null,
    var myReportsError: Throwable? = null,
    var openFeedError: Throwable? = null,
    var transitionError: Throwable? = null,
    var uploadResults: ArrayDeque<Result<String>> = ArrayDeque(),
) : IncidentRepository {
    var lastCampusFilter: String? = null

    override suspend fun uploadIncidentImage(bytes: ByteArray): Result<String> {
        val next = uploadResults.removeFirstOrNull()
        return next ?: Result.success("u/img.webp")
    }

    override suspend fun createReport(draft: IncidentDraft): Result<IncidentReport> = Result.success(sampleReport())

    override suspend fun getMyReports(): Result<List<IncidentReport>> {
        val err = myReportsError ?: loadError
        return if (err != null) Result.failure(err) else Result.success(reports)
    }

    override suspend fun getReport(id: String): Result<IncidentReport> {
        val match = reports.firstOrNull { it.id == id }
        return if (match != null) Result.success(match) else Result.failure(NoSuchElementException())
    }

    override suspend fun getOpenReports(campus: String?): Result<List<IncidentSummary>> {
        lastCampusFilter = campus
        val err = openFeedError ?: loadError
        return if (err != null) Result.failure(err) else Result.success(feed)
    }

    override suspend fun getStatusHistory(id: String): Result<List<IncidentStatusLog>> = Result.success(emptyList())

    override suspend fun confirmReport(id: String): Result<Long> = Result.success(2L)

    override suspend fun transitionReport(
        id: String,
        expectedVersion: Int,
        targetStatus: IncidentStatus,
        note: String?,
        duplicateOfId: String?,
    ): Result<Int> = transitionError?.let { Result.failure(it) } ?: Result.success(expectedVersion + 1)
}
