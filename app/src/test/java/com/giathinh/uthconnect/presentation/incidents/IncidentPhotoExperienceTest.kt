package com.giathinh.uthconnect.presentation.incidents

import com.giathinh.uthconnect.data.repository.SupabaseHttpException
import com.giathinh.uthconnect.data.repository.isMissingIncidentImagesRpc
import com.giathinh.uthconnect.domain.model.IncidentCategory
import com.giathinh.uthconnect.domain.model.IncidentDraft
import com.giathinh.uthconnect.domain.model.IncidentReport
import com.giathinh.uthconnect.domain.model.IncidentSeverity
import com.giathinh.uthconnect.domain.model.IncidentStatus
import com.giathinh.uthconnect.domain.model.IncidentStatusLog
import com.giathinh.uthconnect.domain.model.IncidentSummary
import com.giathinh.uthconnect.domain.repository.IncidentRepository
import com.giathinh.uthconnect.domain.usecase.CreateIncidentReportUseCase
import com.giathinh.uthconnect.domain.validation.IncidentFieldError
import com.giathinh.uthconnect.testing.MainDispatcherRule
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class IncidentPhotoExperienceTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun `buildSafeIncidentImageUrl allows valid bucket object keys`() {
        val url = buildSafeIncidentImageUrl(
            baseUrl = "https://example.supabase.co/",
            path = "85990ede-98ce-42ef-bbfe-00d4e13e3240/f42dacae-cdaa-4045-beaa-13429043e7fe.webp",
        )
        assertEquals(
            "https://example.supabase.co/storage/v1/object/public/media_uploads/" +
                "85990ede-98ce-42ef-bbfe-00d4e13e3240/f42dacae-cdaa-4045-beaa-13429043e7fe.webp",
            url,
        )
    }

    @Test
    fun `buildSafeIncidentImageUrl rejects traversal schemes and malformed paths`() {
        val base = "https://example.supabase.co"
        val badPaths = listOf(
            "",
            "../secret.webp",
            "user/../other.webp",
            "user//photo.webp",
            "/user/photo.webp",
            "user/photo.webp/",
            "user/sub/photo.webp",
            "https://evil.test/photo.webp",
            "user\\photo.webp",
            "user/photo with spaces.webp",
            "user/photo.svg",
        )
        badPaths.forEach { bad ->
            assertNull("Expected null for '$bad'", buildSafeIncidentImageUrl(base, bad))
        }
    }

    @Test
    fun `isMissingIncidentImagesRpc detects 404 and PGRST202 only`() {
        assertTrue(isMissingIncidentImagesRpc(SupabaseHttpException(404, "Not found")))
        assertTrue(isMissingIncidentImagesRpc(SupabaseHttpException(400, "Could not find function", "PGRST202")))
        assertTrue(isMissingIncidentImagesRpc(SupabaseHttpException(400, "PGRST202: missing rpc")))
        assertFalse(isMissingIncidentImagesRpc(SupabaseHttpException(500, "Internal Server Error")))
        assertFalse(isMissingIncidentImagesRpc(SupabaseHttpException(401, "Unauthorized")))
    }

    @Test
    fun `hasFieldErrors includes campusError`() {
        val form = IncidentFormState(campusError = IncidentFieldError.CAMPUS_REQUIRED)
        assertTrue(form.hasFieldErrors)
    }

    @Test
    fun `submitReport and dismiss are blocked while image preparation is active`() = runTest {
        val repo = QueueFakeIncidentRepository()
        val vm = IncidentsViewModel(repo, CreateIncidentReportUseCase(repo))
        advanceUntilIdle()

        vm.onAction(IncidentsAction.OpenCreateSheet)
        vm.onAction(IncidentsAction.RoomCodeChanged("B204"))
        vm.onAction(IncidentsAction.TitleChanged("Hỏng bản lề cửa chính"))
        vm.onAction(IncidentsAction.DescriptionChanged("Bản lề cửa bị xệ không khép kín được"))
        vm.onAction(IncidentsAction.ImagePreparationChanged(true))

        vm.onAction(IncidentsAction.SubmitReport)
        vm.onAction(IncidentsAction.DismissCreateSheet)
        advanceUntilIdle()

        assertTrue(vm.uiState.value.showCreateSheet)
        assertEquals(0, repo.createCalls)

        vm.onAction(IncidentsAction.ImagePreparationChanged(false))
        vm.onAction(IncidentsAction.SubmitReport)
        advanceUntilIdle()

        assertFalse(vm.uiState.value.showCreateSheet)
        assertEquals(1, repo.createCalls)
    }

    @Test
    fun `upload queue processes multiple images sequentially and tracks pendingUploadCount`() = runTest {
        val firstGate = CompletableDeferred<String>()
        val secondGate = CompletableDeferred<String>()
        val repo = QueueFakeIncidentRepository(uploadGates = ArrayDeque(listOf(firstGate, secondGate)))
        val vm = IncidentsViewModel(repo, CreateIncidentReportUseCase(repo))
        advanceUntilIdle()

        vm.onAction(IncidentsAction.OpenCreateSheet)
        vm.onAction(IncidentsAction.UploadCompressedImage(byteArrayOf(1, 2, 3)))
        vm.onAction(IncidentsAction.UploadCompressedImage(byteArrayOf(4, 5, 6)))

        // Submit must be blocked while uploads are in flight / queued.
        vm.onAction(IncidentsAction.RoomCodeChanged("A305"))
        vm.onAction(IncidentsAction.TitleChanged("Máy lạnh chảy nước"))
        vm.onAction(IncidentsAction.DescriptionChanged("Máy lạnh số 2 chảy nước xuống bàn học"))
        vm.onAction(IncidentsAction.SubmitReport)
        assertEquals(0, repo.createCalls)

        firstGate.complete("user-1/img-1.webp")
        secondGate.complete("user-1/img-2.webp")
        advanceUntilIdle()

        val form = vm.uiState.value.form
        assertFalse(form.isUploadingImage)
        assertEquals(0, form.pendingUploadCount)
        assertEquals(listOf("user-1/img-1.webp", "user-1/img-2.webp"), form.imagePaths)
    }
}

