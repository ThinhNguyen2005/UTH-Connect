package com.giathinh.uthconnect.presentation.incidents

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.giathinh.uthconnect.core.util.AppErrorReporter
import com.giathinh.uthconnect.domain.model.IncidentDraft
import com.giathinh.uthconnect.domain.model.IncidentReport
import com.giathinh.uthconnect.domain.model.IncidentStatus
import com.giathinh.uthconnect.domain.model.IncidentSummary
import com.giathinh.uthconnect.domain.repository.IncidentRepository
import com.giathinh.uthconnect.domain.usecase.CreateIncidentReportUseCase
import com.giathinh.uthconnect.domain.validation.IncidentFieldError
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableSet
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject

@HiltViewModel
class IncidentsViewModel @Inject constructor(
    private val repository: IncidentRepository,
    private val createIncidentReport: CreateIncidentReportUseCase,
) : ViewModel() {

    private val mutableState = MutableStateFlow(IncidentsUiState())
    private val feedbackIdGenerator = AtomicLong(0L)
    private val pendingImageUploads = ArrayDeque<ByteArray>()
    private var uploadJob: Job? = null
    private var refreshJob: Job? = null
    private var detailJob: Job? = null

    val uiState: StateFlow<IncidentsUiState> = mutableState.asStateFlow()

    init {
        refresh(initial = true)
    }

    fun onAction(action: IncidentsAction) {
        val nextState = mutableState.value.nextStateFor(action)
        if (nextState != null) {
            mutableState.value = nextState
            return
        }
        when (action) {
            IncidentsAction.Refresh -> refresh(initial = false)

            is IncidentsAction.SelectCampusFilter -> {
                mutableState.update {
                    it.copy(
                        campusFilter = action.campus,
                        openFeedLoaded = false,
                        openFeedError = null,
                        openFeed = persistentListOf(),
                    )
                }
                refresh(initial = true)
            }

            IncidentsAction.DismissCreateSheet -> dismissCreateSheet()

            is IncidentsAction.UploadCompressedImage -> uploadImage(action.bytes)

            IncidentsAction.SubmitReport -> submitReport()

            is IncidentsAction.OpenDetail -> openDetail(action.reportId)

            IncidentsAction.DismissDetail -> {
                detailJob?.cancel()
                detailJob = null
                mutableState.update {
                    it.copy(
                        selectedReport = null,
                        statusHistory = persistentListOf(),
                        isLoadingDetail = false,
                        detailError = null,
                        reopenNote = "",
                    )
                }
            }

            is IncidentsAction.CancelReport -> transitionSelected(action.report, IncidentStatus.CANCELLED, null)

            is IncidentsAction.CloseResolvedReport -> transitionSelected(action.report, IncidentStatus.CLOSED, null)

            is IncidentsAction.ReopenResolvedReport -> reopenReport(action.report)

            is IncidentsAction.ConfirmOpenIncident -> confirmOpenIncident(action.incidentId)

            else -> Unit
        }
    }

    private fun dismissCreateSheet() {
        if (mutableState.value.form.isBusy || pendingImageUploads.isNotEmpty()) return
        mutableState.update { it.copy(showCreateSheet = false, error = null) }
    }

    private fun refresh(initial: Boolean) {
        val current = mutableState.value
        val currentCampus = current.campusFilter
        val activeIsEmpty = when (current.selectedTab) {
            IncidentTab.MY_REPORTS -> current.myReports.isEmpty()
            IncidentTab.CAMPUS_FEED -> current.openFeed.isEmpty()
        }
        val showFullLoading = (initial || current.activeListState == IncidentListState.ERROR) && activeIsEmpty
        mutableState.update { it.withRefreshStarted(showFullLoading) }
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            val myDeferred = async { repository.getMyReports() }
            val openDeferred = async { repository.getOpenReports(currentCampus) }
            val myResult = myDeferred.await()
            val openResult = openDeferred.await()
            val myFailure = myResult.exceptionOrNull()
            val openFailure = openResult.exceptionOrNull()
            if (myFailure != null) {
                AppErrorReporter.warn("IncidentsViewModel", "Failed to load my incidents", myFailure)
            }
            if (openFailure != null) {
                AppErrorReporter.warn("IncidentsViewModel", "Failed to load campus feed", openFailure)
            }
            mutableState.update { state ->
                state.withRefreshResult(myResult, openResult, myFailure, openFailure)
            }
        }
    }

    private fun uploadImage(bytes: ByteArray) {
        val currentForm = mutableState.value.form
        if (currentForm.isSubmitting) return
        val activeUploads = if (currentForm.isUploadingImage) 1 else 0
        if (currentForm.imagePaths.size + pendingImageUploads.size + activeUploads >= MAX_INCIDENT_IMAGES) {
            mutableState.update {
                it.copy(form = it.form.copy(imageError = IncidentFieldError.INVALID_IMAGE_COUNT))
            }
            return
        }
        val startingFreshBatch = uploadJob?.isActive != true && !currentForm.isPreparingImage
        pendingImageUploads.addLast(bytes)
        mutableState.update {
            it.copy(
                error = if (startingFreshBatch) null else it.error,
                form = it.form.copy(pendingUploadCount = pendingImageUploads.size, imageError = null),
            )
        }
        if (uploadJob?.isActive != true) {
            startUploadQueue()
        }
    }

    private fun startUploadQueue() {
        uploadJob = viewModelScope.launch {
            try {
                while (true) {
                    val bytes = pendingImageUploads.removeFirstOrNull() ?: break
                    mutableState.update { state ->
                        state.copy(
                            form = state.form.copy(
                                isUploadingImage = true,
                                pendingUploadCount = pendingImageUploads.size,
                                imageError = null,
                            ),
                        )
                    }
                    repository.uploadIncidentImage(bytes)
                        .onSuccess { key ->
                            mutableState.update { state ->
                                val nextPaths = (state.form.imagePaths + key)
                                    .distinct()
                                    .take(MAX_INCIDENT_IMAGES)
                                    .toImmutableList()
                                state.copy(form = state.form.copy(imagePaths = nextPaths))
                            }
                        }
                        .onFailure { error ->
                            mutableState.update { state ->
                                state.copy(error = mapIncidentError(error, IncidentErrorCode.UPLOAD_FAILED))
                            }
                        }
                }
            } finally {
                mutableState.update { state ->
                    state.copy(
                        form = state.form.copy(
                            isUploadingImage = false,
                            pendingUploadCount = pendingImageUploads.size,
                        ),
                    )
                }
            }
        }
    }

    private fun submitReport() {
        val form = mutableState.value.form
        if (form.isBusy || pendingImageUploads.isNotEmpty()) return
        mutableState.update {
            it.copy(
                error = null,
                form = form.copy(
                    isSubmitting = true,
                    campusError = null,
                    roomError = null,
                    titleError = null,
                    descriptionError = null,
                    imageError = null,
                ),
            )
        }
        val draft = IncidentDraft(
            clientRequestId = form.clientRequestId,
            campus = form.campus,
            roomCode = form.roomCode,
            locationDetail = form.locationDetail.trim().ifEmpty { null },
            category = form.category,
            severity = form.severity,
            title = form.title,
            description = form.description,
            imagePaths = form.imagePaths,
            isAnonymousPublic = form.isAnonymousPublic,
        )
        viewModelScope.launch {
            createIncidentReport(draft)
                .onSuccess { created ->
                    uploadJob?.cancel()
                    uploadJob = null
                    pendingImageUploads.clear()
                    mutableState.update { state ->
                        state.copy(
                            showCreateSheet = false,
                            form = IncidentFormState(),
                            myReports = (listOf(created) + state.myReports.filterNot { it.id == created.id })
                                .toImmutableList(),
                            error = null,
                            feedbackEvent = IncidentFeedbackEvent(
                                id = feedbackIdGenerator.incrementAndGet(),
                                kind = IncidentFeedbackKind.REPORT_SUBMITTED,
                            ),
                        )
                    }
                    refresh(initial = false)
                }
                .onFailure { error -> mutableState.update { it.withCreateFailure(error) } }
        }
    }

    private fun openDetail(reportId: String) {
        val cached = mutableState.value.myReports.firstOrNull { it.id == reportId }
        mutableState.update {
            it.copy(
                selectedReport = cached,
                statusHistory = persistentListOf(),
                isLoadingDetail = true,
                detailError = null,
                reopenNote = "",
            )
        }
        detailJob?.cancel()
        detailJob = viewModelScope.launch {
            val reportDeferred = async { repository.getReport(reportId) }
            val historyDeferred = async { repository.getStatusHistory(reportId) }
            val reportResult = reportDeferred.await()
            val historyResult = historyDeferred.await()
            val failure = reportResult.exceptionOrNull() ?: historyResult.exceptionOrNull()
            mutableState.update { state ->
                val loaded = reportResult.getOrNull() ?: state.selectedReport
                state.copy(
                    selectedReport = loaded,
                    statusHistory = historyResult.getOrDefault(emptyList()).toImmutableList(),
                    isLoadingDetail = false,
                    detailError = failure?.let { mapIncidentError(it, IncidentErrorCode.DETAIL_LOAD_FAILED) },
                )
            }
        }
    }

    private fun reopenReport(report: IncidentReport) {
        val note = mutableState.value.reopenNote.trim()
        if (note.isEmpty()) {
            mutableState.update {
                it.copy(
                    error = IncidentErrorCode.NOTE_REQUIRED,
                    feedbackEvent = IncidentFeedbackEvent(
                        id = feedbackIdGenerator.incrementAndGet(),
                        errorCode = IncidentErrorCode.NOTE_REQUIRED,
                    ),
                )
            }
            return
        }
        transitionSelected(report = report, target = IncidentStatus.REOPENED, note = note)
    }

    private fun transitionSelected(
        report: IncidentReport,
        target: IncidentStatus,
        note: String?,
    ) {
        if (mutableState.value.isTransitioning) return
        mutableState.update { it.copy(isTransitioning = true, error = null) }
        viewModelScope.launch {
            repository.transitionReport(
                id = report.id,
                expectedVersion = report.rowVersion.toInt(),
                targetStatus = target,
                note = note,
            ).onSuccess { newVersion ->
                val updated = report.copy(status = target, rowVersion = newVersion.toLong())
                val feedbackKind = when (target) {
                    IncidentStatus.CANCELLED -> IncidentFeedbackKind.REPORT_CANCELLED
                    IncidentStatus.CLOSED -> IncidentFeedbackKind.REPORT_CLOSED
                    IncidentStatus.REOPENED -> IncidentFeedbackKind.REPORT_REOPENED
                    else -> null
                }
                mutableState.update { state ->
                    state.copy(
                        isTransitioning = false,
                        selectedReport = updated,
                        reopenNote = "",
                        myReports = state.myReports.map { if (it.id == updated.id) updated else it }
                            .toImmutableList(),
                        feedbackEvent = feedbackKind?.let {
                            IncidentFeedbackEvent(id = feedbackIdGenerator.incrementAndGet(), kind = it)
                        },
                    )
                }
                openDetail(report.id)
                refresh(initial = false)
            }.onFailure { error ->
                val code = mapIncidentError(error, IncidentErrorCode.INVALID_TRANSITION)
                mutableState.update { state ->
                    state.copy(
                        isTransitioning = false,
                        error = code,
                        feedbackEvent = IncidentFeedbackEvent(
                            id = feedbackIdGenerator.incrementAndGet(),
                            errorCode = code,
                        ),
                    )
                }
            }
        }
    }

    private fun confirmOpenIncident(incidentId: String) {
        val state = mutableState.value
        if (incidentId in state.confirmingIds || incidentId in state.confirmedIds) return
        mutableState.update {
            it.copy(confirmingIds = (it.confirmingIds + incidentId).toImmutableSet())
        }
        viewModelScope.launch {
            repository.confirmReport(incidentId)
                .onSuccess { updatedCount ->
                    mutableState.update { current ->
                        current.copy(
                            confirmingIds = (current.confirmingIds - incidentId).toImmutableSet(),
                            confirmedIds = (current.confirmedIds + incidentId).toImmutableSet(),
                            openFeed = current.openFeed.map { item ->
                                if (item.id == incidentId) {
                                    item.copy(confirmationCount = updatedCount)
                                } else {
                                    item
                                }
                            }.toImmutableList(),
                            feedbackEvent = IncidentFeedbackEvent(
                                id = feedbackIdGenerator.incrementAndGet(),
                                kind = IncidentFeedbackKind.REPORT_CONFIRMED,
                            ),
                        )
                    }
                }
                .onFailure { error ->
                    val code = mapIncidentError(error, IncidentErrorCode.LOAD_FAILED)
                    mutableState.update { current ->
                        current.copy(
                            confirmingIds = (current.confirmingIds - incidentId).toImmutableSet(),
                            feedbackEvent = IncidentFeedbackEvent(
                                id = feedbackIdGenerator.incrementAndGet(),
                                errorCode = code,
                            ),
                        )
                    }
                }
        }
    }
}

