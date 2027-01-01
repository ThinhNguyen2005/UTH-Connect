package com.giathinh.uthconnect.presentation.rideshare.map

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.giathinh.uthconnect.BuildConfig
import com.giathinh.uthconnect.domain.model.GeoPoint
import com.giathinh.uthconnect.domain.model.RideCandidate
import com.giathinh.uthconnect.domain.model.RideDirection
import com.giathinh.uthconnect.domain.model.RideMatchEvent
import com.giathinh.uthconnect.domain.model.RideMatchStatus
import com.giathinh.uthconnect.domain.model.RideMatchSummary
import com.giathinh.uthconnect.domain.model.RidePostStatus
import com.giathinh.uthconnect.domain.model.RidePostSummary
import com.giathinh.uthconnect.domain.model.RideRole
import com.giathinh.uthconnect.domain.model.RideShareFailure
import com.giathinh.uthconnect.domain.model.RideShareRules
import com.giathinh.uthconnect.domain.model.StudentProfile
import com.giathinh.uthconnect.domain.model.UserRole
import com.giathinh.uthconnect.domain.model.UthCampus
import com.giathinh.uthconnect.domain.repository.RideRouteEstimator
import com.giathinh.uthconnect.domain.usecase.AccessStudentSessionUseCase
import com.giathinh.uthconnect.domain.usecase.rideshare.BrowseRidePostsUseCase
import com.giathinh.uthconnect.domain.usecase.rideshare.FindRideCandidatesUseCase
import com.giathinh.uthconnect.domain.usecase.rideshare.GetMyRideActivityUseCase
import com.giathinh.uthconnect.domain.usecase.rideshare.ObserveRideMatchUseCase
import com.giathinh.uthconnect.domain.usecase.rideshare.RequestRideMatchUseCase
import com.giathinh.uthconnect.domain.usecase.rideshare.RideSearchMemory
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableSet
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException
import java.time.Instant
import javax.inject.Inject

internal fun StudentProfile?.canPostRide() = this != null && uthVerified && role == UserRole.STUDENT

private fun StudentProfile?.needsStudentRole() = this != null && role != UserRole.STUDENT

