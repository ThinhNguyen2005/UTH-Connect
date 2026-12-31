package com.giathinh.uthconnect.presentation.rideshare.match

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.giathinh.uthconnect.domain.model.CampusReference
import com.giathinh.uthconnect.domain.model.GeoPoint
import com.giathinh.uthconnect.domain.model.RideMatchDetails
import com.giathinh.uthconnect.domain.model.RideMatchEvent
import com.giathinh.uthconnect.domain.model.RideMatchStatus
import com.giathinh.uthconnect.domain.model.RideMatchSummary
import com.giathinh.uthconnect.domain.model.RideMessage
import com.giathinh.uthconnect.domain.model.RideReportReason
import com.giathinh.uthconnect.domain.model.RideShareFailure
import com.giathinh.uthconnect.domain.model.RideShareRules
import com.giathinh.uthconnect.domain.model.ZaloLink
import com.giathinh.uthconnect.domain.repository.RideRouteEstimator
import com.giathinh.uthconnect.domain.usecase.rideshare.BlockRideUserUseCase
import com.giathinh.uthconnect.domain.usecase.rideshare.CancelRideMatchUseCase
import com.giathinh.uthconnect.domain.usecase.rideshare.CompleteRideMatchUseCase
import com.giathinh.uthconnect.domain.usecase.rideshare.GetMyRideActivityUseCase
import com.giathinh.uthconnect.domain.usecase.rideshare.GetRideMessagesUseCase
import com.giathinh.uthconnect.domain.usecase.rideshare.ObserveRideMatchUseCase
import com.giathinh.uthconnect.domain.usecase.rideshare.ReportRideUserUseCase
import com.giathinh.uthconnect.domain.usecase.rideshare.RespondRideMatchUseCase
import com.giathinh.uthconnect.domain.usecase.rideshare.RevealRideMatchUseCase
import com.giathinh.uthconnect.domain.usecase.rideshare.SendRideMessageUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException
import java.time.Instant
import javax.inject.Inject

sealed interface RideMatchUiEvent {
    data class ShowFailure(val failure: RideShareFailure) : RideMatchUiEvent
    data class OpenDirections(val location: GeoPoint?, val address: String) : RideMatchUiEvent
    data class DialPhone(val phone: String) : RideMatchUiEvent
    data class OpenZalo(val url: String) : RideMatchUiEvent
    data class CopyAddress(val address: String) : RideMatchUiEvent
    data class ShareTrip(val match: RideMatchSummary, val details: RideMatchDetails?) : RideMatchUiEvent
    data object ReportSubmitted : RideMatchUiEvent
    data object UserBlocked : RideMatchUiEvent
}