private fun IncidentsUiState.withRefreshStarted(showFullLoading: Boolean): IncidentsUiState {
    val clearMy = showFullLoading && selectedTab == IncidentTab.MY_REPORTS
    val clearOpen = showFullLoading && selectedTab == IncidentTab.CAMPUS_FEED
    return copy(
        isLoading = showFullLoading,
        isRefreshing = !showFullLoading,
        myReportsError = if (clearMy) null else myReportsError,
        openFeedError = if (clearOpen) null else openFeedError,
    )
}

private fun IncidentsUiState.withRefreshResult(
    myResult: Result<List<IncidentReport>>,
    openResult: Result<List<IncidentSummary>>,
    myFailure: Throwable?,
    openFailure: Throwable?,
): IncidentsUiState = copy(
    isLoading = false,
    isRefreshing = false,
    myReportsLoaded = myReportsLoaded || myFailure == null,
    myReportsError = myFailure?.let { mapIncidentError(it, IncidentErrorCode.LOAD_FAILED) },
    openFeedLoaded = openFeedLoaded || openFailure == null,
    openFeedError = openFailure?.let { mapIncidentError(it, IncidentErrorCode.LOAD_FAILED) },
    myReports = myResult.getOrNull()?.toImmutableList() ?: myReports,
    openFeed = openResult.getOrNull()?.toImmutableList() ?: openFeed,
)
