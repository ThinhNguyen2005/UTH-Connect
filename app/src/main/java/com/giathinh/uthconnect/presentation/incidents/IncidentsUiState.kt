package com.giathinh.uthconnect.presentation.incidents

import androidx.compose.runtime.Immutable
import com.giathinh.uthconnect.domain.model.IncidentCategory
import com.giathinh.uthconnect.domain.model.IncidentReport
import com.giathinh.uthconnect.domain.model.IncidentSeverity
import com.giathinh.uthconnect.domain.model.IncidentStatusLog
import com.giathinh.uthconnect.domain.model.IncidentSummary
import com.giathinh.uthconnect.domain.usecase.InvalidIncidentReportException
import com.giathinh.uthconnect.domain.validation.IncidentFieldError
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableSet
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.collections.immutable.toImmutableList
import java.util.UUID

const val MAX_INCIDENT_IMAGES = 4

enum class IncidentTab {
    MY_REPORTS,
    CAMPUS_FEED,
}

enum class IncidentListState {
    LOADING,
    ERROR,
    EMPTY,
    CONTENT,
}

enum class IncidentFeedbackKind {
    REPORT_SUBMITTED,
    REPORT_CONFIRMED,
    REPORT_CANCELLED,
    REPORT_CLOSED,
    REPORT_REOPENED,
}

@Immutable
data class IncidentFeedbackEvent(
    val id: Long,
    val kind: IncidentFeedbackKind? = null,
    val errorCode: IncidentErrorCode? = null,
) {
    val isError: Boolean get() = errorCode != null
}

enum class IncidentErrorCode {
    LOAD_FAILED,
    DETAIL_LOAD_FAILED,
    UPLOAD_FAILED,
    CREATE_FAILED,
    RATE_LIMIT,
    INVALID_IMAGE,
    CONFLICT,
    SELF_CONFIRM,
    NOTE_REQUIRED,
    INVALID_TRANSITION,
    AUTH_REQUIRED,
}

@Immutable
data class IncidentFormState(
    val clientRequestId: String = UUID.randomUUID().toString(),
    val campus: String = "CS1",
    val roomCode: String = "",
    val locationDetail: String = "",
    val category: IncidentCategory = IncidentCategory.OTHER,
    val severity: IncidentSeverity = IncidentSeverity.MEDIUM,
    val title: String = "",
    val description: String = "",
    val imagePaths: ImmutableList<String> = persistentListOf(),
    val isAnonymousPublic: Boolean = false,
    val isPreparingImage: Boolean = false,
    val isUploadingImage: Boolean = false,
    val pendingUploadCount: Int = 0,
    val isSubmitting: Boolean = false,
    val campusError: IncidentFieldError? = null,
    val roomError: IncidentFieldError? = null,
    val titleError: IncidentFieldError? = null,
    val descriptionError: IncidentFieldError? = null,
    val imageError: IncidentFieldError? = null,
) {
    val hasFieldErrors: Boolean
        get() = listOf(campusError, roomError, titleError, descriptionError, imageError).any { it != null }

    val activeImageSlots: Int
        get() = imagePaths.size + pendingUploadCount + if (isUploadingImage) 1 else 0

    val isBusy: Boolean
        get() = isSubmitting || isUploadingImage || isPreparingImage || pendingUploadCount > 0
}

@Immutable
data class IncidentsUiState(
    val selectedTab: IncidentTab = IncidentTab.MY_REPORTS,
    val campusFilter: String? = null,
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val myReportsLoaded: Boolean = false,
    val myReportsError: IncidentErrorCode? = null,
    val openFeedLoaded: Boolean = false,
    val openFeedError: IncidentErrorCode? = null,
    val myReports: ImmutableList<IncidentReport> = persistentListOf(),
    val openFeed: ImmutableList<IncidentSummary> = persistentListOf(),
    val selectedReport: IncidentReport? = null,
    val statusHistory: ImmutableList<IncidentStatusLog> = persistentListOf(),
    val isLoadingDetail: Boolean = false,
    val detailError: IncidentErrorCode? = null,
    val isTransitioning: Boolean = false,
    val confirmingIds: ImmutableSet<String> = persistentSetOf(),
    val confirmedIds: ImmutableSet<String> = persistentSetOf(),
    val reopenNote: String = "",
    val showCreateSheet: Boolean = false,
    val form: IncidentFormState = IncidentFormState(),
    val error: IncidentErrorCode? = null,
    val feedbackEvent: IncidentFeedbackEvent? = null,
) {
    val hasLoadedOnce: Boolean
        get() = when (selectedTab) {
            IncidentTab.MY_REPORTS -> myReportsLoaded
            IncidentTab.CAMPUS_FEED -> openFeedLoaded
        }

    val loadError: IncidentErrorCode?
        get() = when (selectedTab) {
            IncidentTab.MY_REPORTS -> myReportsError
            IncidentTab.CAMPUS_FEED -> openFeedError
        }

    val activeListState: IncidentListState
        get() {
            val isEmpty = when (selectedTab) {
                IncidentTab.MY_REPORTS -> myReports.isEmpty()
                IncidentTab.CAMPUS_FEED -> openFeed.isEmpty()
            }
            return when {
                isLoading && isEmpty -> IncidentListState.LOADING
                loadError != null && isEmpty -> IncidentListState.ERROR
                isEmpty && hasLoadedOnce -> IncidentListState.EMPTY
                isEmpty -> IncidentListState.LOADING
                else -> IncidentListState.CONTENT
            }
        }
}