@Suppress("LongParameterList", "TooManyFunctions")
@HiltViewModel
class RideMatchViewModel internal constructor(
    savedStateHandle: SavedStateHandle,
    private val getMyRideActivity: GetMyRideActivityUseCase,
    private val getMessages: GetRideMessagesUseCase,
    private val observeMatch: ObserveRideMatchUseCase,
    private val revealMatch: RevealRideMatchUseCase,
    private val respondMatch: RespondRideMatchUseCase,
    private val cancelMatch: CancelRideMatchUseCase,
    private val completeMatch: CompleteRideMatchUseCase,
    private val sendMessage: SendRideMessageUseCase,
    private val reportUser: ReportRideUserUseCase,
    private val blockUser: BlockRideUserUseCase,
    private val routeEstimator: RideRouteEstimator,
    private val nowProvider: () -> Instant,
) : ViewModel() {

    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        getMyRideActivity: GetMyRideActivityUseCase,
        getMessages: GetRideMessagesUseCase,
        observeMatch: ObserveRideMatchUseCase,
        revealMatch: RevealRideMatchUseCase,
        respondMatch: RespondRideMatchUseCase,
        cancelMatch: CancelRideMatchUseCase,
        completeMatch: CompleteRideMatchUseCase,
        sendMessage: SendRideMessageUseCase,
        reportUser: ReportRideUserUseCase,
        blockUser: BlockRideUserUseCase,
        routeEstimator: RideRouteEstimator,
    ) : this(
        savedStateHandle = savedStateHandle,
        getMyRideActivity = getMyRideActivity,
        getMessages = getMessages,
        observeMatch = observeMatch,
        revealMatch = revealMatch,
        respondMatch = respondMatch,
        cancelMatch = cancelMatch,
        completeMatch = completeMatch,
        sendMessage = sendMessage,
        reportUser = reportUser,
        blockUser = blockUser,
        routeEstimator = routeEstimator,
        nowProvider = Instant::now,
    )

    private val matchId: String = checkNotNull(savedStateHandle["matchId"])

    private val _uiState = MutableStateFlow(RideMatchUiState())
    val uiState: StateFlow<RideMatchUiState> = _uiState.asStateFlow()

    private val _events = Channel<RideMatchUiEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    private var observeJob: Job? = null
    private var revealTriggered = false
    private var hasSeenInitialSubscribe = false
    private var chatClosedByServer = false

    init {
        loadInitial()
    }

    fun onAction(action: RideMatchAction) {
        if (handleMatchOrChatAction(action)) return
        handleContactOrSafetyAction(action)
    }

    private fun handleMatchOrChatAction(action: RideMatchAction): Boolean = when (action) {
        RideMatchAction.Retry -> {
            loadInitial()
            true
        }

        is RideMatchAction.DraftMessageChanged -> {
            onDraftChanged(action.value)
            true
        }

        RideMatchAction.SendDraftMessage -> {
            submitMessage(_uiState.value.draftMessage, quickReplyCode = null)
            true
        }

        is RideMatchAction.SendQuickReply -> {
            submitMessage(action.content, quickReplyCode = action.code)
            true
        }

        RideMatchAction.AcceptMatch -> {
            respond(accept = true)
            true
        }

        RideMatchAction.RejectMatch -> {
            respond(accept = false)
            true
        }

        RideMatchAction.CancelPendingRequest -> {
            cancel(reason = null)
            true
        }

        is RideMatchAction.ConfirmCancelMatch -> {
            cancel(reason = action.reason)
            true
        }

        RideMatchAction.CompleteMatch -> {
            complete()
            true
        }

        RideMatchAction.DismissReconnectedNotice -> {
            _uiState.update { it.copy(showReconnectedNotice = false) }
            true
        }

        else -> false
    }

    private fun handleContactOrSafetyAction(action: RideMatchAction) {
        if (handleContactAction(action)) return
        handleSafetyDialogAction(action)
    }

    private fun handleContactAction(action: RideMatchAction): Boolean = when (action) {
        RideMatchAction.OpenDirections -> {
            emitDirections()
            true
        }

        RideMatchAction.CallCounterpart -> {
            emitDial()
            true
        }

        RideMatchAction.OpenZalo -> {
            emitZalo()
            true
        }

        RideMatchAction.CopyAddress -> {
            emitCopyAddress()
            true
        }

        RideMatchAction.ShareTrip -> {
            emitShare()
            true
        }

        else -> false
    }

    private fun handleSafetyDialogAction(action: RideMatchAction) {
        when (action) {
            RideMatchAction.OpenCancelDialog -> _uiState.update { it.copy(showCancelDialog = true) }
            RideMatchAction.DismissCancelDialog -> _uiState.update { it.copy(showCancelDialog = false) }
            RideMatchAction.OpenReportDialog -> _uiState.update { it.copy(showReportDialog = true) }
            RideMatchAction.DismissReportDialog -> _uiState.update { it.copy(showReportDialog = false) }
            is RideMatchAction.SubmitReport -> submitReport(action.reason, action.details)
            RideMatchAction.OpenBlockDialog -> _uiState.update { it.copy(showBlockDialog = true) }
            RideMatchAction.DismissBlockDialog -> _uiState.update { it.copy(showBlockDialog = false) }
            RideMatchAction.ConfirmBlockUser -> blockCounterpart()
            else -> Unit
        }
    }

    private fun loadInitial() {
        _uiState.update { it.copy(isLoading = true, notFound = false, loadFailure = null) }
        viewModelScope.launch {
            val matchLoaded = refreshMatchSummary(isInitialLoad = true)
            if (matchLoaded) {
                refreshMessages()
                startObserving()
            }
        }
    }

    private suspend fun refreshMatchSummary(isInitialLoad: Boolean = false): Boolean {
        val result = getMyRideActivity()
        return result.fold(
            onSuccess = { activity ->
                val found = activity.matches.firstOrNull { it.id == matchId }
                if (found == null) {
                    _uiState.update {
                        it.copy(isLoading = false, notFound = true, loadFailure = null)
                    }
                    false
                } else {
                    applyMatchState(found)
                    true
                }
            },
            onFailure = { error ->
                val failure = error.toRideShareFailure()
                if (isInitialLoad || _uiState.value.match == null) {
                    _uiState.update { it.copy(isLoading = false, loadFailure = failure) }
                } else {
                    _events.send(RideMatchUiEvent.ShowFailure(failure))
                }
                false
            },
        )
    }

    private fun applyMatchState(updated: RideMatchSummary) {
        val merged = mergeMatch(_uiState.value.match, updated)
        val userId = resolveCurrentUserId(merged)
        val closed = isChatClosed(merged)
        _uiState.update {
            it.copy(
                isLoading = false,
                notFound = false,
                loadFailure = null,
                match = merged,
                currentUserId = userId ?: it.currentUserId,
                isChatClosed = closed,
            )
        }
        if (merged.status == RideMatchStatus.CONFIRMED || merged.status == RideMatchStatus.COMPLETED) {
            revealDetailsOnce()
        }
    }

    private suspend fun refreshMessages() {
        getMessages(matchId).onSuccess { loaded ->
            _uiState.update { state ->
                state.copy(messages = mergeMessages(state.messages, loaded))
            }
        }.onFailure { error ->
            val failure = error.toRideShareFailure()
            if (failure == RideShareFailure.ChatClosed) {
                chatClosedByServer = true
                _uiState.update { it.copy(isChatClosed = true) }
            }
        }
    }

    private fun startObserving() {
        if (observeJob?.isActive == true) return
        observeJob = viewModelScope.launch {
            observeMatch(matchId).collect { event ->
                when (event) {
                    is RideMatchEvent.MessageInserted -> _uiState.update { state ->
                        state.copy(messages = mergeMessages(state.messages, listOf(event.message)))
                    }

                    is RideMatchEvent.MatchUpdated -> applyMatchState(event.match)

                    RideMatchEvent.Reconnected -> onReconnected()
                }
            }
        }
    }

    private suspend fun onReconnected() {
        if (!hasSeenInitialSubscribe) {
            hasSeenInitialSubscribe = true
            return
        }
        refreshMatchSummary(isInitialLoad = false)
        refreshMessages()
        _uiState.update { it.copy(showReconnectedNotice = true) }
    }

    private fun revealDetailsOnce() {
        if (revealTriggered) return
        revealTriggered = true
        _uiState.update { it.copy(isLoadingDetails = true, detailsFailure = null) }
        viewModelScope.launch {
            revealMatch(matchId).fold(
                onSuccess = { details ->
                    _uiState.update {
                        it.copy(
                            isLoadingDetails = false,
                            revealedDetails = details,
                            detailsFailure = null,
                        )
                    }
                    loadRouteGeometry(details.exactLocation)
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            isLoadingDetails = false,
                            detailsFailure = error.toRideShareFailure(),
                        )
                    }
                },
            )
        }
    }

    private fun loadRouteGeometry(exactLocation: GeoPoint?) {
        val match = _uiState.value.match
        val campus = match?.destinationCampus ?: match?.originCampus
        if (campus != null && exactLocation != null && RideShareRules.isValidCoordinate(exactLocation)) {
            val (campusLat, campusLng) = CampusReference.of(campus)
            val campusPoint = GeoPoint(latitude = campusLat, longitude = campusLng)
            viewModelScope.launch {
                val points = fetchRoutePointsOrEmpty(exactLocation, campusPoint)
                val resolved = if (points.size >= 2) points else listOf(exactLocation, campusPoint)
                _uiState.update { it.copy(routeGeometry = resolved.toImmutableList()) }
            }
        }
    }

    private suspend fun fetchRoutePointsOrEmpty(
        origin: GeoPoint,
        destination: GeoPoint,
    ): List<GeoPoint> = try {
        routeEstimator.routeGeometry(listOf(origin, destination))
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: IOException) {
        emptyList()
    } catch (_: IllegalStateException) {
        emptyList()
    } catch (_: IllegalArgumentException) {
        emptyList()
    }

    private fun onDraftChanged(value: String) {
        val capped = value.take(RideShareRules.MAX_MESSAGE_LENGTH)
        _uiState.update { it.copy(draftMessage = capped) }
    }

    private fun submitMessage(content: String, quickReplyCode: String?) {
        val state = _uiState.value
        if (state.isSendingMessage || state.isChatClosed || content.isBlank()) return
        _uiState.update { it.copy(isSendingMessage = true) }
        viewModelScope.launch {
            sendMessage(matchId, content, quickReplyCode).fold(
                onSuccess = {
                    if (quickReplyCode == null) {
                        _uiState.update { it.copy(draftMessage = "", isSendingMessage = false) }
                    } else {
                        _uiState.update { it.copy(isSendingMessage = false) }
                    }
                    refreshMessages()
                },
                onFailure = { error ->
                    val failure = error.toRideShareFailure()
                    if (failure == RideShareFailure.ChatClosed) {
                        chatClosedByServer = true
                        _uiState.update { it.copy(isSendingMessage = false, isChatClosed = true) }
                    } else {
                        _uiState.update { it.copy(isSendingMessage = false) }
                    }
                    _events.send(RideMatchUiEvent.ShowFailure(failure))
                },
            )
        }
    }

    private fun respond(accept: Boolean) {
        if (_uiState.value.isSubmittingAction) return
        _uiState.update { it.copy(isSubmittingAction = true) }
        viewModelScope.launch {
            respondMatch(matchId, accept).fold(
                onSuccess = {
                    _uiState.update { it.copy(isSubmittingAction = false) }
                    refreshMatchSummary()
                },
                onFailure = { error ->
                    val failure = error.toRideShareFailure()
                    _uiState.update { it.copy(isSubmittingAction = false) }
                    _events.send(RideMatchUiEvent.ShowFailure(failure))
                    if (failure == RideShareFailure.PostFull || failure == RideShareFailure.MatchNotPending) {
                        refreshMatchSummary()
                    }
                },
            )
        }
    }

    private fun cancel(reason: String?) {
        if (_uiState.value.isSubmittingAction) return
        _uiState.update { it.copy(isSubmittingAction = true, showCancelDialog = false) }
        viewModelScope.launch {
            cancelMatch(matchId, reason).fold(
                onSuccess = {
                    _uiState.update { it.copy(isSubmittingAction = false) }
                    refreshMatchSummary()
                },
                onFailure = { error ->
                    _uiState.update { it.copy(isSubmittingAction = false) }
                    _events.send(RideMatchUiEvent.ShowFailure(error.toRideShareFailure()))
                },
            )
        }
    }

    private fun complete() {
        if (_uiState.value.isSubmittingAction) return
        _uiState.update { it.copy(isSubmittingAction = true) }
        viewModelScope.launch {
            completeMatch(matchId).fold(
                onSuccess = {
                    _uiState.update { it.copy(isSubmittingAction = false) }
                    refreshMatchSummary()
                },
                onFailure = { error ->
                    _uiState.update { it.copy(isSubmittingAction = false) }
                    _events.send(RideMatchUiEvent.ShowFailure(error.toRideShareFailure()))
                },
            )
        }
    }

    private fun submitReport(reason: RideReportReason, details: String) {
        val reportedId = _uiState.value.match?.counterpartId?.takeIf { it.isNotBlank() } ?: return
        val postId = _uiState.value.match?.targetPostId
        _uiState.update { it.copy(showReportDialog = false, isSubmittingAction = true) }
        viewModelScope.launch {
            reportUser(
                reportedUserId = reportedId,
                reason = reason,
                postId = postId,
                matchId = matchId,
                details = details,
            ).fold(
                onSuccess = {
                    _uiState.update { it.copy(isSubmittingAction = false) }
                    _events.send(RideMatchUiEvent.ReportSubmitted)
                },
                onFailure = { error ->
                    _uiState.update { it.copy(isSubmittingAction = false) }
                    _events.send(RideMatchUiEvent.ShowFailure(error.toRideShareFailure()))
                },
            )
        }
    }

    private fun blockCounterpart() {
        val counterpartId = _uiState.value.match?.counterpartId?.takeIf { it.isNotBlank() } ?: return
        _uiState.update { it.copy(showBlockDialog = false, isSubmittingAction = true) }
        viewModelScope.launch {
            blockUser(counterpartId).fold(
                onSuccess = {
                    _uiState.update { it.copy(isSubmittingAction = false) }
                    _events.send(RideMatchUiEvent.UserBlocked)
                },
                onFailure = { error ->
                    _uiState.update { it.copy(isSubmittingAction = false) }
                    _events.send(RideMatchUiEvent.ShowFailure(error.toRideShareFailure()))
                },
            )
        }
    }

    private fun emitDirections() {
        val details = _uiState.value.revealedDetails ?: return
        if (details.exactLocation == null && details.exactAddress.isBlank()) return
        viewModelScope.launch {
            _events.send(RideMatchUiEvent.OpenDirections(details.exactLocation, details.exactAddress))
        }
    }

    private fun emitDial() {
        val phone = _uiState.value.revealedDetails?.contactPhone?.takeIf { it.isNotBlank() } ?: return
        viewModelScope.launch { _events.send(RideMatchUiEvent.DialPhone(phone)) }
    }

    private fun emitZalo() {
        val url = _uiState.value.validZaloUrl ?: return
        if (!ZaloLink.isValid(url)) return
        viewModelScope.launch { _events.send(RideMatchUiEvent.OpenZalo(url)) }
    }

    private fun emitCopyAddress() {
        val address = _uiState.value.revealedDetails?.exactAddress?.takeIf { it.isNotBlank() } ?: return
        viewModelScope.launch { _events.send(RideMatchUiEvent.CopyAddress(address)) }
    }

    private fun emitShare() {
        val match = _uiState.value.match ?: return
        if (!_uiState.value.canShareTrip) return
        viewModelScope.launch {
            _events.send(RideMatchUiEvent.ShareTrip(match, _uiState.value.revealedDetails))
        }
    }

    private fun isChatClosed(match: RideMatchSummary): Boolean {
        val closesAt = match.chatClosesAt
        val pastCloseTime = closesAt != null && !nowProvider().isBefore(closesAt)
        val isTerminalStatus = match.status == RideMatchStatus.REJECTED ||
            match.status == RideMatchStatus.CANCELLED
        return chatClosedByServer || pastCloseTime || isTerminalStatus
    }

    private fun resolveCurrentUserId(match: RideMatchSummary): String? = if (match.isTargetAuthor) {
        match.targetAuthorId?.takeIf { it.isNotBlank() }
    } else {
        match.requesterId.takeIf { it.isNotBlank() }
    }

    private fun mergeMatch(current: RideMatchSummary?, incoming: RideMatchSummary): RideMatchSummary {
        if (current == null) return incoming
        return incoming.copy(
            counterpartId = incoming.counterpartId.ifBlank { current.counterpartId },
            counterpartName = incoming.counterpartName.ifBlank { current.counterpartName },
            counterpartAvatarUrl = incoming.counterpartAvatarUrl ?: current.counterpartAvatarUrl,
            targetAuthorId = incoming.targetAuthorId ?: current.targetAuthorId,
            direction = incoming.direction ?: current.direction,
            originCampus = incoming.originCampus ?: current.originCampus,
            destinationCampus = incoming.destinationCampus ?: current.destinationCampus,
            areaLabel = incoming.areaLabel.ifBlank { current.areaLabel },
            departureAt = incoming.departureAt ?: current.departureAt,
            targetRole = incoming.targetRole ?: current.targetRole,
            counterpartVerified = incoming.counterpartVerified || current.counterpartVerified,
            isTargetAuthor = if (incoming.targetAuthorId != null) incoming.isTargetAuthor else current.isTargetAuthor,
        )
    }

    private fun mergeMessages(
        existing: ImmutableList<RideMessage>,
        incoming: List<RideMessage>,
    ): ImmutableList<RideMessage> = (existing + incoming)
        .distinctBy { it.id }
        .sortedWith(compareBy<RideMessage>({ it.createdAt }, { it.id }))
        .toImmutableList()
}