// Hilt injects each use case explicitly so the ViewModel never talks to repositories directly.
@Suppress("LongParameterList")
@HiltViewModel
class RideShareMapViewModel @Inject constructor(
    private val getMyRideActivity: GetMyRideActivityUseCase,
    private val findRideCandidates: FindRideCandidatesUseCase,
    private val browseRidePosts: BrowseRidePostsUseCase,
    private val requestRideMatch: RequestRideMatchUseCase,
    private val observeRideMatch: ObserveRideMatchUseCase,
    private val routeEstimator: RideRouteEstimator,
    private val sessions: AccessStudentSessionUseCase,
    savedStateHandle: SavedStateHandle = SavedStateHandle(),
    private val memory: RideSearchMemory? = null,
) : ViewModel() {

    private var account = sessions.observe().value.profile?.studentId
    private var search = RideSearchState(account, memory)
    private val shownSuggestions = mutableSetOf<String>()
    private val _uiState = MutableStateFlow(
        RideShareMapUiState(
            isVerified = sessions.observe().value.profile.canPostRide(),
            studentRoleRequired = sessions.observe().value.profile.needsStudentRole(),
            filters = RideMapFilters(
                campus = UthCampus.entries.find { it.name == savedStateHandle.get<String>("campus") }
                    ?: UthCampus.CS1_QUANG_TRUNG,
                role = RideRole.DRIVER,
                eventStart = savedStateHandle.get<Long>("eventStart")?.takeIf { it > 0L },
            ),
        ),
    )
    val uiState: StateFlow<RideShareMapUiState> = _uiState.asStateFlow()

    private val _events = Channel<RideShareMapEvent>(Channel.BUFFERED)
    val events: Flow<RideShareMapEvent> = _events.receiveAsFlow()

    private var trackedMatches: List<RideMatchSummary> = emptyList()
    private var loadJob: Job? = null
    private var routeJob: Job? = null
    private var observeMatchesJob: Job? = null

    init {
        viewModelScope.launch {
            sessions.observe().collect { session ->
                if (account != session.profile?.studentId) {
                    account = session.profile?.studentId
                    search = RideSearchState(account, memory)
                    shownSuggestions.clear()
                    trackedMatches = emptyList()
                    observeMatchesJob?.cancel()
                    _uiState.value = RideShareMapUiState(filters = RideMapFilters(role = RideRole.DRIVER))
                    loadData()
                }
                _uiState.update {
                    val keepSamples = BuildConfig.RIDE_SAMPLE_EMAIL.equals(session.profile?.email, ignoreCase = true)
                    it.copy(
                        isVerified = session.profile.canPostRide(),
                        studentRoleRequired = session.profile.needsStudentRole(),
                        candidates = if (keepSamples) {
                            it.candidates
                        } else {
                            it.candidates.filterNot { candidate -> candidate.post.isSample }.toImmutableList()
                        },
                    )
                }
            }
        }
        loadData()
    }

    fun onAction(action: RideShareMapAction) {
        when (action) {
            RideShareMapAction.OpenFilterSheet -> _uiState.update { it.copy(isFilterSheetOpen = true) }

            RideShareMapAction.DismissFilterSheet -> _uiState.update { it.copy(isFilterSheetOpen = false) }

            RideShareMapAction.DismissSuggestion -> {
                _uiState.value.suggestion?.let { shownSuggestions += it.post.id }
                _uiState.update { it.copy(suggestion = null) }
            }

            is RideShareMapAction.ApplyFilters -> {
                search.save(action.filters)
                _uiState.update {
                    it.copy(
                        filters = action.filters,
                        isFilterSheetOpen = false,
                        mapCenter = campusGeoPoint(action.filters.campus),
                    )
                }
                loadData()
            }

            RideShareMapAction.ResetFilters -> {
                val defaults = RideMapFilters(role = _uiState.value.filters.role ?: RideRole.DRIVER)
                search.save(defaults)
                _uiState.update {
                    it.copy(filters = defaults, isFilterSheetOpen = false, mapCenter = campusGeoPoint(defaults.campus))
                }
                loadData()
            }

            else -> if (!handleMapAction(action)) handleRequestAction(action)
        }
    }

    private fun handleMapAction(action: RideShareMapAction): Boolean {
        when (action) {
            is RideShareMapAction.OpenChat -> {
                if (trackedMatches.any { it.id == action.matchId && it.status == RideMatchStatus.CONFIRMED }) {
                    _events.trySend(RideShareMapEvent.NavigateToMatch(action.matchId, chat = true))
                }
            }

            RideShareMapAction.Refresh,
            RideShareMapAction.Retry,
            -> loadData()

            is RideShareMapAction.SelectPin -> selectPin(action.postId)

            RideShareMapAction.DismissDetail -> {
                routeJob?.cancel()
                _uiState.update {
                    it.copy(selectedPostId = null, routePoints = persistentListOf(), requestError = null)
                }
            }

            RideShareMapAction.ToggleList -> _uiState.update { it.copy(isListExpanded = !it.isListExpanded) }

            RideShareMapAction.RecenterMap -> _uiState.update { state ->
                val target = state.myOpenPost?.publicLocation?.takeIf(RideShareRules::isValidCoordinate)
                    ?: campusGeoPoint(state.filters.campus)
                state.copy(mapCenter = target, recenterNonce = state.recenterNonce + 1)
            }

            else -> return false
        }
        return true
    }

    private fun handleRequestAction(action: RideShareMapAction) {
        when (action) {
            is RideShareMapAction.OpenCreatePost -> {
                if (_uiState.value.connected || _uiState.value.loadState !is RideShareMapLoadState.Content) return
                if (!_uiState.value.isVerified) {
                    _uiState.update { it.copy(showUnverifiedDialog = true) }
                } else {
                    _events.trySend(RideShareMapEvent.NavigateToCreatePost((action.role ?: _uiState.value.myRole).name))
                }
            }

            RideShareMapAction.OpenMyActivity -> _events.trySend(RideShareMapEvent.NavigateToMyActivity)

            is RideShareMapAction.OpenMatch -> _events.trySend(RideShareMapEvent.NavigateToMatch(action.matchId))

            is RideShareMapAction.ChangeRequestSeats -> {
                val maxSeats = (_uiState.value.selectedCandidate?.post?.seatsLeft ?: RideShareRules.SEATS_MAX)
                    .coerceIn(RideShareRules.SEATS_MIN, RideShareRules.SEATS_MAX)
                _uiState.update {
                    it.copy(
                        requestSeats = action.seats.coerceIn(RideShareRules.SEATS_MIN, maxSeats),
                        requestError = null,
                    )
                }
            }

            RideShareMapAction.RequestMatch -> handleRequestMatch()

            RideShareMapAction.ConfirmVerification -> {
                _uiState.update { it.copy(showUnverifiedDialog = false) }
                _events.trySend(RideShareMapEvent.NavigateToVerification)
            }

            RideShareMapAction.DismissUnverifiedDialog -> _uiState.update { it.copy(showUnverifiedDialog = false) }

            else -> Unit
        }
    }

    private fun loadData() {
        loadJob?.cancel()
        routeJob?.cancel()
        _uiState.update {
            it.copy(
                loadState = RideShareMapLoadState.Loading,
                selectedPostId = null,
                routePoints = persistentListOf(),
                suggestion = null,
                requestError = null,
            )
        }
        loadJob = viewModelScope.launch {
            val activity = getMyRideActivity().getOrElse { error ->
                _uiState.update { it.copy(loadState = RideShareMapLoadState.Error(error.toRideShareFailure())) }
                return@launch
            }
            val state = _uiState.value
            val open = activity.posts.firstOrNull { it.status == RidePostStatus.OPEN }
                ?.takeIf { state.filters.eventStart == null }
            val confirmed = activity.matches.firstOrNull { it.status == RideMatchStatus.CONFIRMED }
            val filters = search.filters(state.filters, open, activity.posts, confirmed != null)
            val center = open?.publicLocation?.takeIf(RideShareRules::isValidCoordinate)
                ?: campusGeoPoint(filters.campus)
            trackedMatches = activity.matches
            _uiState.update {
                it.withMatches(activity.matches).copy(
                    filters = filters,
                    mode = if (open == null) RideShareMapMode.BROWSE else RideShareMapMode.MATCHING,
                    myOpenPost = open.takeIf { confirmed == null },
                    ownPostIds = activity.posts.map { post -> post.id }.toImmutableSet(),
                    mapCenter = center,
                    candidates = persistentListOf(),
                    loadState = if (confirmed == null) RideShareMapLoadState.Loading else RideShareMapLoadState.Content,
                )
            }
            observeActiveMatches(activity.matches)
            if (confirmed == null) fetchCandidatesOrBrowse(open, filters)
        }
    }

    private suspend fun fetchCandidatesOrBrowse(open: RidePostSummary?, filters: RideMapFilters) {
        val result = if (open != null) {
            findRideCandidates(open)
        } else {
            browseRidePosts(filters.direction, filters.campus, filters.role).map { posts ->
                val samples = filters.sampleRides(
                    sessions.observe().value.profile?.email,
                    BuildConfig.RIDE_SAMPLE_EMAIL,
                    Instant.now(),
                )
                (posts + samples)
                    .filter { filters.includesDeparture(it.departureAt) && it.role == filters.role }
                    .map { RideCandidate(post = it) }
            }
        }
        if (_uiState.value.connected) return
        result.fold(
            onSuccess = { items ->
                _uiState.update {
                    it.withCandidates(items, shownSuggestions).copy(loadState = RideShareMapLoadState.Content)
                }
            },
            onFailure = { error ->
                _uiState.update { it.copy(loadState = RideShareMapLoadState.Error(error.toRideShareFailure())) }
            },
        )
    }

    // Only run while the finder is visible. Skip route estimates if the raw list hasn't changed.
    internal suspend fun checkSuggestions() {
        val state = _uiState.value
        val open = state.myOpenPost?.takeIf { state.canRefreshCandidates } ?: return
        val results = findRideCandidates(open)
        if (_uiState.value.myOpenPost != open || !_uiState.value.canRefreshCandidates) return
        results.onSuccess { ranked ->
            _uiState.update { it.withCandidates(ranked, shownSuggestions) }
        }.onFailure {
            if (it.toRideShareFailure() == RideShareFailure.PostNotOpen) loadData()
        }
    }

    private fun observeActiveMatches(matches: List<RideMatchSummary>) {
        observeMatchesJob?.cancel()
        val ids = matches
            .filter { it.status == RideMatchStatus.PENDING || it.status == RideMatchStatus.CONFIRMED }
            .map { it.id }
            .distinct()
        if (ids.isEmpty()) return
        observeMatchesJob = viewModelScope.launch {
            ids.forEach { matchId ->
                launch {
                    observeRideMatch(matchId).collect { event ->
                        if (event is RideMatchEvent.MatchUpdated) onMatchUpdated(event.match)
                    }
                }
            }
        }
    }

    private fun onMatchUpdated(updated: RideMatchSummary) {
        val previousActive = _uiState.value.activeMatch
        trackedMatches = trackedMatches.map { match ->
            if (match.id != updated.id) {
                match
            } else {
                match.copy(
                    status = updated.status,
                    confirmedAt = updated.confirmedAt,
                    completedAt = updated.completedAt,
                    updatedAt = updated.updatedAt,
                    chatClosesAt = updated.chatClosesAt,
                )
            }
        }
        if (updated.status == RideMatchStatus.CONFIRMED) {
            routeJob?.cancel()
            _uiState.update {
                it.withMatches(trackedMatches).copy(
                    candidates = persistentListOf(),
                    selectedPostId = null,
                    myOpenPost = null,
                    suggestion = null,
                    isFilterSheetOpen = false,
                    loadState = RideShareMapLoadState.Content,
                    routePoints = persistentListOf(),
                )
            }
            return
        }
        _uiState.update { it.withMatches(trackedMatches) }
        val wasConfirmed = previousActive?.id == updated.id && previousActive.status == RideMatchStatus.CONFIRMED
        val isTerminal = updated.status in setOf(
            RideMatchStatus.CANCELLED,
            RideMatchStatus.REJECTED,
            RideMatchStatus.COMPLETED,
        )
        if (wasConfirmed && isTerminal) loadData()
    }

    private fun selectPin(postId: String) {
        shownSuggestions += postId
        val candidate = _uiState.value.candidates.firstOrNull { it.post.id == postId } ?: return
        routeJob?.cancel()
        _uiState.update {
            it.copy(
                selectedPostId = postId,
                suggestion = null,
                requestSeats = 1,
                requestError = null,
                routePoints = persistentListOf(),
                mapCenter = candidate.post.publicLocation,
            )
        }
        val state = _uiState.value
        val openPost = state.myOpenPost
        val waypoints = if (openPost != null) {
            val origin = openPost.originCampus?.let(::campusGeoPoint) ?: openPost.publicLocation
            val destination = openPost.destinationCampus?.let(::campusGeoPoint) ?: openPost.publicLocation
            listOf(origin, candidate.post.publicLocation, destination)
        } else {
            val campus = campusGeoPoint(state.filters.campus)
            if (state.filters.direction == RideDirection.TO_CAMPUS) {
                listOf(candidate.post.publicLocation, campus)
            } else {
                listOf(campus, candidate.post.publicLocation)
            }
        }
        routeJob = viewModelScope.launch {
            val geometry = routeEstimator.fetchRouteGeometrySafely(waypoints)
            if (_uiState.value.selectedPostId == postId) {
                _uiState.update { it.copy(routePoints = geometry.toImmutableList()) }
            }
        }
    }

    private fun handleRequestMatch() {
        val state = _uiState.value
        if (state.connected) return
        val target = state.selectedCandidate?.post
        when {
            target?.isSample == true -> return

            !state.isVerified -> _uiState.update { it.copy(showUnverifiedDialog = true) }

            target != null && !state.isSendingRequest && !state.isSelectedOwnPost -> {
                _uiState.update { it.copy(isSendingRequest = true, requestError = null) }
                viewModelScope.launch {
                    requestRideMatch(target.id, state.requestSeats).fold(
                        onSuccess = { matchId ->
                            _uiState.update {
                                it.copy(
                                    isSendingRequest = false,
                                    selectedPostId = null,
                                    routePoints = persistentListOf(),
                                    requestSeats = 1,
                                )
                            }
                            _events.trySend(RideShareMapEvent.RequestSent(matchId))
                            loadData()
                        },
                        onFailure = { error ->
                            val failure = error.toRideShareFailure()
                            _uiState.update {
                                if (failure == RideShareFailure.StudentNotVerified) {
                                    it.copy(isSendingRequest = false, showUnverifiedDialog = true)
                                } else {
                                    it.copy(isSendingRequest = false, requestError = failure)
                                }
                            }
                        },
                    )
                }
            }
        }
    }
}

private suspend fun RideRouteEstimator.fetchRouteGeometrySafely(waypoints: List<GeoPoint>): List<GeoPoint> = try {
    routeGeometry(waypoints)
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (_: IOException) {
    emptyList()
} catch (_: IllegalStateException) {
    emptyList()
} catch (_: IllegalArgumentException) {
    emptyList()
}
