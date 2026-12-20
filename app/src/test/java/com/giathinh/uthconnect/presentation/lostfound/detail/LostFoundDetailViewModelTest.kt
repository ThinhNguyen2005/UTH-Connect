package com.giathinh.uthconnect.presentation.lostfound.detail

import androidx.lifecycle.SavedStateHandle
import com.giathinh.uthconnect.data.repository.InMemoryLostFoundRepository
import com.giathinh.uthconnect.data.repository.SupabaseHttpException
import com.giathinh.uthconnect.domain.model.ItemCategory
import com.giathinh.uthconnect.domain.model.ListingKind
import com.giathinh.uthconnect.domain.model.LostFoundListing
import com.giathinh.uthconnect.domain.repository.LostFoundRepository
import com.giathinh.uthconnect.domain.usecase.DeleteLostFoundItemUseCase
import com.giathinh.uthconnect.domain.usecase.GetLostFoundListingsUseCase
import com.giathinh.uthconnect.domain.usecase.ToggleResolveListingUseCase
import com.giathinh.uthconnect.domain.usecase.UpdateLostFoundItemUseCase
import com.giathinh.uthconnect.presentation.lostfound.FormValidationError
import com.giathinh.uthconnect.presentation.lostfound.LostFoundAction
import com.giathinh.uthconnect.presentation.lostfound.UserMessage
import com.giathinh.uthconnect.testing.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.IOException
import java.net.HttpURLConnection

