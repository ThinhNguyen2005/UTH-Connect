package com.giathinh.uthconnect.presentation.rideshare.map

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.giathinh.uthconnect.BuildConfig
import com.giathinh.uthconnect.domain.model.GeoPoint
import com.giathinh.uthconnect.domain.model.MyRideActivity
import com.giathinh.uthconnect.domain.model.RideCandidate
import com.giathinh.uthconnect.domain.model.RideDirection
import com.giathinh.uthconnect.domain.model.RideMatchEvent
import com.giathinh.uthconnect.domain.model.RideMatchStatus
import com.giathinh.uthconnect.domain.model.RideMatchSummary
import com.giathinh.uthconnect.domain.model.RidePostStatus
import com.giathinh.uthconnect.domain.model.RidePostSummary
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
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        RideShareMapUiState(
            isVerified = sessions.observe().value.profile.canPostRide(),
            studentRoleRequired = sessions.observe().value.profile.needsStudentRole(),
            filters = RideMapFilters(
                campus = UthCampus.entries.find { it.name == savedStateHandle.get<String>("campus") }
                    ?: UthCampus.CS1_QUANG_TRUNG,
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

            is RideShareMapAction.ApplyFilters -> {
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
                val defaults = RideMapFilters()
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
                if (!_uiState.value.isVerified) {
                    _uiState.update { it.copy(showUnverifiedDialog = true) }
                } else {
                    _events.trySend(RideShareMapEvent.NavigateToCreatePost(action.role?.name))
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

            is RideShareMapAction.ChangeRequestIntro -> _uiState.update {
                it.copy(requestIntro = action.intro.take(RideShareRules.MAX_MESSAGE_LENGTH), requestError = null)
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
                requestError = null,
            )
        }
        loadJob = viewModelScope.launch {
            val activity = getMyRideActivity().getOrElse { error ->
                _uiState.update { it.copy(loadState = RideShareMapLoadState.Error(error.toRideShareFailure())) }
                return@launch
            }
            trackedMatches = activity.matches
            val myOpenPost = activity.posts.firstOrNull { it.status == RidePostStatus.OPEN }
                ?.takeIf { _uiState.value.filters.eventStart == null }
            val isConfirmed = myOpenPost != null && activity.matches.any { match ->
                match.status == RideMatchStatus.CONFIRMED &&
                    (match.targetPostId == myOpenPost.id || match.requesterPostId == myOpenPost.id)
            }
            observeActiveMatches(activity.matches)
            val filters = _uiState.value.filters
            val center = myOpenPost?.publicLocation?.takeIf(RideShareRules::isValidCoordinate)
                ?: campusGeoPoint(filters.campus)
            if (isConfirmed) {
                _uiState.update {
                    it.copy(
                        loadState = RideShareMapLoadState.Content,
                        mode = RideShareMapMode.MATCHING,
                        myOpenPost = myOpenPost,
                        ownPostIds = activity.posts.map { post -> post.id }.toImmutableSet(),
                        candidates = persistentListOf(),
                        activeMatch = activity.matches.firstOrNull { m -> m.status == RideMatchStatus.CONFIRMED },
                        activeMatchCount = activity.matches.count { m ->
                            m.status == RideMatchStatus.PENDING || m.status == RideMatchStatus.CONFIRMED
                        },
                        mapCenter = center,
                    )
                }
            } else {
                fetchCandidatesOrBrowse(activity, myOpenPost, center, filters)
            }
        }
    }

    private suspend fun fetchCandidatesOrBrowse(
        activity: MyRideActivity,
        myOpenPost: RidePostSummary?,
        center: GeoPoint,
        filters: RideMapFilters,
    ) {
        val ownIds = activity.posts.map { it.id }.toImmutableSet()
        val activeMatch = activity.matches.firstOrNull { it.status == RideMatchStatus.CONFIRMED }
            ?: activity.matches.firstOrNull { it.status == RideMatchStatus.PENDING }
        val activeCount = activity.matches.count {
            it.status == RideMatchStatus.PENDING || it.status == RideMatchStatus.CONFIRMED
        }
        val mode = if (myOpenPost != null) RideShareMapMode.MATCHING else RideShareMapMode.BROWSE
        val result = if (myOpenPost != null) {
            findRideCandidates(myOpenPost)
        } else {
            browseRidePosts(filters.direction, filters.campus, filters.role)
                .map { posts ->
                    val samples = filters.sampleRides(
                        sessions.observe().value.profile?.email,
                        BuildConfig.RIDE_SAMPLE_EMAIL,
                        Instant.now(),
                    )
                    (posts + samples)
                        .filter { filters.includesDeparture(it.departureAt) }
                        .map { RideCandidate(post = it) }
                }
        }
        result.fold(
            onSuccess = { items ->
                _uiState.update {
                    it.copy(
                        loadState = RideShareMapLoadState.Content,
                        mode = mode,
                        myOpenPost = myOpenPost,
                        ownPostIds = ownIds,
                        candidates = items.toImmutableList(),
                        activeMatch = activeMatch,
                        activeMatchCount = activeCount,
                        mapCenter = center,
                    )
                }
            },
            onFailure = { error ->
                _uiState.update {
                    it.copy(
                        loadState = RideShareMapLoadState.Error(error.toRideShareFailure()),
                        mode = mode,
                        myOpenPost = myOpenPost,
                        ownPostIds = ownIds,
                        activeMatch = activeMatch,
                        activeMatchCount = activeCount,
                        mapCenter = center,
                    )
                }
            },
        )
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
        val currentList = trackedMatches.toMutableList()
        val idx = currentList.indexOfFirst { it.id == updated.id }
        if (idx >= 0) currentList[idx] = updated else currentList.add(updated)
        trackedMatches = currentList

        val openPost = _uiState.value.myOpenPost
        val confirmedForOpenPost = updated.status == RideMatchStatus.CONFIRMED &&
            (openPost == null || updated.targetPostId == openPost.id || updated.requesterPostId == openPost.id)
        val activeCount = currentList.count {
            it.status == RideMatchStatus.PENDING || it.status == RideMatchStatus.CONFIRMED
        }
        if (confirmedForOpenPost) {
            routeJob?.cancel()
            _uiState.update {
                it.copy(
                    candidates = persistentListOf(),
                    selectedPostId = null,
                    routePoints = persistentListOf(),
                    activeMatch = updated,
                    activeMatchCount = activeCount,
                )
            }
            return
        }
        val nextActive = currentList.firstOrNull { it.status == RideMatchStatus.CONFIRMED }
            ?: currentList.firstOrNull { it.status == RideMatchStatus.PENDING }
        _uiState.update { it.copy(activeMatch = nextActive, activeMatchCount = activeCount) }
        val wasConfirmed = previousActive?.id == updated.id && previousActive.status == RideMatchStatus.CONFIRMED
        val isTerminal = updated.status in setOf(
            RideMatchStatus.CANCELLED,
            RideMatchStatus.REJECTED,
            RideMatchStatus.COMPLETED,
        )
        if (wasConfirmed && isTerminal) loadData()
    }

    private fun selectPin(postId: String) {
        val candidate = _uiState.value.candidates.firstOrNull { it.post.id == postId } ?: return
        routeJob?.cancel()
        _uiState.update {
            it.copy(
                selectedPostId = postId,
                requestSeats = 1,
                requestIntro = "",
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
            val geometry = fetchRouteGeometrySafely(waypoints)
            if (_uiState.value.selectedPostId == postId) {
                _uiState.update { it.copy(routePoints = geometry.toImmutableList()) }
            }
        }
    }

    private suspend fun fetchRouteGeometrySafely(waypoints: List<GeoPoint>): List<GeoPoint> = try {
        routeEstimator.routeGeometry(waypoints)
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: IOException) {
        emptyList()
    } catch (_: IllegalStateException) {
        emptyList()
    } catch (_: IllegalArgumentException) {
        emptyList()
    }

    private fun handleRequestMatch() {
        val state = _uiState.value
        val target = state.selectedCandidate?.post
        when {
            target?.isSample == true -> return

            !state.isVerified -> _uiState.update { it.copy(showUnverifiedDialog = true) }

            target != null && !state.isSendingRequest && !state.isSelectedOwnPost -> {
                _uiState.update { it.copy(isSendingRequest = true, requestError = null) }
                viewModelScope.launch {
                    requestRideMatch(target.id, state.requestSeats, state.requestIntro).fold(
                        onSuccess = { matchId ->
                            _uiState.update {
                                it.copy(
                                    isSendingRequest = false,
                                    selectedPostId = null,
                                    routePoints = persistentListOf(),
                                    requestIntro = "",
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
