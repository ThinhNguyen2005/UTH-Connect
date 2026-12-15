package com.giathinh.uthconnect.presentation.lostfound

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.domain.model.ItemCategory
import com.giathinh.uthconnect.domain.model.ListingKind
import com.giathinh.uthconnect.domain.model.LostFoundListing
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList

/**
 * Validation errors associated with reporting or editing a lost or found item.
 */
@Immutable
sealed interface FormValidationError {
    @get:StringRes
    val messageRes: Int

    data object TitleRequired : FormValidationError {
        override val messageRes: Int = R.string.lostfound_err_title_required
    }

    data class DescriptionTooShort(val currentLength: Int) : FormValidationError {
        override val messageRes: Int = R.string.lostfound_err_desc_min_length
    }

    data object LocationRequired : FormValidationError {
        override val messageRes: Int = R.string.lostfound_err_location_required
    }

    data object PhoneRequired : FormValidationError {
        override val messageRes: Int = R.string.lostfound_err_phone_required
    }

    data object PhoneInvalid : FormValidationError {
        override val messageRes: Int = R.string.lostfound_err_phone_invalid
    }
}

/**
 * One-off notification messages surfaced via snackbars.
 */
@Immutable
sealed interface UserMessage {
    @get:StringRes
    val messageRes: Int

    data object RefreshSucceeded : UserMessage {
        override val messageRes: Int = R.string.common_refresh_updated
    }

    data object RefreshFailed : UserMessage {
        override val messageRes: Int = R.string.lostfound_load_error_title
    }

    data object PostSuccess : UserMessage {
        override val messageRes: Int = R.string.lostfound_msg_post_success
    }

    data object PostFailed : UserMessage {
        override val messageRes: Int = R.string.lostfound_msg_post_failed
    }

    data object UpdateSuccess : UserMessage {
        override val messageRes: Int = R.string.lostfound_msg_update_success
    }

    data object UpdateFailed : UserMessage {
        override val messageRes: Int = R.string.lostfound_msg_update_failed
    }

    data object DeleteSuccess : UserMessage {
        override val messageRes: Int = R.string.lostfound_msg_delete_success
    }

    data object DeleteFailed : UserMessage {
        override val messageRes: Int = R.string.lostfound_msg_delete_failed
    }

    data object AuthRequired : UserMessage {
        override val messageRes: Int = R.string.common_error_auth_required
    }

    data object Forbidden : UserMessage {
        override val messageRes: Int = R.string.common_error_forbidden
    }

    data object UpdateStatusFailed : UserMessage {
        override val messageRes: Int = R.string.lostfound_msg_update_status_failed
    }

    data object DialerUnavailable : UserMessage {
        override val messageRes: Int = R.string.lostfound_msg_dialer_unavailable
    }
}

/**
 * State representing fields and validation of the report / edit item form.
 */