private class QueueFakeIncidentRepository(
    private val uploadGates: ArrayDeque<CompletableDeferred<String>> = ArrayDeque(),
) : IncidentRepository {
    var createCalls: Int = 0

    override suspend fun uploadIncidentImage(bytes: ByteArray): Result<String> {
        val gate = uploadGates.removeFirstOrNull()
        return if (gate != null) {
            Result.success(gate.await())
        } else {
            Result.success("user-1/default.webp")
        }
    }

    override suspend fun createReport(draft: IncidentDraft): Result<IncidentReport> {
        createCalls += 1
        return Result.success(
            IncidentReport(
                id = "inc-$createCalls",
                code = "INC-2026-000010",
                campus = draft.campus,
                roomCode = draft.roomCode,
                locationDetail = draft.locationDetail,
                category = draft.category,
                severity = draft.severity,
                title = draft.title,
                description = draft.description,
                imagePaths = draft.imagePaths,
                isAnonymousPublic = draft.isAnonymousPublic,
                status = IncidentStatus.SUBMITTED,
                createdAt = "2026-12-10T00:00:00Z",
                updatedAt = "2026-12-10T00:00:00Z",
                rowVersion = 1,
            ),
        )
    }

    override suspend fun getMyReports(): Result<List<IncidentReport>> = Result.success(emptyList())
    override suspend fun getReport(id: String): Result<IncidentReport> = Result.failure(NoSuchElementException())
    override suspend fun getOpenReports(campus: String?): Result<List<IncidentSummary>> = Result.success(emptyList())
    override suspend fun getStatusHistory(id: String): Result<List<IncidentStatusLog>> = Result.success(emptyList())
    override suspend fun confirmReport(id: String): Result<Long> = Result.success(1L)
    override suspend fun transitionReport(
        id: String,
        expectedVersion: Int,
        targetStatus: IncidentStatus,
        note: String?,
        duplicateOfId: String?,
    ): Result<Int> = Result.success(expectedVersion + 1)
}
