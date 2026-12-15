package com.giathinh.uthconnect.presentation.lostfound

import com.giathinh.uthconnect.domain.model.ItemCategory
import com.giathinh.uthconnect.domain.model.LostFoundListing
import com.giathinh.uthconnect.domain.model.ServerErrorCode
import com.giathinh.uthconnect.domain.repository.HttpStatusError
import java.net.HttpURLConnection
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val VIETNAMESE_PHONE_REGEX = Regex("^(0[0-9]{9,10}|\\+84[0-9]{9,10})$")
private val LOST_FOUND_DATE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy")

internal fun todayFormattedDate(): String = LocalDate.now().format(LOST_FOUND_DATE_FORMATTER)

internal data class ValidatedReportForm(
    val normalizedPhone: String,
    val titleError: FormValidationError?,
    val locationError: FormValidationError?,
    val phoneError: FormValidationError?,
) {
    val isValid: Boolean
        get() = titleError == null && locationError == null && phoneError == null
}

internal fun validateReportForm(form: ReportFormState): ValidatedReportForm {
    val titleError = if (form.title.isBlank()) FormValidationError.TitleRequired else null
    val locationError = if (form.location.isBlank()) FormValidationError.LocationRequired else null
    val phone = form.contactPhone.trim().replace(" ", "").replace("-", "")
    val phoneError = when {
        phone.isBlank() -> FormValidationError.PhoneRequired
        !VIETNAMESE_PHONE_REGEX.matches(phone) -> FormValidationError.PhoneInvalid
        else -> null
    }
    return ValidatedReportForm(
        normalizedPhone = phone,
        titleError = titleError,
        locationError = locationError,
        phoneError = phoneError,
    )
}

internal fun LostFoundUiState.applySimpleAction(action: LostFoundAction): LostFoundUiState {
    val filterUpdated = applyFilterAction(action)
    return filterUpdated ?: applyDialogOrMessageAction(action)
}

private fun LostFoundUiState.applyFilterAction(action: LostFoundAction): LostFoundUiState? = when (action) {
    is LostFoundAction.SelectKind -> copy(selectedKind = action.kind)

    is LostFoundAction.SelectCategory -> copy(selectedCategory = action.category)

    is LostFoundAction.UpdateSearchQuery -> copy(searchQuery = action.query)

    is LostFoundAction.SetOnlyMine -> copy(onlyMine = action.onlyMine)

    is LostFoundAction.SetShowResolved -> copy(showResolved = action.showResolved)

    LostFoundAction.ResetFilters -> copy(
        selectedCategory = ItemCategory.ALL,
        searchQuery = "",
        onlyMine = false,
        showResolved = true,
    )

    LostFoundAction.ResetSheetFilters -> copy(
        selectedCategory = ItemCategory.ALL,
        onlyMine = false,
        showResolved = true,
    )

    LostFoundAction.OpenFilters -> copy(isFilterDialogOpen = true)

    LostFoundAction.CloseFilters -> copy(isFilterDialogOpen = false)

    else -> null
}

private fun LostFoundUiState.applyDialogOrMessageAction(action: LostFoundAction): LostFoundUiState = when (action) {
    LostFoundAction.OpenReportDialog -> copy(
        isReportDialogOpen = true,
        reportForm = ReportFormState(kind = selectedKind),
    )

    LostFoundAction.DismissMessage -> copy(userMessage = null)

    else -> copy(reportForm = reportForm.applyFormFieldAction(action))
}

internal fun ReportFormState.applyFormFieldAction(action: LostFoundAction): ReportFormState = when (action) {
    is LostFoundAction.UpdateReportTitle -> copy(title = action.title, titleError = null, submitError = null)

    is LostFoundAction.UpdateReportDescription -> copy(
        description = action.description,
        descriptionError = null,
        submitError = null,
    )

    is LostFoundAction.UpdateReportKind -> copy(kind = action.kind, submitError = null)

    is LostFoundAction.UpdateReportCategory -> copy(category = action.category, submitError = null)

    is LostFoundAction.UpdateReportLocation -> copy(
        location = action.location,
        locationError = null,
        submitError = null,
    )

    is LostFoundAction.UpdateReportContactName -> copy(contactName = action.contactName, submitError = null)

    is LostFoundAction.UpdateReportContactPhone -> copy(
        contactPhone = action.contactPhone,
        phoneError = null,
        submitError = null,
    )

    is LostFoundAction.UpdateReportImage -> copy(
        imageBytes = action.bytes,
        imageMimeType = action.mimeType,
        imagePreviewUri = action.previewUri,
        removeExistingImage = false,
        isProcessingImage = false,
        submitError = null,
    )

    is LostFoundAction.SetReportImageProcessing -> copy(isProcessingImage = action.isProcessing)

    LostFoundAction.RemoveReportImage -> copy(
        imageBytes = null,
        imageMimeType = null,
        imagePreviewUri = null,
        existingImageUrl = null,
        removeExistingImage = true,
        isProcessingImage = false,
        submitError = null,
    )

    else -> this
}

internal fun LostFoundListing.toEditFormState(): ReportFormState = ReportFormState(
    editingListingId = id,
    title = title,
    description = description,
    kind = kind,
    category = category,
    location = location,
    contactName = contactName,
    contactPhone = contactPhone,
    existingImageUrl = imageUrl,
    originalImageUrl = imageUrl,
    removeExistingImage = false,
)

internal fun Throwable.toLostFoundMutationMessage(fallback: UserMessage): UserMessage {
    findHttpStatusError()?.let { httpError ->
        return when (httpError.status) {
            HttpURLConnection.HTTP_UNAUTHORIZED -> UserMessage.AuthRequired
            HttpURLConnection.HTTP_FORBIDDEN -> UserMessage.Forbidden
            else -> fallback
        }
    }
    return when (ServerErrorCode.of(this)) {
        ServerErrorCode.AuthRequired -> UserMessage.AuthRequired
        ServerErrorCode.Forbidden -> UserMessage.Forbidden
        else -> message.orEmpty().toFallbackMutationMessage(fallback)
    }
}

private fun Throwable.findHttpStatusError(): HttpStatusError? {
    var cursor: Throwable? = this
    while (cursor != null) {
        if (cursor is HttpStatusError) return cursor
        cursor = cursor.cause
    }
    return null
}

private fun String.toFallbackMutationMessage(fallback: UserMessage): UserMessage = when {
    contains("sign-in required", ignoreCase = true) ||
        contains("session expired", ignoreCase = true) ||
        contains("AuthRequired", ignoreCase = true) -> UserMessage.AuthRequired

    contains("forbidden", ignoreCase = true) ||
        contains("permission", ignoreCase = true) -> UserMessage.Forbidden

    else -> fallback
}