@OptIn(ExperimentalCoroutinesApi::class)
class LostFoundDetailViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private fun createViewModel(
        listingId: String,
        repository: LostFoundRepository = InMemoryLostFoundRepository(),
    ): LostFoundDetailViewModel = LostFoundDetailViewModel(
        savedStateHandle = SavedStateHandle(mapOf("listingId" to listingId)),
        getListingsUseCase = GetLostFoundListingsUseCase(repository),
        updateItemUseCase = UpdateLostFoundItemUseCase(repository),
        deleteItemUseCase = DeleteLostFoundItemUseCase(repository),
        toggleResolveListingUseCase = ToggleResolveListingUseCase(repository),
    )

    private suspend fun seedOwnedListing(
        repository: InMemoryLostFoundRepository,
        ownerId: String = "owner-1",
        imageUrl: String? = "https://images.unsplash.com/photo-12345",
        isResolved: Boolean = false,
    ): LostFoundListing {
        repository.setCurrentUserIdForTest(ownerId)
        val created = repository.reportItem(
            item = LostFoundListing(
                title = "Thẻ sinh viên UTH",
                description = "Rơi tại thư viện CS1 sáng nay",
                kind = ListingKind.LOST,
                category = ItemCategory.STUDENT_CARD,
                location = "Thư viện CS1",
                date = "10/12/2026",
                contactName = "Nguyễn Minh Thắng",
                contactPhone = "0912345678",
                imageUrl = imageUrl,
                isResolved = isResolved,
                userId = ownerId,
            ),
            imageBytes = null,
            imageMimeType = null,
        ).getOrThrow()
        if (isResolved) {
            repository.toggleResolved(created.id, true)
        }
        return repository.getListings().getOrThrow().first { it.id == created.id }
    }

    @Test
    fun `loads existing listing and computes owner flag accurately for owner and guest`() = runTest {
        val repository = InMemoryLostFoundRepository()
        val owned = seedOwnedListing(repository, ownerId = "owner-1")

        val ownerVm = createViewModel(owned.id, repository)
        assertFalse(ownerVm.uiState.value.isLoading)
        assertNull(ownerVm.uiState.value.failure)
        assertEquals(owned.id, ownerVm.uiState.value.listing?.id)
        assertTrue("Owner viewing own listing must have isOwner == true", ownerVm.uiState.value.isOwner)

        repository.setCurrentUserIdForTest("guest-2")
        val guestVm = createViewModel(owned.id, repository)
        assertFalse("Guest viewing another user's listing must have isOwner == false", guestVm.uiState.value.isOwner)
    }

    @Test
    fun `sets NotFound failure when listing id does not exist`() {
        val viewModel = createViewModel("missing-id")
        val state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertNull(state.listing)
        assertEquals(LostFoundDetailFailure.NotFound, state.failure)
    }

    @Test
    fun `sets LoadFailed on repository error and recovers on Retry`() = runTest {
        var shouldFail = true
        val delegate = InMemoryLostFoundRepository()
        val existingId = delegate.getListings().getOrThrow().first().id
        val repository = delegatingRepository(
            delegate = delegate,
            getListingsOverride = {
                if (shouldFail) Result.failure(RuntimeException("offline")) else delegate.getListings()
            },
        )
        val viewModel = createViewModel(existingId, repository)
        assertEquals(LostFoundDetailFailure.LoadFailed, viewModel.uiState.value.failure)

        shouldFail = false
        viewModel.onAction(LostFoundDetailAction.Retry)
        assertNull(viewModel.uiState.value.failure)
        assertEquals(existingId, viewModel.uiState.value.listing?.id)
    }

    @Test
    fun `refresh retains existing listing on transient failure and skips while edit dialog is open`() = runTest {
        var getListingsCalls = 0
        var failNext = false
        val delegate = InMemoryLostFoundRepository()
        val target = seedOwnedListing(delegate)
        val repository = delegatingRepository(
            delegate = delegate,
            getListingsOverride = {
                getListingsCalls++
                if (failNext) Result.failure(IOException("transient")) else delegate.getListings()
            },
        )
        val viewModel = createViewModel(target.id, repository)
        assertEquals(1, getListingsCalls)

        failNext = true
        viewModel.onAction(LostFoundDetailAction.Refresh)
        assertEquals(2, getListingsCalls)
        assertEquals(target.id, viewModel.uiState.value.listing?.id)
        assertNull(viewModel.uiState.value.failure)

        // While edit dialog is open (e.g. returning from photo picker), Refresh must not fire
        viewModel.onAction(LostFoundDetailAction.OpenEditDialog)
        viewModel.onAction(LostFoundDetailAction.Refresh)
        assertEquals(2, getListingsCalls)
        assertTrue(viewModel.uiState.value.isEditDialogOpen)
    }

    @Test
    fun `toggleResolve succeeds and reverts optimistic status with error message on failure`() = runTest {
        var toggleResult: Result<Unit> = Result.success(Unit)
        val delegate = InMemoryLostFoundRepository()
        val target = seedOwnedListing(delegate)
        val repository = delegatingRepository(
            delegate = delegate,
            toggleResolvedOverride = { id, isResolved ->
                if (toggleResult.isSuccess) delegate.toggleResolved(id, isResolved) else toggleResult
            },
        )
        val viewModel = createViewModel(target.id, repository)
        assertFalse(viewModel.uiState.value.listing!!.isResolved)

        viewModel.onAction(LostFoundDetailAction.ToggleResolve)
        assertTrue(viewModel.uiState.value.listing!!.isResolved)
        assertFalse(viewModel.uiState.value.isActionLoading)

        toggleResult = Result.failure(
            SupabaseHttpException(HttpURLConnection.HTTP_UNAUTHORIZED, "Unauthorized"),
        )
        viewModel.onAction(LostFoundDetailAction.ToggleResolve)
        assertTrue("Must revert back to resolved on 401", viewModel.uiState.value.listing!!.isResolved)
        assertEquals(UserMessage.AuthRequired, viewModel.uiState.value.userMessage)
        assertFalse(viewModel.uiState.value.isActionLoading)

        toggleResult = Result.failure(
            SupabaseHttpException(HttpURLConnection.HTTP_FORBIDDEN, "Forbidden"),
        )
        viewModel.onAction(LostFoundDetailAction.ToggleResolve)
        assertTrue("Must revert back to resolved on 403", viewModel.uiState.value.listing!!.isResolved)
        assertEquals(UserMessage.Forbidden, viewModel.uiState.value.userMessage)

        toggleResult = Result.failure(IOException("offline"))
        viewModel.onAction(LostFoundDetailAction.ToggleResolve)
        assertTrue("Must revert back to resolved on IO failure", viewModel.uiState.value.listing!!.isResolved)
        assertEquals(UserMessage.UpdateStatusFailed, viewModel.uiState.value.userMessage)
    }

    @Test
    fun `edit validates fields and preserves imageUrl on image removal`() = runTest {
        var capturedItem: LostFoundListing? = null
        var capturedRemoveExisting = false
        val expectedImageUrl = "https://images.unsplash.com/photo-12345"
        val delegate = InMemoryLostFoundRepository()
        val target = seedOwnedListing(delegate, ownerId = "owner-1", imageUrl = expectedImageUrl)
        assertNotNull("Test fixture must have a non-null imageUrl", target.imageUrl)

        val repository = delegatingRepository(
            delegate = delegate,
            updateItemOverride = { item, bytes, mime, removeExisting ->
                capturedItem = item
                capturedRemoveExisting = removeExisting
                delegate.updateItem(item, bytes, mime, removeExisting)
            },
        )
        val viewModel = createViewModel(target.id, repository)

        viewModel.onAction(LostFoundDetailAction.OpenEditDialog)
        assertTrue(viewModel.uiState.value.isEditDialogOpen)

        viewModel.onAction(LostFoundDetailAction.EditFormAction(LostFoundAction.UpdateReportTitle("")))
        viewModel.onAction(LostFoundDetailAction.EditFormAction(LostFoundAction.UpdateReportLocation("")))
        viewModel.onAction(LostFoundDetailAction.EditFormAction(LostFoundAction.UpdateReportContactPhone("bad")))
        viewModel.onAction(LostFoundDetailAction.EditFormAction(LostFoundAction.SubmitReport))

        assertEquals(FormValidationError.TitleRequired, viewModel.uiState.value.reportForm.titleError)
        assertEquals(FormValidationError.LocationRequired, viewModel.uiState.value.reportForm.locationError)
        assertEquals(FormValidationError.PhoneInvalid, viewModel.uiState.value.reportForm.phoneError)
        assertTrue(viewModel.uiState.value.isEditDialogOpen)

        viewModel.onAction(LostFoundDetailAction.EditFormAction(LostFoundAction.UpdateReportTitle("Tiêu đề mới")))
        viewModel.onAction(LostFoundDetailAction.EditFormAction(LostFoundAction.UpdateReportLocation("Phòng C305")))
        viewModel.onAction(
            LostFoundDetailAction.EditFormAction(LostFoundAction.UpdateReportContactPhone("0912345678")),
        )
        viewModel.onAction(LostFoundDetailAction.EditFormAction(LostFoundAction.RemoveReportImage))
        viewModel.onAction(LostFoundDetailAction.EditFormAction(LostFoundAction.SubmitReport))

        assertFalse(viewModel.uiState.value.isEditDialogOpen)
        assertEquals("Tiêu đề mới", viewModel.uiState.value.listing?.title)
        assertEquals("Phòng C305", viewModel.uiState.value.listing?.location)
        assertEquals(expectedImageUrl, capturedItem?.imageUrl)
        assertTrue(capturedRemoveExisting)
        assertNull(viewModel.uiState.value.listing?.imageUrl)
        assertEquals(UserMessage.UpdateSuccess, viewModel.uiState.value.userMessage)
    }

    @Test
    fun `edit repository failure keeps dialog open and surfaces error message`() = runTest {
        val delegate = InMemoryLostFoundRepository()
        val target = seedOwnedListing(delegate)
        val repository = delegatingRepository(
            delegate = delegate,
            updateItemOverride = { _, _, _, _ -> Result.failure(IOException("failed")) },
        )
        val viewModel = createViewModel(target.id, repository)

        viewModel.onAction(LostFoundDetailAction.OpenEditDialog)
        viewModel.onAction(LostFoundDetailAction.EditFormAction(LostFoundAction.UpdateReportTitle("Tiêu đề đã sửa")))
        viewModel.onAction(LostFoundDetailAction.EditFormAction(LostFoundAction.SubmitReport))

        assertTrue(viewModel.uiState.value.isEditDialogOpen)
        assertFalse(viewModel.uiState.value.isActionLoading)
        assertFalse(viewModel.uiState.value.reportForm.isSubmitting)
        assertEquals("Tiêu đề đã sửa", viewModel.uiState.value.reportForm.title)
        assertEquals(UserMessage.UpdateFailed, viewModel.uiState.value.reportForm.submitError)
        assertNull(
            "Single-channel sheet error must not also emit a snackbar behind the open sheet",
            viewModel.uiState.value.userMessage,
        )

        viewModel.onAction(LostFoundDetailAction.EditFormAction(LostFoundAction.UpdateReportTitle("Tiêu đề thử lại")))
        assertNull(viewModel.uiState.value.reportForm.submitError)
    }

    @Test
    fun `confirmDelete emits Deleted event on success and keeps action loading locked`() = runTest {
        val repository = InMemoryLostFoundRepository()
        val target = seedOwnedListing(repository)
        val viewModel = createViewModel(target.id, repository)

        viewModel.onAction(LostFoundDetailAction.RequestDelete)
        assertTrue(viewModel.uiState.value.showDeleteDialog)

        viewModel.onAction(LostFoundDetailAction.ConfirmDelete)
        assertFalse(viewModel.uiState.value.showDeleteDialog)
        assertTrue(viewModel.uiState.value.isActionLoading)
        assertEquals(LostFoundDetailEvent.Deleted, viewModel.events.first())
    }

    @Test
    fun `confirmDelete failure resets action loading and sets DeleteFailed or Forbidden`() = runTest {
        var deleteResult: Result<Unit> = Result.failure(
            SupabaseHttpException(HttpURLConnection.HTTP_FORBIDDEN, "Forbidden"),
        )
        val delegate = InMemoryLostFoundRepository()
        val target = seedOwnedListing(delegate)
        val repository = delegatingRepository(
            delegate = delegate,
            deleteItemOverride = { _, _ -> deleteResult },
        )
        val viewModel = createViewModel(target.id, repository)

        viewModel.onAction(LostFoundDetailAction.RequestDelete)
        viewModel.onAction(LostFoundDetailAction.ConfirmDelete)
        assertFalse(viewModel.uiState.value.isActionLoading)
        assertEquals(UserMessage.Forbidden, viewModel.uiState.value.userMessage)

        deleteResult = Result.failure(IOException("network error"))
        viewModel.onAction(LostFoundDetailAction.RequestDelete)
        viewModel.onAction(LostFoundDetailAction.ConfirmDelete)
        assertFalse(viewModel.uiState.value.isActionLoading)
        assertEquals(UserMessage.DeleteFailed, viewModel.uiState.value.userMessage)
    }

    @Test
    fun `guest viewing resolved listing cannot leak phone via share call or copy`() = runTest {
        val repository = InMemoryLostFoundRepository()
        val resolvedListing = seedOwnedListing(repository, ownerId = "owner-1", isResolved = true)
        repository.setCurrentUserIdForTest("guest-2")

        val viewModel = createViewModel(resolvedListing.id, repository)
        assertFalse(viewModel.uiState.value.isOwner)
        assertTrue(viewModel.uiState.value.listing!!.isResolved)

        viewModel.onAction(LostFoundDetailAction.CallContact)
        viewModel.onAction(LostFoundDetailAction.CopyPhone)
        viewModel.onAction(LostFoundDetailAction.ShareListing)

        val firstEvent = viewModel.events.first()
        assertEquals(
            LostFoundDetailEvent.ShareListing(
                title = resolvedListing.title,
                location = resolvedListing.location,
                contactPhone = "",
            ),
            firstEvent,
        )
    }

    @Test
    fun `contact share dialerUnavailable and dismissMessage behave as expected`() = runTest {
        val repository = InMemoryLostFoundRepository()
        val target = repository.getListings().getOrThrow().first()
        val viewModel = createViewModel(target.id, repository)

        viewModel.onAction(LostFoundDetailAction.CallContact)
        assertEquals(LostFoundDetailEvent.CallPhone(target.contactPhone), viewModel.events.first())

        viewModel.onAction(LostFoundDetailAction.CopyPhone)
        assertEquals(LostFoundDetailEvent.CopyPhone(target.contactPhone), viewModel.events.first())

        viewModel.onAction(LostFoundDetailAction.CopyLocation)
        assertEquals(LostFoundDetailEvent.CopyLocation(target.location), viewModel.events.first())

        viewModel.onAction(LostFoundDetailAction.ShareListing)
        assertEquals(
            LostFoundDetailEvent.ShareListing(target.title, target.location, target.contactPhone),
            viewModel.events.first(),
        )

        viewModel.onAction(LostFoundDetailAction.ShowDialerUnavailable)
        assertEquals(UserMessage.DialerUnavailable, viewModel.uiState.value.userMessage)

        viewModel.onAction(LostFoundDetailAction.DismissMessage)
        assertNull(viewModel.uiState.value.userMessage)
    }

    @Test
    fun `non-owner cannot open edit request delete toggle resolve or confirm delete`() = runTest {
        var mutationInvoked = false
        val delegate = InMemoryLostFoundRepository()
        val target = seedOwnedListing(delegate, ownerId = "owner-1")
        delegate.setCurrentUserIdForTest("guest-2")
        val repository = delegatingRepository(
            delegate = delegate,
            updateItemOverride = { item, _, _, _ ->
                mutationInvoked = true
                Result.success(item)
            },
            deleteItemOverride = { _, _ ->
                mutationInvoked = true
                Result.success(Unit)
            },
            toggleResolvedOverride = { _, _ ->
                mutationInvoked = true
                Result.success(Unit)
            },
        )
        val viewModel = createViewModel(target.id, repository)
        assertFalse(viewModel.uiState.value.isOwner)

        viewModel.onAction(LostFoundDetailAction.OpenEditDialog)
        assertFalse(viewModel.uiState.value.isEditDialogOpen)

        viewModel.onAction(LostFoundDetailAction.RequestDelete)
        assertFalse(viewModel.uiState.value.showDeleteDialog)

        viewModel.onAction(LostFoundDetailAction.ToggleResolve)
        viewModel.onAction(LostFoundDetailAction.ConfirmDelete)
        viewModel.onAction(LostFoundDetailAction.EditFormAction(LostFoundAction.SubmitReport))

        assertFalse("Non-owner must never invoke repository mutations", mutationInvoked)
    }

    private fun delegatingRepository(
        delegate: InMemoryLostFoundRepository,
        getListingsOverride: (suspend () -> Result<List<LostFoundListing>>)? = null,
        updateItemOverride: UpdateItemHandler? = null,
        deleteItemOverride: (suspend (String, String?) -> Result<Unit>)? = null,
        toggleResolvedOverride: (suspend (String, Boolean) -> Result<Unit>)? = null,
    ): LostFoundRepository = object : LostFoundRepository {
        override fun currentUserId(): String? = delegate.currentUserId()

        override suspend fun getListings(id: String?, homePreview: Boolean): Result<List<LostFoundListing>> {
            val override = getListingsOverride
            return if (override != null) override() else delegate.getListings()
        }

        override suspend fun reportItem(
            item: LostFoundListing,
            imageBytes: ByteArray?,
            imageMimeType: String?,
        ): Result<LostFoundListing> = delegate.reportItem(item, imageBytes, imageMimeType)

        override suspend fun updateItem(
            item: LostFoundListing,
            imageBytes: ByteArray?,
            imageMimeType: String?,
            removeExistingImage: Boolean,
        ): Result<LostFoundListing> {
            val override = updateItemOverride
            return if (override != null) {
                override(item, imageBytes, imageMimeType, removeExistingImage)
            } else {
                delegate.updateItem(item, imageBytes, imageMimeType, removeExistingImage)
            }
        }

        override suspend fun deleteItem(id: String, imageUrl: String?): Result<Unit> {
            val override = deleteItemOverride
            return if (override != null) override(id, imageUrl) else delegate.deleteItem(id, imageUrl)
        }

        override suspend fun toggleResolved(id: String, isResolved: Boolean): Result<Unit> {
            val override = toggleResolvedOverride
            return if (override != null) override(id, isResolved) else delegate.toggleResolved(id, isResolved)
        }
    }
}

private typealias UpdateItemHandler =
    suspend (LostFoundListing, ByteArray?, String?, Boolean) -> Result<LostFoundListing>