@Immutable
data class ReportFormState(
    val editingListingId: String? = null,
    val title: String = "",
    val description: String = "",
    val kind: ListingKind = ListingKind.LOST,
    val category: ItemCategory = ItemCategory.PERSONAL_ITEMS,
    val location: String = "",
    val contactName: String = "",
    val contactPhone: String = "",
    val imageBytes: ByteArray? = null,
    val imageMimeType: String? = null,
    val imagePreviewUri: String? = null,
    val existingImageUrl: String? = null,
    val originalImageUrl: String? = null,
    val removeExistingImage: Boolean = false,
    val titleError: FormValidationError? = null,
    val descriptionError: FormValidationError? = null,
    val locationError: FormValidationError? = null,
    val phoneError: FormValidationError? = null,
    val submitError: UserMessage? = null,
    val isSubmitting: Boolean = false,
    val isProcessingImage: Boolean = false,
) {
    /**
     * Checks value equality across all form fields including image bytes.
     */
    @Suppress("CyclomaticComplexMethod")
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ReportFormState) return false
        return editingListingId == other.editingListingId &&
            title == other.title &&
            description == other.description &&
            kind == other.kind &&
            category == other.category &&
            location == other.location &&
            contactName == other.contactName &&
            contactPhone == other.contactPhone &&
            imageBytes.contentEquals(other.imageBytes) &&
            imageMimeType == other.imageMimeType &&
            imagePreviewUri == other.imagePreviewUri &&
            existingImageUrl == other.existingImageUrl &&
            originalImageUrl == other.originalImageUrl &&
            removeExistingImage == other.removeExistingImage &&
            titleError == other.titleError &&
            descriptionError == other.descriptionError &&
            locationError == other.locationError &&
            phoneError == other.phoneError &&
            submitError == other.submitError &&
            isSubmitting == other.isSubmitting &&
            isProcessingImage == other.isProcessingImage
    }

    /**
     * Returns consistent hash code incorporating image byte contents.
     */
    override fun hashCode(): Int {
        var result = editingListingId?.hashCode() ?: 0
        result = 31 * result + title.hashCode()
        result = 31 * result + description.hashCode()
        result = 31 * result + kind.hashCode()
        result = 31 * result + category.hashCode()
        result = 31 * result + location.hashCode()
        result = 31 * result + contactName.hashCode()
        result = 31 * result + contactPhone.hashCode()
        result = 31 * result + (imageBytes?.contentHashCode() ?: 0)
        result = 31 * result + (imageMimeType?.hashCode() ?: 0)
        result = 31 * result + (imagePreviewUri?.hashCode() ?: 0)
        result = 31 * result + (existingImageUrl?.hashCode() ?: 0)
        result = 31 * result + (originalImageUrl?.hashCode() ?: 0)
        result = 31 * result + removeExistingImage.hashCode()
        result = 31 * result + (titleError?.hashCode() ?: 0)
        result = 31 * result + (descriptionError?.hashCode() ?: 0)
        result = 31 * result + (locationError?.hashCode() ?: 0)
        result = 31 * result + (phoneError?.hashCode() ?: 0)
        result = 31 * result + (submitError?.hashCode() ?: 0)
        result = 31 * result + isSubmitting.hashCode()
        result = 31 * result + isProcessingImage.hashCode()
        return result
    }
}

/**
 * UI state for the Lost & Found screen.
 */
@Immutable
data class LostFoundUiState(
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val isError: Boolean = false,
    val currentUserId: String? = null,
    val selectedKind: ListingKind = ListingKind.LOST,
    val selectedCategory: ItemCategory = ItemCategory.ALL,
    val searchQuery: String = "",
    val onlyMine: Boolean = false,
    val showResolved: Boolean = true,
    val isFilterDialogOpen: Boolean = false,
    val listings: ImmutableList<LostFoundListing> = persistentListOf(),
    val isReportDialogOpen: Boolean = false,
    val reportForm: ReportFormState = ReportFormState(),
    val userMessage: UserMessage? = null,
) {
    /**
     * Returns the listing items matching active tab kind, selected category, ownership, resolved toggle, and search.
     */
    val filteredListings: ImmutableList<LostFoundListing>
        get() = listings.filter { item ->
            val matchKind = item.kind == selectedKind
            val matchCategory = selectedCategory == ItemCategory.ALL || item.category == selectedCategory
            val matchMine = !onlyMine || (currentUserId != null && item.userId == currentUserId)
            val matchResolved = showResolved || !item.isResolved
            val matchQuery = searchQuery.isBlank() ||
                item.title.contains(searchQuery, ignoreCase = true) ||
                item.description.contains(searchQuery, ignoreCase = true) ||
                item.location.contains(searchQuery, ignoreCase = true)
            matchKind && matchCategory && matchMine && matchResolved && matchQuery
        }.toImmutableList()

    val lostCount: Int get() = listings.count { it.kind == ListingKind.LOST }
    val foundCount: Int get() = listings.count { it.kind == ListingKind.FOUND }
    val hasSheetFilters: Boolean
        get() = selectedCategory != ItemCategory.ALL ||
            onlyMine ||
            !showResolved
    val hasActiveFilters: Boolean
        get() = hasSheetFilters || searchQuery.isNotBlank()
    val isEmpty: Boolean get() = !isLoading && !isError && filteredListings.isEmpty()
}

internal fun shouldShowContactAction(
    isOwner: Boolean,
    isResolved: Boolean,
    contactPhone: String,
): Boolean = !isOwner && !isResolved && sanitizeDialablePhoneNumber(contactPhone).isNotEmpty()

@StringRes
internal fun resolveToggleActionLabelRes(
    kind: ListingKind,
    isResolved: Boolean,
): Int = when {
    isResolved -> R.string.lostfound_action_reopen
    kind == ListingKind.LOST -> R.string.lostfound_action_mark_lost
    else -> R.string.lostfound_action_mark_found
}
