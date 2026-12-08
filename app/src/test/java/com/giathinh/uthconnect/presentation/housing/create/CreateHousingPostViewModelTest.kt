package com.giathinh.uthconnect.presentation.housing.create

import androidx.lifecycle.SavedStateHandle
import com.giathinh.uthconnect.domain.model.HousingListing
import com.giathinh.uthconnect.domain.model.HousingListingStatus
import com.giathinh.uthconnect.domain.model.HousingListingType
import com.giathinh.uthconnect.domain.model.StudentProfile
import com.giathinh.uthconnect.domain.model.UthCampus
import com.giathinh.uthconnect.domain.repository.HousingDraftStore
import com.giathinh.uthconnect.domain.repository.HousingRepository
import com.giathinh.uthconnect.domain.repository.SessionRepository
import com.giathinh.uthconnect.domain.repository.StudentSession
import com.giathinh.uthconnect.domain.usecase.AccessStudentSessionUseCase
import com.giathinh.uthconnect.domain.usecase.CreateHousingListingUseCase
import com.giathinh.uthconnect.domain.usecase.GetHousingListingDetailUseCase
import com.giathinh.uthconnect.domain.usecase.UpdateHousingListingUseCase
import com.giathinh.uthconnect.testing.MainDispatcherRule
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class CreateHousingPostViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private class FakeCreateHousingRepository : HousingRepository {
        var existingListing: HousingListing? = null
        var createdListing: HousingListing? = null
        var updatedListing: HousingListing? = null
        var createCalls = 0
        var createGate: CompletableDeferred<Unit>? = null
        var createError: Exception? = null
        val createdIds = mutableListOf<String>()
        private val notFound: Result<HousingListing> = Result.failure(NoSuchElementException())

        override suspend fun getListings(): Result<List<HousingListing>> = Result.success(emptyList())

        override suspend fun getMyListings(): Result<List<HousingListing>> = Result.success(emptyList())

        override suspend fun getListingById(id: String): Result<HousingListing> {
            val item = existingListing?.takeIf { it.id == id }
            return if (item != null) Result.success(item) else notFound
        }

        override suspend fun createListing(listing: HousingListing): Result<HousingListing> {
            createCalls++
            createdIds += listing.id
            createGate?.await()
            createError?.let { return Result.failure(it) }
            createdListing = listing
            return Result.success(listing)
        }

        override suspend fun updateListing(listing: HousingListing): Result<HousingListing> {
            updatedListing = listing
            return Result.success(listing)
        }

        override suspend fun markListingFulfilled(id: String): Result<Unit> = Result.success(Unit)

        override suspend fun deleteListing(id: String): Result<Unit> = Result.success(Unit)

        override suspend fun reportListing(listingId: String, reason: String): Result<Unit> = Result.success(Unit)
    }

    private class FakeSessionRepository(studentId: String) : SessionRepository {
        override val session: StateFlow<StudentSession> = MutableStateFlow(
            StudentSession(
                isRestoring = false,
                profile = StudentProfile(
                    studentId = studentId,
                    email = "student@ut.edu.vn",
                    displayName = "Sinh viên kiểm thử",
                    className = "22DTH",
                    major = "CNTT",
                    faculty = "Công nghệ thông tin",
                    uthVerified = true,
                ),
            ),
        )

        override suspend fun restore() = Unit
        override suspend fun start(profile: StudentProfile, remember: Boolean) = Unit
        override suspend fun updateProfile(profile: StudentProfile) = Unit
        override suspend fun enableBiometric(studentId: String) = Unit
        override suspend fun disableBiometric() = Unit
        override suspend fun signOut() = Unit
    }

    private fun viewModel(
        repository: FakeCreateHousingRepository,
        draftStore: FakeHousingDraftStore = FakeHousingDraftStore(),
        studentId: String = "2251001234",
        editingListingId: String? = null,
    ) = CreateHousingPostViewModel(
        SavedStateHandle(editingListingId?.let { mapOf("listingId" to it) }.orEmpty()),
        CreateHousingListingUseCase(repository),
        UpdateHousingListingUseCase(repository),
        GetHousingListingDetailUseCase(repository),
        AccessStudentSessionUseCase(FakeSessionRepository(studentId)),
        draftStore,
    )

    private class FakeHousingDraftStore : HousingDraftStore {
        val payloads = mutableMapOf<String, String>()
        var readGate: CompletableDeferred<Unit>? = null
        var readError: IOException? = null
        var writeError: IOException? = null
        var clearError: IOException? = null

        /** Lối tắt cho nháp của tài khoản mặc định trong test. */
        var payload: String?
            get() = payloads["2251001234"]
            set(value) {
                if (value == null) payloads.remove("2251001234") else payloads["2251001234"] = value
            }

        override suspend fun read(owner: String): String? {
            readGate?.await()
            readError?.let { throw it }
            return payloads[owner]
        }

        override suspend fun write(owner: String, payload: String) {
            writeError?.let { throw it }
            payloads[owner] = payload
        }

        override suspend fun clear(owner: String) {
            clearError?.let { throw it }
            payloads.remove(owner)
        }
    }

    private fun draftPayload(state: CreateHousingPostUiState, owner: String = "2251001234"): String {
        val envelope = HousingDraftEnvelope(owner, state)
        return Json.encodeToString(envelope)
    }

    @Test
    fun `validate - de trong tieu de bao loi EMPTY_TITLE`() {
        val repo = FakeCreateHousingRepository()
        val viewModel = viewModel(repo)

        viewModel.onAction(CreateHousingPostAction.Submit)

        assertEquals(CreateHousingPostError.EMPTY_TITLE, viewModel.uiState.value.validationError)
        assertNull(repo.createdListing)
    }

    @Test
    fun `validate - de trong gia bao loi INVALID_RENT`() {
        val repo = FakeCreateHousingRepository()
        val viewModel = viewModel(repo)

        viewModel.onAction(CreateHousingPostAction.ChangeTitle("Phòng trọ đẹp"))
        viewModel.onAction(CreateHousingPostAction.Submit)

        assertEquals(CreateHousingPostError.INVALID_RENT, viewModel.uiState.value.validationError)
    }

    @Test
    fun `validate - tieu de duoi 5 ky tu bao loi INVALID_TITLE_LENGTH`() {
        val repo = FakeCreateHousingRepository()
        val viewModel = viewModel(repo)

        viewModel.onAction(CreateHousingPostAction.ChangeTitle("test"))
        viewModel.onAction(CreateHousingPostAction.Submit)

        assertEquals(CreateHousingPostError.INVALID_TITLE_LENGTH, viewModel.uiState.value.validationError)
        assertNull(repo.createdListing)
    }

    @Test
    fun `validate - dien tich 0 bao loi INVALID_AREA`() {
        val repo = FakeCreateHousingRepository()
        val viewModel = viewModel(repo)

        viewModel.onAction(CreateHousingPostAction.ChangeTitle("Phòng trọ gần CS1"))
        viewModel.onAction(CreateHousingPostAction.ChangeRent("1500000"))
        viewModel.onAction(CreateHousingPostAction.ChangeArea("0"))
        viewModel.onAction(CreateHousingPostAction.Submit)

        assertEquals(CreateHousingPostError.INVALID_AREA, viewModel.uiState.value.validationError)
        assertNull(repo.createdListing)
    }

    @Test
    fun `submit hop le - goi repository va phat event PostCreated`() = runTest {
        val repo = FakeCreateHousingRepository()
        val viewModel = viewModel(repo)

        viewModel.onAction(CreateHousingPostAction.ChangeTitle("Phòng gác lửng gần CS1"))
        viewModel.onAction(CreateHousingPostAction.ChangeRent("2500000"))
        viewModel.onAction(CreateHousingPostAction.ChangeAddress("138 Quang Trung, Gò Vấp"))
        viewModel.onAction(CreateHousingPostAction.ChangeContactPhone("0901234567"))
        viewModel.onAction(CreateHousingPostAction.ChangeCampus(UthCampus.CS1_QUANG_TRUNG))

        viewModel.onAction(CreateHousingPostAction.Submit)

        val event = viewModel.events.first()
        assertEquals(CreateHousingPostEvent.PostCreated, event)
        assertNotNull(repo.createdListing)
        assertEquals("Phòng gác lửng gần CS1", repo.createdListing?.title)
        assertEquals(2_500_000, repo.createdListing?.monthlyRentVnd)
        assertEquals("0901234567", repo.createdListing?.contactPhone)
        assertEquals("2251001234", repo.createdListing?.hostStudentId)
        assertEquals("Sinh viên kiểm thử", repo.createdListing?.hostName)
        assertTrue(repo.createdListing?.verified == true)
    }

    @Test
    fun `submit hop le - tin moi o trang thai PENDING cho kiem duyet`() = runTest {
        val repo = FakeCreateHousingRepository()
        val viewModel = viewModel(repo)

        viewModel.onAction(CreateHousingPostAction.ChangeTitle("Phòng gác lửng gần CS1"))
        viewModel.onAction(CreateHousingPostAction.ChangeRent("2500000"))
        viewModel.onAction(CreateHousingPostAction.ChangeAddress("138 Võ Oanh, Bình Thạnh"))
        viewModel.onAction(CreateHousingPostAction.ChangeContactPhone("0901234567"))

        viewModel.onAction(CreateHousingPostAction.Submit)

        assertEquals(CreateHousingPostEvent.PostCreated, viewModel.events.first())
        assertEquals(HousingListingStatus.PENDING, repo.createdListing?.status)
    }

    @Test
    fun `Submit hai lan khi dang gui - chi tao mot tin`() = runTest {
        val repo = FakeCreateHousingRepository()
        val gate = CompletableDeferred<Unit>()
        repo.createGate = gate
        val viewModel = viewModel(repo)
        fillValidForm(viewModel)

        viewModel.onAction(CreateHousingPostAction.Submit)
        assertTrue(viewModel.uiState.value.isSubmitting)
        viewModel.onAction(CreateHousingPostAction.Submit)
        gate.complete(Unit)

        assertEquals(CreateHousingPostEvent.PostCreated, viewModel.events.first())
        assertEquals(1, repo.createCalls)
    }

    @Test
    fun `sdt lien he tu dong tao link zalo va bat contactZaloEnabled`() = runTest {
        val repo = FakeCreateHousingRepository()
        val viewModel = viewModel(repo)
        fillValidForm(viewModel)

        viewModel.onAction(CreateHousingPostAction.Submit)

        assertEquals(CreateHousingPostEvent.PostCreated, viewModel.events.first())
        assertEquals("https://zalo.me/0901234567", repo.createdListing?.contactZaloUrl)
        assertEquals(true, repo.createdListing?.contactZaloEnabled)
    }

    @Test
    fun `sdt co khoang trang va dau gach - chuan hoa thanh link zalo chi gom chu so`() = runTest {
        val repo = FakeCreateHousingRepository()
        val viewModel = viewModel(repo)
        fillValidForm(viewModel)
        viewModel.onAction(CreateHousingPostAction.ChangeContactPhone("0901 234-567"))

        viewModel.onAction(CreateHousingPostAction.Submit)

        assertEquals(CreateHousingPostEvent.PostCreated, viewModel.events.first())
        assertEquals("0901 234-567", repo.createdListing?.contactPhone)
        assertEquals("https://zalo.me/0901234567", repo.createdListing?.contactZaloUrl)
        assertEquals(true, repo.createdListing?.contactZaloEnabled)
    }

    @Test
    fun `validate - sdt ngan hon 8 hoac dai hon 15 chu so bao loi EMPTY_PHONE`() {
        val repo = FakeCreateHousingRepository()
        val viewModel = viewModel(repo)
        fillValidForm(viewModel)

        viewModel.onAction(CreateHousingPostAction.ChangeContactPhone("123"))
        viewModel.onAction(CreateHousingPostAction.Submit)
        assertEquals(CreateHousingPostError.EMPTY_PHONE, viewModel.uiState.value.validationError)
        assertNull(repo.createdListing)

        viewModel.onAction(CreateHousingPostAction.ChangeContactPhone("0123456789012345"))
        viewModel.onAction(CreateHousingPostAction.Submit)
        assertEquals(CreateHousingPostError.EMPTY_PHONE, viewModel.uiState.value.validationError)
        assertNull(repo.createdListing)
    }

    @Test
    fun `SaveDraft - phat DraftSaved giu nguyen form va khong dang tin`() = runTest {
        val repo = FakeCreateHousingRepository()
        val viewModel = viewModel(repo)
        viewModel.onAction(CreateHousingPostAction.ChangeTitle("Nháp phòng gác lửng"))

        viewModel.onAction(CreateHousingPostAction.SaveDraft)

        assertEquals(CreateHousingPostEvent.DraftSaved, viewModel.events.first())
        assertEquals("Nháp phòng gác lửng", viewModel.uiState.value.title)
        assertNull("luu nhap khong duoc tao tin that", repo.createdListing)
        assertFalse(viewModel.uiState.value.isSubmitting)
    }

    @Test
    fun `SaveDraft - ghi payload xuong store va giu nguyen form`() = runTest {
        val repo = FakeCreateHousingRepository()
        val store = FakeHousingDraftStore()
        val viewModel = viewModel(repo, store)
        viewModel.onAction(CreateHousingPostAction.ChangeTitle("Nháp phòng gác lửng"))

        viewModel.onAction(CreateHousingPostAction.SaveDraft)

        assertEquals(CreateHousingPostEvent.DraftSaved, viewModel.events.first())
        assertTrue(requireNotNull(store.payload).contains("Nháp phòng gác lửng"))
        assertNull(repo.createdListing)
    }

    @Test
    fun `mo man - khoi phuc nhap da luu truoc do`() = runTest {
        val store = FakeHousingDraftStore()
        val saved = CreateHousingPostUiState(title = "Nháp phòng gác lửng", rentInput = "2500000")
        store.payload = draftPayload(saved)

        val viewModel = viewModel(FakeCreateHousingRepository(), store)

        assertEquals(CreateHousingPostEvent.DraftRestored, viewModel.events.first())
        assertEquals("Nháp phòng gác lửng", viewModel.uiState.value.title)
        assertEquals("2500000", viewModel.uiState.value.rentInput)
        assertFalse(viewModel.uiState.value.isSubmitting)
    }

    @Test
    fun `dang tin thanh cong - xoa nhap khoi store`() = runTest {
        val repo = FakeCreateHousingRepository()
        val store = FakeHousingDraftStore()
        val viewModel = viewModel(repo, store)
        fillValidForm(viewModel)
        viewModel.onAction(CreateHousingPostAction.SaveDraft)
        assertEquals(CreateHousingPostEvent.DraftSaved, viewModel.events.first())
        assertNotNull(store.payload)

        viewModel.onAction(CreateHousingPostAction.Submit)

        assertEquals(CreateHousingPostEvent.PostCreated, viewModel.events.first())
        assertNull(store.payload)
    }

    @Test
    fun `nhap hong - mo man van form mac dinh khong crash`() = runTest {
        val store = FakeHousingDraftStore()
        store.payload = "{không phải json"

        val viewModel = viewModel(FakeCreateHousingRepository(), store)

        assertEquals("", viewModel.uiState.value.title)
    }

    @Test
    fun `khoi phuc tre - khong de len form da bi cham`() = runTest {
        val store = FakeHousingDraftStore()
        store.payload = draftPayload(CreateHousingPostUiState(title = "Nháp phòng gác lửng"))
        val gate = CompletableDeferred<Unit>()
        store.readGate = gate
        val viewModel = viewModel(FakeCreateHousingRepository(), store)

        viewModel.onAction(CreateHousingPostAction.ChangeTitle("Người dùng đang gõ"))
        gate.complete(Unit)

        assertEquals("Người dùng đang gõ", viewModel.uiState.value.title)
    }

    @Test
    fun `AddPhoto - khong vuot tran MAX_HOUSING_PHOTOS`() {
        val viewModel = viewModel(FakeCreateHousingRepository())

        repeat(MAX_HOUSING_PHOTOS + 1) { index ->
            viewModel.onAction(CreateHousingPostAction.AddPhoto("content://photo/$index"))
        }

        assertEquals(MAX_HOUSING_PHOTOS, viewModel.uiState.value.photos.size)
    }

    @Test
    fun `RemovePhoto - xoa dung thu tu anh`() {
        val viewModel = viewModel(FakeCreateHousingRepository())
        viewModel.onAction(CreateHousingPostAction.AddPhoto("content://photo/0"))
        viewModel.onAction(CreateHousingPostAction.AddPhoto("content://photo/1"))

        viewModel.onAction(CreateHousingPostAction.RemovePhoto(0))

        assertEquals(listOf("content://photo/1"), viewModel.uiState.value.photos)
    }

    @Test
    fun `ChangeLocation - luu toa do that va dia chi picker khi dang tin`() = runTest {
        val repo = FakeCreateHousingRepository()
        val viewModel = viewModel(repo)
        fillValidForm(viewModel)

        viewModel.onAction(CreateHousingPostAction.ChangeLocation(10.8051, 106.7170, "138 Võ Oanh, Bình Thạnh"))
        viewModel.onAction(CreateHousingPostAction.Submit)

        assertEquals(CreateHousingPostEvent.PostCreated, viewModel.events.first())
        val listing = requireNotNull(repo.createdListing)
        assertEquals(10.8051, listing.latitude, 0.0)
        assertEquals(106.7170, listing.longitude, 0.0)
        assertEquals("138 Võ Oanh, Bình Thạnh", listing.addressLabel)
        assertTrue(viewModel.uiState.value.hasLocation)
    }

    @Test
    fun `ChangeLocation - dia chi rong thi giu dia chi da nhap tay`() {
        val viewModel = viewModel(FakeCreateHousingRepository())
        viewModel.onAction(CreateHousingPostAction.ChangeAddress("138 Quang Trung, Gò Vấp"))

        viewModel.onAction(CreateHousingPostAction.ChangeLocation(10.8051, 106.7170, ""))

        assertEquals("138 Quang Trung, Gò Vấp", viewModel.uiState.value.address)
        assertEquals(10.8051, viewModel.uiState.value.latitude, 0.0)
        assertTrue(viewModel.uiState.value.hasLocation)
    }

    @Test
    fun `validate - dien tich thap phan bao loi INVALID_AREA`() {
        val repo = FakeCreateHousingRepository()
        val viewModel = viewModel(repo)
        viewModel.onAction(CreateHousingPostAction.ChangeTitle("Phòng trọ gần CS1"))
        viewModel.onAction(CreateHousingPostAction.ChangeRent("1500000"))

        viewModel.onAction(CreateHousingPostAction.ChangeArea("25.5"))
        viewModel.onAction(CreateHousingPostAction.Submit)
        assertEquals(CreateHousingPostError.INVALID_AREA, viewModel.uiState.value.validationError)

        viewModel.onAction(CreateHousingPostAction.ChangeArea("25,5"))
        viewModel.onAction(CreateHousingPostAction.Submit)
        assertEquals(CreateHousingPostError.INVALID_AREA, viewModel.uiState.value.validationError)
        assertNull(repo.createdListing)
    }

    @Test
    fun `ChangeAddress - xoa toa do pin cu khi sua dia chi tay`() {
        val viewModel = viewModel(FakeCreateHousingRepository())
        viewModel.onAction(CreateHousingPostAction.ChangeLocation(10.8051, 106.7170, "138 Võ Oanh, Bình Thạnh"))

        viewModel.onAction(CreateHousingPostAction.ChangeAddress("Địa chỉ mới nhập tay"))

        assertEquals("Địa chỉ mới nhập tay", viewModel.uiState.value.address)
        assertEquals(0.0, viewModel.uiState.value.latitude, 0.0)
        assertEquals(0.0, viewModel.uiState.value.longitude, 0.0)
        assertFalse(viewModel.uiState.value.hasLocation)
    }

    @Test
    fun `ChangeType - LOOKING_FOR_ROOM duoc gui dung loai tin`() = runTest {
        val repo = FakeCreateHousingRepository()
        val viewModel = viewModel(repo)
        fillValidForm(viewModel)

        viewModel.onAction(CreateHousingPostAction.ChangeType(HousingListingType.LOOKING_FOR_ROOM))
        viewModel.onAction(CreateHousingPostAction.Submit)

        assertEquals(CreateHousingPostEvent.PostCreated, viewModel.events.first())
        assertEquals(HousingListingType.LOOKING_FOR_ROOM, repo.createdListing?.type)
    }

    @Test
    fun `SaveDraft - cho khoi phuc hoan tat roi moi ghi`() = runTest {
        val store = FakeHousingDraftStore()
        val saved = CreateHousingPostUiState(title = "Nháp phòng gác lửng")
        store.payload = draftPayload(saved)
        val gate = CompletableDeferred<Unit>()
        store.readGate = gate
        val viewModel = viewModel(FakeCreateHousingRepository(), store)

        viewModel.onAction(CreateHousingPostAction.SaveDraft)
        assertEquals("chua ghi khi khoi phuc chua xong", draftPayload(saved), store.payload)

        gate.complete(Unit)

        assertEquals(CreateHousingPostEvent.DraftRestored, viewModel.events.first())
        assertEquals(CreateHousingPostEvent.DraftSaved, viewModel.events.first())
        assertEquals(draftPayload(saved), store.payload)
    }

    @Test
    fun `Submit loi - khong tinh la cham form, nhap van duoc khoi phuc`() = runTest {
        val store = FakeHousingDraftStore()
        store.payload = draftPayload(CreateHousingPostUiState(title = "Nháp phòng gác lửng"))
        val gate = CompletableDeferred<Unit>()
        store.readGate = gate
        val viewModel = viewModel(FakeCreateHousingRepository(), store)

        viewModel.onAction(CreateHousingPostAction.Submit)
        gate.complete(Unit)

        assertEquals("Nháp phòng gác lửng", viewModel.uiState.value.title)
    }

    @Test
    fun `nhap cua tai khoan khac - khong khoi phuc`() = runTest {
        val store = FakeHousingDraftStore()
        store.payload = draftPayload(CreateHousingPostUiState(title = "Nháp tài khoản khác"), owner = "9999999999")

        val viewModel = viewModel(FakeCreateHousingRepository(), store)

        assertEquals("", viewModel.uiState.value.title)
    }

    @Test
    fun `nhap tai khoan khac khac khoa - khong doc thay`() = runTest {
        val store = FakeHousingDraftStore()
        store.payloads["9999999999"] =
            draftPayload(CreateHousingPostUiState(title = "Nháp tài khoản khác"), owner = "9999999999")

        val viewModel = viewModel(FakeCreateHousingRepository(), store)

        assertEquals("", viewModel.uiState.value.title)
    }

    @Test
    fun `tai khoan B luu nhap - khong ghi de nhap tai khoan A`() = runTest {
        val store = FakeHousingDraftStore()
        store.payloads["2251001234"] = draftPayload(CreateHousingPostUiState(title = "Nháp của A"))
        val viewModel = viewModel(FakeCreateHousingRepository(), store, studentId = "9999999999")
        viewModel.onAction(CreateHousingPostAction.ChangeTitle("Nháp của B"))

        viewModel.onAction(CreateHousingPostAction.SaveDraft)

        assertEquals(CreateHousingPostEvent.DraftSaved, viewModel.events.first())
        assertTrue(requireNotNull(store.payloads["2251001234"]).contains("Nháp của A"))
        assertTrue(requireNotNull(store.payloads["9999999999"]).contains("Nháp của B"))
    }

    @Test
    fun `dang tin thanh cong - khong xoa nhap cua tai khoan khac`() = runTest {
        val repo = FakeCreateHousingRepository()
        val store = FakeHousingDraftStore()
        store.payloads["9999999999"] =
            draftPayload(CreateHousingPostUiState(title = "Nháp của B"), owner = "9999999999")
        val viewModel = viewModel(repo, store)
        fillValidForm(viewModel)

        viewModel.onAction(CreateHousingPostAction.Submit)

        assertEquals(CreateHousingPostEvent.PostCreated, viewModel.events.first())
        assertNotNull("nháp tài khoản khác phải còn nguyên", store.payloads["9999999999"])
    }

    @Test
    fun `nhap dinh dang cu khong co owner - bo qua`() = runTest {
        val store = FakeHousingDraftStore()
        store.payload = Json.encodeToString(CreateHousingPostUiState(title = "Nháp định dạng cũ"))

        val viewModel = viewModel(FakeCreateHousingRepository(), store)

        assertEquals("", viewModel.uiState.value.title)
    }

    @Test
    fun `SaveDraft - gan ma sinh vien so huu vao payload`() = runTest {
        val store = FakeHousingDraftStore()
        val viewModel = viewModel(FakeCreateHousingRepository(), store)
        viewModel.onAction(CreateHousingPostAction.ChangeTitle("Nháp phòng gác lửng"))

        viewModel.onAction(CreateHousingPostAction.SaveDraft)

        assertEquals(CreateHousingPostEvent.DraftSaved, viewModel.events.first())
        val payload = requireNotNull(store.payload)
        assertTrue(payload.contains("2251001234"))
        assertTrue(payload.contains("Nháp phòng gác lửng"))
    }

    @Test
    fun `doc nhap loi IOException - van mo form binh thuong`() = runTest {
        val store = FakeHousingDraftStore()
        store.readError = IOException("disk read failed")

        val viewModel = viewModel(FakeCreateHousingRepository(), store)

        assertEquals("", viewModel.uiState.value.title)
        assertFalse(viewModel.uiState.value.isSubmitting)
    }

    @Test
    fun `luu nhap loi IOException - bao DraftSaveFailed`() = runTest {
        val store = FakeHousingDraftStore()
        store.writeError = IOException("disk write failed")
        val viewModel = viewModel(FakeCreateHousingRepository(), store)

        viewModel.onAction(CreateHousingPostAction.SaveDraft)

        assertEquals(CreateHousingPostEvent.DraftSaveFailed, viewModel.events.first())
        assertNull(store.payload)
    }

    @Test
    fun `xoa nhap loi sau khi dang - van PostCreated`() = runTest {
        val repo = FakeCreateHousingRepository()
        val store = FakeHousingDraftStore()
        store.clearError = IOException("disk clear failed")
        val viewModel = viewModel(repo, store)
        fillValidForm(viewModel)

        viewModel.onAction(CreateHousingPostAction.Submit)

        assertEquals(CreateHousingPostEvent.PostCreated, viewModel.events.first())
        assertNotNull(repo.createdListing)
        assertTrue("thanh cong phai giu khoa submit cho toi khi roi man", viewModel.uiState.value.isSubmitting)
    }

    @Test
    fun `dang thanh cong - Submit lan nua khong tao tin thu hai`() = runTest {
        val repo = FakeCreateHousingRepository()
        val viewModel = viewModel(repo)
        fillValidForm(viewModel)

        viewModel.onAction(CreateHousingPostAction.Submit)
        assertEquals(CreateHousingPostEvent.PostCreated, viewModel.events.first())
        viewModel.onAction(CreateHousingPostAction.Submit)

        assertEquals("khong duoc dang tin thu hai trong luc cho roi man", 1, repo.createCalls)
    }

    @Test
    fun `sdt khong co chu so - bao loi EMPTY_PHONE va khong dang`() {
        val repo = FakeCreateHousingRepository()
        val viewModel = viewModel(repo)
        fillValidForm(viewModel)
        viewModel.onAction(CreateHousingPostAction.ChangeContactPhone("---"))

        viewModel.onAction(CreateHousingPostAction.Submit)

        assertEquals(CreateHousingPostError.EMPTY_PHONE, viewModel.uiState.value.validationError)
        assertNull(repo.createdListing)
    }

    @Test
    fun `validate - tien coc tran so bao loi INVALID_DEPOSIT`() {
        val repo = FakeCreateHousingRepository()
        val viewModel = viewModel(repo)
        fillValidForm(viewModel)
        viewModel.onAction(CreateHousingPostAction.ChangeDeposit("99999999999"))

        viewModel.onAction(CreateHousingPostAction.Submit)

        assertEquals(CreateHousingPostError.INVALID_DEPOSIT, viewModel.uiState.value.validationError)
        assertNull("tien coc loi khong duoc am tham dang tin", repo.createdListing)
    }

    @Test
    fun `validate - tien coc khong phai so bao loi INVALID_DEPOSIT`() {
        val repo = FakeCreateHousingRepository()
        val viewModel = viewModel(repo)
        fillValidForm(viewModel)
        viewModel.onAction(CreateHousingPostAction.ChangeDeposit("abc"))

        viewModel.onAction(CreateHousingPostAction.Submit)

        assertEquals(CreateHousingPostError.INVALID_DEPOSIT, viewModel.uiState.value.validationError)
        assertNull(repo.createdListing)
    }

    @Test
    fun `tien coc 0 - hop le va dang voi depositVnd 0`() = runTest {
        val repo = FakeCreateHousingRepository()
        val viewModel = viewModel(repo)
        fillValidForm(viewModel)
        viewModel.onAction(CreateHousingPostAction.ChangeDeposit("0"))

        viewModel.onAction(CreateHousingPostAction.Submit)

        assertEquals(CreateHousingPostEvent.PostCreated, viewModel.events.first())
        assertEquals(0, repo.createdListing?.depositVnd)
    }

    @Test
    fun `gui lai sau loi - giu nguyen ID tin de khong nhan doi`() = runTest {
        val repo = FakeCreateHousingRepository()
        val viewModel = viewModel(repo)
        fillValidForm(viewModel)
        repo.createError = IOException("mat mang")

        viewModel.onAction(CreateHousingPostAction.Submit)
        assertTrue(viewModel.events.first() is CreateHousingPostEvent.SubmitFailed)

        repo.createError = null
        viewModel.onAction(CreateHousingPostAction.Submit)

        assertEquals(CreateHousingPostEvent.PostCreated, viewModel.events.first())
        assertEquals(2, repo.createdIds.size)
        assertTrue("ID phai khac rong de backend doi chieu duoc", repo.createdIds[0].isNotBlank())
        assertEquals("gui lai phai trung ID lan truoc de khong nhan doi tin", repo.createdIds[0], repo.createdIds[1])
    }

    @Test
    fun `sua form sau loi - luot gui moi dung ID khac`() = runTest {
        val repo = FakeCreateHousingRepository()
        val viewModel = viewModel(repo)
        fillValidForm(viewModel)
        repo.createError = IOException("mat mang")

        viewModel.onAction(CreateHousingPostAction.Submit)
        assertTrue(viewModel.events.first() is CreateHousingPostEvent.SubmitFailed)

        repo.createError = null
        viewModel.onAction(CreateHousingPostAction.ChangeTitle("Phòng gác lửng gần CS1 sửa lại"))
        viewModel.onAction(CreateHousingPostAction.Submit)

        assertEquals(CreateHousingPostEvent.PostCreated, viewModel.events.first())
        assertEquals(2, repo.createdIds.size)
        assertNotEquals("sua form la danh tinh gui moi, khong dung lai ID cu", repo.createdIds[0], repo.createdIds[1])
    }

    @Test
    fun `nhap tien dien nuoc dich vu - gui dung gia tri trong HousingListing`() = runTest {
        val repo = FakeCreateHousingRepository()
        val viewModel = viewModel(repo)
        assertTrue(viewModel.uiState.value.utilitiesIncluded)
        fillValidForm(viewModel)
        viewModel.onAction(CreateHousingPostAction.ChangeUtilitiesIncluded(false))
        viewModel.onAction(CreateHousingPostAction.ChangeElectricityPrice("3500"))
        viewModel.onAction(CreateHousingPostAction.ChangeWaterPrice("100000"))
        viewModel.onAction(CreateHousingPostAction.ChangeWaterFeeUnit(UtilityFeeUnit.PER_PERSON))
        viewModel.onAction(CreateHousingPostAction.ChangeServiceFee("150000"))
        viewModel.onAction(CreateHousingPostAction.ChangeServiceFeeUnit(UtilityFeeUnit.PER_ROOM))

        viewModel.onAction(CreateHousingPostAction.Submit)

        assertEquals(CreateHousingPostEvent.PostCreated, viewModel.events.first())
        assertFalse(repo.createdListing?.utilitiesIncluded ?: true)
        assertEquals("3.500đ/kWh", repo.createdListing?.electricityPrice)
        assertEquals("100.000đ/người", repo.createdListing?.waterPrice)
        assertEquals("150.000đ/phòng", repo.createdListing?.serviceFee)
    }

    @Test
    fun `mac dinh bao gom dien nuoc xoa phi le khi gui va doi duoc don vi nguoi phong`() = runTest {
        val repoIncluded = FakeCreateHousingRepository()
        val vmIncluded = viewModel(repoIncluded)
        fillValidForm(vmIncluded)
        vmIncluded.onAction(CreateHousingPostAction.ChangeElectricityPrice("3500"))
        vmIncluded.onAction(CreateHousingPostAction.ChangeWaterPrice("100000"))
        vmIncluded.onAction(CreateHousingPostAction.ChangeServiceFee("150000"))
        vmIncluded.onAction(CreateHousingPostAction.Submit)

        assertEquals(CreateHousingPostEvent.PostCreated, vmIncluded.events.first())
        assertTrue(repoIncluded.createdListing?.utilitiesIncluded ?: false)
        assertEquals("", repoIncluded.createdListing?.electricityPrice)
        assertEquals("", repoIncluded.createdListing?.waterPrice)
        assertEquals("", repoIncluded.createdListing?.serviceFee)

        val repoCustomUnit = FakeCreateHousingRepository()
        val vmCustomUnit = viewModel(repoCustomUnit)
        fillValidForm(vmCustomUnit)
        vmCustomUnit.onAction(CreateHousingPostAction.ChangeUtilitiesIncluded(false))
        vmCustomUnit.onAction(CreateHousingPostAction.ChangeWaterPrice("100000"))
        vmCustomUnit.onAction(CreateHousingPostAction.ChangeWaterFeeUnit(UtilityFeeUnit.PER_ROOM))
        vmCustomUnit.onAction(CreateHousingPostAction.ChangeServiceFee("150000"))
        vmCustomUnit.onAction(CreateHousingPostAction.ChangeServiceFeeUnit(UtilityFeeUnit.PER_PERSON))
        vmCustomUnit.onAction(CreateHousingPostAction.Submit)

        assertEquals(CreateHousingPostEvent.PostCreated, vmCustomUnit.events.first())
        assertEquals("100.000đ/phòng", repoCustomUnit.createdListing?.waterPrice)
        assertEquals("150.000đ/người", repoCustomUnit.createdListing?.serviceFee)
    }

    @Test
    fun `che do sua tin - nap du lieu san va luu bang updateListing`() = runTest {
        val existing = HousingListing(
            id = "HS-EDIT",
            type = HousingListingType.ROOM_FOR_RENT,
            campus = UthCampus.CS1_QUANG_TRUNG,
            title = "Phòng trọ Võ Oanh cũ",
            description = "Mô tả cũ",
            hostName = "Sinh viên kiểm thử",
            hostStudentId = "2251001234",
            contactPhone = "0901234567",
            contactZaloUrl = "https://zalo.me/0901234567",
            images = listOf("https://example.supabase.co/storage/v1/object/public/housing-images/a.jpg"),
            monthlyRentVnd = 2_800_000,
            depositVnd = 1_500_000,
            utilitiesIncluded = false,
            electricityPrice = "3.800đ/kWh",
            waterPrice = "90.000đ/người",
            serviceFee = "100.000đ/phòng",
            availableSlots = 2,
            genderPreference = com.giathinh.uthconnect.domain.model.GenderPreference.FEMALE,
            scheduleNote = "Tự do",
            addressLabel = "138 Võ Oanh, Bình Thạnh",
            latitude = 10.8025,
            longitude = 106.7150,
            areaM2 = 24,
        )
        val repo = FakeCreateHousingRepository().apply { existingListing = existing }
        val draftStore = FakeHousingDraftStore().apply {
            payload = Json.encodeToString(
                HousingDraftEnvelope(
                    ownerStudentId = "2251001234",
                    state = CreateHousingPostUiState(title = "Nháp không được đè lên tin đang sửa"),
                ),
            )
        }
        val viewModel = viewModel(repo, draftStore = draftStore, editingListingId = "HS-EDIT")

        val loaded = viewModel.uiState.value
        assertTrue(loaded.isEditing)
        assertFalse(loaded.isLoadingInitial)
        assertFalse(loaded.utilitiesIncluded)
        assertEquals("Phòng trọ Võ Oanh cũ", loaded.title)
        assertEquals("3800", loaded.electricityPrice)
        assertEquals("90000", loaded.waterPrice)
        assertEquals(UtilityFeeUnit.PER_PERSON, loaded.waterFeeUnit)
        assertEquals("100000", loaded.serviceFee)
        assertEquals(UtilityFeeUnit.PER_ROOM, loaded.serviceFeeUnit)

        viewModel.onAction(CreateHousingPostAction.ChangeTitle("Phòng trọ Võ Oanh mới sửa"))
        viewModel.onAction(CreateHousingPostAction.Submit)

        assertEquals(CreateHousingPostEvent.PostUpdated, viewModel.events.first())
        assertNull(repo.createdListing)
        assertEquals("HS-EDIT", repo.updatedListing?.id)
        assertEquals("Phòng trọ Võ Oanh mới sửa", repo.updatedListing?.title)
        assertEquals("3.800đ/kWh", repo.updatedListing?.electricityPrice)
        assertEquals("90.000đ/người", repo.updatedListing?.waterPrice)
        assertEquals("100.000đ/phòng", repo.updatedListing?.serviceFee)
        assertNotNull(draftStore.payload)
    }

    @Test
    fun `che do sua tin khi tai that bai - giu editLoadFailed chan submit va cho thu lai`() = runTest {
        val repo = FakeCreateHousingRepository()
        val viewModel = viewModel(repo, editingListingId = "HS-MISSING")

        val failed = viewModel.uiState.value
        assertFalse(failed.isLoadingInitial)
        assertTrue(failed.editLoadFailed)
        assertEquals(CreateHousingPostEvent.EditLoadFailed, viewModel.events.first())

        fillValidForm(viewModel)
        viewModel.onAction(CreateHousingPostAction.Submit)
        assertNull(repo.updatedListing)
        assertNull(repo.createdListing)

        repo.existingListing = HousingListing(
            id = "HS-MISSING",
            type = HousingListingType.ROOM_FOR_RENT,
            campus = UthCampus.CS1_QUANG_TRUNG,
            title = "Phòng đã tải lại",
            description = "",
            hostName = "Sinh viên kiểm thử",
            monthlyRentVnd = 2_000_000,
            depositVnd = 0,
            utilitiesIncluded = true,
            availableSlots = 1,
            genderPreference = com.giathinh.uthconnect.domain.model.GenderPreference.ANY,
            scheduleNote = "",
            addressLabel = "138 Võ Oanh",
            latitude = 10.8,
            longitude = 106.7,
        )
        viewModel.onAction(CreateHousingPostAction.RetryEditLoad)

        assertFalse(viewModel.uiState.value.editLoadFailed)
        assertEquals("Phòng đã tải lại", viewModel.uiState.value.title)
    }

    private fun fillValidForm(viewModel: CreateHousingPostViewModel) {
        viewModel.onAction(CreateHousingPostAction.ChangeTitle("Phòng gác lửng gần CS1"))
        viewModel.onAction(CreateHousingPostAction.ChangeRent("2500000"))
        viewModel.onAction(CreateHousingPostAction.ChangeAddress("138 Quang Trung, Gò Vấp"))
        viewModel.onAction(CreateHousingPostAction.ChangeContactPhone("0901234567"))
    }
}