sealed interface IncidentsAction {
    data object Refresh : IncidentsAction
    data class SelectTab(val tab: IncidentTab) : IncidentsAction
    data class SelectCampusFilter(val campus: String?) : IncidentsAction
    data object OpenCreateSheet : IncidentsAction
    data object DismissCreateSheet : IncidentsAction
    data class CampusChanged(val campus: String) : IncidentsAction
    data class RoomCodeChanged(val roomCode: String) : IncidentsAction
    data class LocationDetailChanged(val detail: String) : IncidentsAction
    data class CategoryChanged(val category: IncidentCategory) : IncidentsAction
    data class SeverityChanged(val severity: IncidentSeverity) : IncidentsAction
    data class TitleChanged(val title: String) : IncidentsAction
    data class DescriptionChanged(val description: String) : IncidentsAction
    data class AnonymousChanged(val anonymous: Boolean) : IncidentsAction
    data class ImagePreparationChanged(val isPreparing: Boolean) : IncidentsAction
    data class UploadCompressedImage(val bytes: ByteArray) : IncidentsAction
    data class ImageCompressionFailed(
        val error: IncidentErrorCode = IncidentErrorCode.INVALID_IMAGE,
    ) : IncidentsAction
    data class RemoveImage(val path: String) : IncidentsAction
    data object SubmitReport : IncidentsAction
    data class OpenDetail(val reportId: String) : IncidentsAction
    data object DismissDetail : IncidentsAction
    data class ReopenNoteChanged(val note: String) : IncidentsAction
    data class CancelReport(val report: IncidentReport) : IncidentsAction
    data class CloseResolvedReport(val report: IncidentReport) : IncidentsAction
    data class ReopenResolvedReport(val report: IncidentReport) : IncidentsAction
    data class ConfirmOpenIncident(val incidentId: String) : IncidentsAction
    data object DismissError : IncidentsAction
    data class ConsumeFeedback(val eventId: Long) : IncidentsAction
}

internal fun IncidentsUiState.nextStateFor(action: IncidentsAction): IncidentsUiState? {
    val updatedForm = form.nextFormFor(action)
    return if (updatedForm != null) {
        val clearStaleError = action is IncidentsAction.ImagePreparationChanged && action.isPreparing
        copy(
            form = updatedForm,
            error = if (clearStaleError) null else error,
        )
    } else {
        when (action) {
            is IncidentsAction.SelectTab -> copy(selectedTab = action.tab)

            IncidentsAction.OpenCreateSheet -> copy(showCreateSheet = true, error = null)

            is IncidentsAction.ImageCompressionFailed -> copy(error = action.error)

            is IncidentsAction.ReopenNoteChanged -> copy(reopenNote = action.note)

            IncidentsAction.DismissError -> copy(error = null)

            is IncidentsAction.ConsumeFeedback ->
                if (feedbackEvent?.id == action.eventId) copy(feedbackEvent = null) else this

            else -> null
        }
    }
}

private fun IncidentFormState.nextFormFor(action: IncidentsAction): IncidentFormState? = when (action) {
    is IncidentsAction.CampusChanged -> copy(campus = action.campus, campusError = null)

    is IncidentsAction.RoomCodeChanged -> copy(roomCode = action.roomCode, roomError = null)

    is IncidentsAction.LocationDetailChanged -> copy(locationDetail = action.detail)

    is IncidentsAction.CategoryChanged -> copy(category = action.category)

    is IncidentsAction.SeverityChanged -> copy(severity = action.severity)

    is IncidentsAction.TitleChanged -> copy(title = action.title, titleError = null)

    is IncidentsAction.DescriptionChanged -> copy(description = action.description, descriptionError = null)

    is IncidentsAction.AnonymousChanged -> copy(isAnonymousPublic = action.anonymous)

    is IncidentsAction.ImagePreparationChanged -> copy(isPreparingImage = action.isPreparing)

    is IncidentsAction.RemoveImage -> copy(
        imagePaths = imagePaths.filterNot { it == action.path }.toImmutableList(),
        imageError = null,
    )

    else -> null
}

internal fun mapIncidentError(error: Throwable, fallback: IncidentErrorCode): IncidentErrorCode {
    val message = error.message.orEmpty()
    return when {
        "INCIDENT_RATE_LIMIT" in message -> IncidentErrorCode.RATE_LIMIT

        "INCIDENT_INVALID_IMAGE" in message -> IncidentErrorCode.INVALID_IMAGE

        "INCIDENT_CONFLICT" in message -> IncidentErrorCode.CONFLICT

        "INCIDENT_SELF_CONFIRM" in message -> IncidentErrorCode.SELF_CONFIRM

        "INCIDENT_NOTE_REQUIRED" in message -> IncidentErrorCode.NOTE_REQUIRED

        "INCIDENT_INVALID_TRANSITION" in message -> IncidentErrorCode.INVALID_TRANSITION

        "INCIDENT_UNAUTHENTICATED" in message || "sign-in required" in message ->
            IncidentErrorCode.AUTH_REQUIRED

        else -> fallback
    }
}

internal fun IncidentsUiState.withCreateFailure(error: Throwable): IncidentsUiState {
    if (error is InvalidIncidentReportException) {
        val v = error.validation
        return copy(
            form = form.copy(
                isSubmitting = false,
                campusError = v.campusError,
                roomError = v.roomError,
                titleError = v.titleError,
                descriptionError = v.descriptionError,
                imageError = v.imageError,
            ),
        )
    }
    return copy(
        form = form.copy(isSubmitting = false),
        error = mapIncidentError(error, IncidentErrorCode.CREATE_FAILED),
    )
}
