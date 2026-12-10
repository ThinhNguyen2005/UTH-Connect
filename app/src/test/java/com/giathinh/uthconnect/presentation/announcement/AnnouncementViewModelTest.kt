package com.giathinh.uthconnect.presentation.announcement

import androidx.lifecycle.SavedStateHandle
import com.giathinh.uthconnect.domain.model.AnnouncementCategory
import com.giathinh.uthconnect.domain.model.AnnouncementCursor
import com.giathinh.uthconnect.domain.model.AnnouncementDetail
import com.giathinh.uthconnect.domain.model.AnnouncementPage
import com.giathinh.uthconnect.domain.model.HomeFeed
import com.giathinh.uthconnect.domain.model.StudentProfile
import com.giathinh.uthconnect.domain.model.UserRole
import com.giathinh.uthconnect.domain.repository.AnnouncementRepository
import com.giathinh.uthconnect.domain.repository.SessionRepository
import com.giathinh.uthconnect.domain.repository.StudentSession
import com.giathinh.uthconnect.domain.usecase.GetAnnouncementDetailUseCase
import com.giathinh.uthconnect.domain.usecase.SetAnnouncementPinnedUseCase
import com.giathinh.uthconnect.testing.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.LocalDateTime

/**
 * Test dọc theo khung MVVM: ViewModel + UseCase + Repository giả (`docs/CODING_STANDARDS.md`
 * mục 9). Không mạng, không thiết bị, không `sleep`.
 *
 * `announcementId` đi vào ViewModel qua [SavedStateHandle] đúng như Navigation ghi tham số của
 * route type-safe, nên test không cần dựng NavController.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class AnnouncementViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val announcementId = "tin-dang-ky-hoc-phan"

    private val detail = AnnouncementDetail(
        id = announcementId,
        category = AnnouncementCategory.TRAINING,
        title = "Kế hoạch đăng ký học phần",
        publisher = "Phòng Đào tạo",
        publishedAt = LocalDateTime.of(2026, 10, 28, 9, 0),
        lead = "Cổng đăng ký mở từ 08:00 ngày 01/11.",
    )

    @Test
    fun `mở màn hình - nội dung đến từ repository, loading tắt đi`() {
        val viewModel = viewModel(FakeRepository(Result.success(detail)))

        val state = viewModel.uiState.value
        assertEquals(detail, state.detail)
        assertFalse("đã tải xong thì isLoading phải tắt", state.isLoading)
        assertNull(state.failure)
        assertFalse("có nội dung thì không phải missing", state.isMissing)
    }

    @Test
    fun `repository thất bại - UiState báo LoadFailed, không giả danh bài bị gỡ`() {
        val viewModel = viewModel(FakeRepository(Result.failure(IllegalStateException("mất mạng"))))

        val state = viewModel.uiState.value
        assertEquals(AnnouncementFailure.LoadFailed, state.failure)
        assertFalse(state.isLoading)
        assertFalse("lỗi đọc khác với không tìm thấy", state.isMissing)
    }

    @Test
    fun `repository trả null - bài không còn tồn tại, không phải lỗi`() {
        val viewModel = viewModel(FakeRepository(Result.success(null)))

        val state = viewModel.uiState.value
        assertTrue("null = không tìm thấy", state.isMissing)
        assertNull(state.failure)
        assertNull(state.detail)
    }

    @Test
    fun `action Retry - ViewModel nạp lại và xoá failure`() {
        val repository = FakeRepository(Result.failure(IllegalStateException("mất mạng")))
        val viewModel = viewModel(repository)
        assertEquals(AnnouncementFailure.LoadFailed, viewModel.uiState.value.failure)

        repository.result = Result.success(detail)
        viewModel.onAction(AnnouncementAction.Retry)

        val state = viewModel.uiState.value
        assertEquals(detail, state.detail)
        assertNull("Retry thành công thì failure phải bị xoá", state.failure)
    }

    /**
     * Trạng thái khởi đầu phải là loading chứ **không** phải missing — nếu đổi lại, UI sẽ nháy
     * "Thông báo không còn tồn tại" trước khi dữ liệu về.
     */
    @Test
    fun `UiState mặc định là loading, không phải missing`() {
        val initial = AnnouncementUiState()

        assertTrue(initial.isLoading)
        assertFalse("đang tải thì chưa được coi là bài bị gỡ", initial.isMissing)
    }

    /** Bài ngắn (chỉ tiêu đề) không được ghi "0 phút đọc". */
    @Test
    fun `thời lượng đọc luôn ít nhất 1 phút`() {
        val shortest = detail.copy(title = "Nghỉ lễ", lead = null)

        assertEquals(1, shortest.readMinutes)
        assertTrue("bài có nội dung luôn đọc được ít nhất 1 phút", detail.readMinutes >= 1)
    }

    @Test
    fun publishersCanPinAndUnpinCampusAnnouncements() {
        for (role in listOf(UserRole.ADMIN, UserRole.LECTURER)) {
            val repository = FakeRepository(Result.success(detail.copy(isCampusWide = true)))
            val viewModel = viewModel(repository, role)
            assertTrue(viewModel.uiState.value.canPin)

            viewModel.onAction(AnnouncementAction.TogglePin)
            assertEquals(true, viewModel.uiState.value.detail?.isPinned)
            assertEquals(true, viewModel.uiState.value.pinChange)

            viewModel.onAction(AnnouncementAction.TogglePin)
            assertEquals(false, viewModel.uiState.value.detail?.isPinned)
            assertEquals(listOf(true, false), repository.pinUpdates)
        }
    }

    @Test
    fun rolesWithoutPublishingPermissionCannotPinCampusAnnouncements() {
        for (role in listOf(UserRole.STUDENT, UserRole.ORGANIZER)) {
            val repository = FakeRepository(Result.success(detail.copy(isCampusWide = true)))
            val viewModel = viewModel(repository, role)

            viewModel.onAction(AnnouncementAction.TogglePin)

            assertFalse(viewModel.uiState.value.canPin)
            assertTrue(repository.pinUpdates.isEmpty())
        }
    }

    @Test
    fun publishersCannotPinPersonalAnnouncements() {
        val repository = FakeRepository(Result.success(detail))
        val viewModel = viewModel(repository, UserRole.ADMIN)

        viewModel.onAction(AnnouncementAction.TogglePin)

        assertTrue(repository.pinUpdates.isEmpty())
    }

    @Test
    fun failedPinKeepsThePreviouslyLoadedState() {
        val repository = FakeRepository(Result.success(detail.copy(isCampusWide = true, isPinned = true)))
        repository.pinResult = Result.failure(IllegalStateException("Update failed"))
        val viewModel = viewModel(repository, UserRole.LECTURER)

        viewModel.onAction(AnnouncementAction.TogglePin)

        assertEquals(true, viewModel.uiState.value.detail?.isPinned)
        assertTrue(viewModel.uiState.value.pinFailed)
        assertFalse(viewModel.uiState.value.isUpdatingPin)
        assertNull(viewModel.uiState.value.pinChange)
    }

    private fun viewModel(
        repository: AnnouncementRepository,
        role: UserRole = UserRole.STUDENT,
    ) = AnnouncementViewModel(
        getAnnouncementDetail = GetAnnouncementDetailUseCase(repository),
        setPinned = SetAnnouncementPinnedUseCase(repository, FakeSession(role)),
        savedStateHandle = SavedStateHandle(mapOf("announcementId" to announcementId)),
    )

    private class FakeRepository(
        var result: Result<AnnouncementDetail?>,
    ) : AnnouncementRepository {
        override suspend fun campusAnnouncements(
            query: String,
            after: AnnouncementCursor?,
        ): Result<AnnouncementPage> = error("Archive is outside the scope of this test")

        override suspend fun homeFeed(): Result<HomeFeed> = Result.failure(UnsupportedOperationException("màn hình Chi tiết không dùng bảng tin"))

        override suspend fun detail(id: String): Result<AnnouncementDetail?> = result

        val pinUpdates = mutableListOf<Boolean>()
        var pinResult = Result.success(Unit)

        override suspend fun setPinned(id: String, pinned: Boolean): Result<Unit> {
            pinUpdates += pinned
            return pinResult
        }
    }

    private class FakeSession(role: UserRole) : SessionRepository {
        override val session = MutableStateFlow(
            StudentSession(
                isRestoring = false,
                profile = StudentProfile("123", "test@ut.edu.vn", "Test", "", "", "", role = role),
            ),
        )

        override suspend fun restore() = Unit
        override suspend fun start(profile: StudentProfile, remember: Boolean) = Unit
        override suspend fun updateProfile(profile: StudentProfile) = Unit
        override suspend fun enableBiometric(studentId: String) = Unit
        override suspend fun disableBiometric() = Unit
        override suspend fun signOut() = Unit
    }
}
