package com.giathinh.uthconnect.presentation.lostfound

import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.theme.UTHConnectTheme
import com.giathinh.uthconnect.domain.model.ItemCategory
import com.giathinh.uthconnect.domain.model.ListingKind
import com.giathinh.uthconnect.domain.model.LostFoundListing
import com.giathinh.uthconnect.domain.repository.LostFoundRepository
import com.giathinh.uthconnect.domain.usecase.DeleteLostFoundItemUseCase
import com.giathinh.uthconnect.domain.usecase.GetLostFoundListingsUseCase
import com.giathinh.uthconnect.domain.usecase.ToggleResolveListingUseCase
import com.giathinh.uthconnect.domain.usecase.UpdateLostFoundItemUseCase
import com.giathinh.uthconnect.presentation.lostfound.detail.LOST_FOUND_DETAIL_LIST_TAG
import com.giathinh.uthconnect.presentation.lostfound.detail.LostFoundDetailScreen
import com.giathinh.uthconnect.presentation.lostfound.detail.LostFoundDetailViewModel
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.IOException

@RunWith(AndroidJUnit4::class)
class LostFoundDetailEditFailureUiTest {

    @get:Rule
    val rule = createComposeRule()

    private val ownedListing = LostFoundListing(
        id = "LF-EDIT-1",
        title = "Thẻ sinh viên UTH",
        description = "Rơi gần thư viện CS1 sáng nay",
        kind = ListingKind.LOST,
        category = ItemCategory.STUDENT_CARD,
        location = "Thư viện CS1",
        date = "10/12/2026",
        contactName = "Nguyễn Minh Thắng",
        contactPhone = "0912345678",
        userId = "owner-1",
    )

    private fun string(res: Int): String = InstrumentationRegistry.getInstrumentation().targetContext.getString(res)

    @Test
    fun editUpdateFailure_keepsSheetOpenPreservesInputShowsInlineErrorAndReEnablesSave() {
        val failingRepository = object : LostFoundRepository {
            override fun currentUserId(): String = "owner-1"

            override suspend fun getListings(
                id: String?,
                homePreview: Boolean,
            ): Result<List<LostFoundListing>> = Result.success(listOf(ownedListing))

            override suspend fun reportItem(
                item: LostFoundListing,
                imageBytes: ByteArray?,
                imageMimeType: String?,
            ): Result<LostFoundListing> = Result.success(item)

            override suspend fun updateItem(
                item: LostFoundListing,
                imageBytes: ByteArray?,
                imageMimeType: String?,
                removeExistingImage: Boolean,
            ): Result<LostFoundListing> = Result.failure(IOException("Network unavailable"))

            override suspend fun deleteItem(id: String, imageUrl: String?): Result<Unit> = Result.success(Unit)

            override suspend fun toggleResolved(id: String, isResolved: Boolean): Result<Unit> = Result.success(Unit)
        }
        val viewModel = LostFoundDetailViewModel(
            savedStateHandle = SavedStateHandle(mapOf("listingId" to ownedListing.id)),
            getListingsUseCase = GetLostFoundListingsUseCase(failingRepository),
            updateItemUseCase = UpdateLostFoundItemUseCase(failingRepository),
            deleteItemUseCase = DeleteLostFoundItemUseCase(failingRepository),
            toggleResolveListingUseCase = ToggleResolveListingUseCase(failingRepository),
        )

        rule.setContent {
            UTHConnectTheme {
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                LostFoundDetailScreen(
                    uiState = uiState,
                    onAction = viewModel::onAction,
                    onNavigateBack = {},
                )
            }
        }

        rule.waitUntil(timeoutMillis = 10_000) { viewModel.uiState.value.listing?.id == ownedListing.id }
        val editActionLabel = string(R.string.lostfound_action_edit)
        rule.onNodeWithTag(LOST_FOUND_DETAIL_LIST_TAG).performScrollToNode(hasText(editActionLabel))
        rule.onNodeWithText(editActionLabel).performClick()

        val editSheetTitle = string(R.string.lostfound_edit_title)
        rule.onNodeWithText(editSheetTitle).assertIsDisplayed()

        val editedTitle = "Thẻ sinh viên UTH kèm móc khóa"
        rule.onNode(hasSetTextAction() and hasText(ownedListing.title)).performTextReplacement(editedTitle)
        Espresso.closeSoftKeyboard()

        val saveLabel = string(R.string.lostfound_btn_save_edit)
        rule.onNodeWithText(saveLabel).performClick()

        rule.onNodeWithText(editSheetTitle).assertIsDisplayed()
        rule.onNode(hasSetTextAction() and hasText(editedTitle)).performScrollTo().assertIsDisplayed()
        rule.onNode(
            hasTestTag(REPORT_SUBMIT_ERROR_TAG) and hasText(string(R.string.lostfound_msg_update_failed)),
        ).assertIsDisplayed()
        rule.onNodeWithText(saveLabel).assertIsEnabled()
    }
}
