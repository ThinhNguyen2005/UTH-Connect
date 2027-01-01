package com.giathinh.uthconnect.presentation.rideshare.map

import androidx.lifecycle.SavedStateHandle
import com.giathinh.uthconnect.domain.model.DetourEstimate
import com.giathinh.uthconnect.domain.model.GeoPoint
import com.giathinh.uthconnect.domain.model.RideAuthorSummary
import com.giathinh.uthconnect.domain.model.RideCandidate
import com.giathinh.uthconnect.domain.model.RideCost
import com.giathinh.uthconnect.domain.model.RideDirection
import com.giathinh.uthconnect.domain.model.RideMatchEvent
import com.giathinh.uthconnect.domain.model.RideMatchStatus
import com.giathinh.uthconnect.domain.model.RideMatchSummary
import com.giathinh.uthconnect.domain.model.RidePostStatus
import com.giathinh.uthconnect.domain.model.RidePostSummary
import com.giathinh.uthconnect.domain.model.RideRole
import com.giathinh.uthconnect.domain.model.RideShareException
import com.giathinh.uthconnect.domain.model.RideShareFailure
import com.giathinh.uthconnect.domain.model.StudentProfile
import com.giathinh.uthconnect.domain.model.UserRole
import com.giathinh.uthconnect.domain.model.UthCampus
import com.giathinh.uthconnect.domain.repository.SessionRepository
import com.giathinh.uthconnect.domain.repository.StudentSession
import com.giathinh.uthconnect.domain.usecase.AccessStudentSessionUseCase
import com.giathinh.uthconnect.domain.usecase.rideshare.BrowseRidePostsUseCase
import com.giathinh.uthconnect.domain.usecase.rideshare.FindRideCandidatesUseCase
import com.giathinh.uthconnect.domain.usecase.rideshare.GetMyRideActivityUseCase
import com.giathinh.uthconnect.domain.usecase.rideshare.ObserveRideMatchUseCase
import com.giathinh.uthconnect.domain.usecase.rideshare.RequestRideMatchUseCase
import com.giathinh.uthconnect.domain.usecase.rideshare.RideSearch
import com.giathinh.uthconnect.domain.usecase.rideshare.RideSearchMemory
import com.giathinh.uthconnect.fake.FakeRideRouteEstimator
import com.giathinh.uthconnect.fake.FakeRideShareRepository
import com.giathinh.uthconnect.presentation.rideshare.RideAlertViewModel
import com.giathinh.uthconnect.testing.MainDispatcherRule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class RideShareMapViewModelTest {

    private val mainDispatcher = UnconfinedTestDispatcher()

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule(mainDispatcher)

    @Test
    fun noOpenPost_callsBrowsePostsAndNotCandidatesFor() = runTest {
        val repo = FakeRideShareRepository().apply {
            myPostsResult = Result.success(emptyList())
            browsePostsResult = Result.success(listOf(samplePost(id = "browse-1", role = RideRole.DRIVER)))
        }
        val viewModel = createViewModel(repo = repo)

        val state = viewModel.uiState.value
        assertEquals(RideShareMapMode.BROWSE, state.mode)
        assertEquals(RideShareMapLoadState.Content, state.loadState)
        assertEquals(listOf("browse-1"), state.candidates.map { it.post.id })
        assertTrue(repo.requestedCandidatesFor.isEmpty())
    }

    @Test
    fun openPost_callsCandidatesForAndReturnsRankedList() = runTest {
        val myPost = samplePost(
            id = "my-open-1",
            role = RideRole.DRIVER,
            location = GeoPoint(10.8000, 106.7100),
        )
        val closeCandidate = RideCandidate(
            post = samplePost(id = "cand-close", role = RideRole.PASSENGER, location = GeoPoint(10.8020, 106.7120)),
            crossTrackM = 120,
            timeGapMin = 2,
        )
        val farCandidate = RideCandidate(
            post = samplePost(id = "cand-far", role = RideRole.PASSENGER, location = GeoPoint(10.8300, 106.7400)),
            crossTrackM = 2500,
            timeGapMin = 20,
        )
        val repo = FakeRideShareRepository().apply {
            myPostsResult = Result.success(listOf(myPost))
            candidatesResult = Result.success(listOf(farCandidate, closeCandidate))
        }
        val estimator = FakeRideRouteEstimator(
            detourHandler = { _, _, via ->
                if (via == closeCandidate.post.publicLocation) {
                    DetourEstimate(extraMeters = 250, extraMinutes = 1, isEstimateFallback = false)
                } else {
                    DetourEstimate(extraMeters = 3200, extraMinutes = 12, isEstimateFallback = false)
                }
            },
        )
        val viewModel = createViewModel(repo = repo, estimator = estimator)

        val state = viewModel.uiState.value
        assertEquals(RideShareMapMode.MATCHING, state.mode)
        assertEquals(listOf("my-open-1"), repo.requestedCandidatesFor)
        assertEquals(listOf("cand-close", "cand-far"), state.candidates.map { it.post.id })
        assertEquals(250, state.candidates.first().estimate?.extraMeters)
    }

    @Test
    fun loadingState_isDistinctFromEmptyState() = runTest {
        val testDispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(testDispatcher)
        try {
            val repo = FakeRideShareRepository().apply {
                myPostsResult = Result.success(emptyList())
                browsePostsResult = Result.success(emptyList())
            }
            val viewModel = createViewModel(repo = repo)

            assertEquals(RideShareMapLoadState.Loading, viewModel.uiState.value.loadState)
            assertFalse(viewModel.uiState.value.isEmpty)

            advanceUntilIdle()

            assertEquals(RideShareMapLoadState.Content, viewModel.uiState.value.loadState)
            assertTrue(viewModel.uiState.value.isEmpty)
        } finally {
            Dispatchers.setMain(mainDispatcher)
        }
    }

    @Test
    fun networkError_showsErrorAndRetryRecovers() = runTest {
        val repo = FakeRideShareRepository().apply {
            myPostsResult = Result.success(emptyList())
            browsePostsResult = Result.failure(RideShareException(RideShareFailure.Network))
        }
        val viewModel = createViewModel(repo = repo)

        assertEquals(
            RideShareMapLoadState.Error(RideShareFailure.Network),
            viewModel.uiState.value.loadState,
        )

        repo.browsePostsResult = Result.success(listOf(samplePost(id = "recovered-1", role = RideRole.DRIVER)))
        viewModel.onAction(RideShareMapAction.Retry)

        assertEquals(RideShareMapLoadState.Content, viewModel.uiState.value.loadState)
        assertEquals(listOf("recovered-1"), viewModel.uiState.value.candidates.map { it.post.id })
    }

    @Test
    fun unverifiedUser_requestMatch_emitsNavigateToVerificationWithoutCallingRepo() = runTest {
        val repo = FakeRideShareRepository().apply {
            browsePostsResult = Result.success(listOf(samplePost(id = "target-1", role = RideRole.DRIVER)))
        }
        val viewModel = createViewModel(repo = repo, verified = false)
        viewModel.onAction(RideShareMapAction.SelectPin("target-1"))

        val eventDeferred = mutableListOf<RideShareMapEvent>()
        val collectJob = launch {
            eventDeferred += viewModel.events.first()
        }

        viewModel.onAction(RideShareMapAction.RequestMatch)
        assertTrue(viewModel.uiState.value.showUnverifiedDialog)
        assertTrue(repo.matchRequests.isEmpty())

        viewModel.onAction(RideShareMapAction.ConfirmVerification)
        collectJob.join()

        assertEquals(listOf(RideShareMapEvent.NavigateToVerification), eventDeferred)
        assertTrue(repo.matchRequests.isEmpty())
    }

    @Test
    fun realtimeMatchConfirmed_hidesCandidatesAndShowsActiveMatchBanner() = runTest {
        val myPost = samplePost(id = "my-post-1", role = RideRole.DRIVER)
        val pendingMatch = RideMatchSummary(
            id = "match-1",
            targetPostId = "my-post-1",
            requesterId = "other-user",
            counterpartName = "Thảo Vy",
            status = RideMatchStatus.PENDING,
        )
        val repo = FakeRideShareRepository().apply {
            myPostsResult = Result.success(listOf(myPost))
            myMatchesResult = Result.success(listOf(pendingMatch))
            candidatesResult = Result.success(
                listOf(RideCandidate(post = samplePost(id = "cand-1", role = RideRole.PASSENGER))),
            )
        }
        val viewModel = createViewModel(repo = repo)
        assertEquals(1, viewModel.uiState.value.candidates.size)

        val confirmedMatch = pendingMatch.copy(status = RideMatchStatus.CONFIRMED)
        repo.matchEventsFlow.emit(RideMatchEvent.MatchUpdated(confirmedMatch))

        val state = viewModel.uiState.value
        assertTrue(state.candidates.isEmpty())
        assertEquals(confirmedMatch, state.activeMatch)
        assertEquals(1, state.activeMatchCount)
    }

    @Test
    fun eventNavigationBrowsesTheRequestedCampusEvenWithAnUnrelatedOpenPost() = runTest {
        val start = Instant.now().plusSeconds(7200)
        val driver = samplePost("early", RideRole.DRIVER).copy(
            departureAt = start.minusSeconds(3600),
            destinationCampus = UthCampus.CS3_TO_KY,
        )
        val repo = FakeRideShareRepository().apply {
            myPostsResult = Result.success(listOf(samplePost("own", RideRole.PASSENGER)))
            browsePostsResult = Result.success(listOf(driver, driver.copy(id = "late", departureAt = start)))
        }
        val args = SavedStateHandle(mapOf("campus" to UthCampus.CS3_TO_KY.name, "eventStart" to start.toEpochMilli()))
        val viewModel = createViewModel(repo, args = args)
        val state = viewModel.uiState.value
        assertEquals(UthCampus.CS3_TO_KY, state.filters.campus)
        assertEquals(listOf("early"), state.candidates.map { it.post.id })
        assertTrue(repo.requestedCandidatesFor.isEmpty())
        viewModel.onAction(RideShareMapAction.ResetFilters)
        assertEquals(null, viewModel.uiState.value.filters.eventStart)
        assertEquals(listOf("own"), repo.requestedCandidatesFor.toList())
    }

    @Test
    fun verifiedAdmin_seesStudentRoleRequirementWhenPosting() = runTest {
        val viewModel = createViewModel(FakeRideShareRepository(), role = UserRole.ADMIN)
        viewModel.onAction(RideShareMapAction.OpenCreatePost())
        val state = viewModel.uiState.value
        assertTrue(state.showUnverifiedDialog)
        assertTrue(state.studentRoleRequired)
        assertFalse(state.isVerified)
    }

    @Test
    fun refreshAfterPosting_entersMatchingMode() = runTest {
        val repo = FakeRideShareRepository()
        val viewModel = createViewModel(repo)
        repo.myPostsResult = Result.success(listOf(samplePost("new", RideRole.DRIVER)))
        viewModel.onAction(RideShareMapAction.Refresh)
        assertEquals("new", viewModel.uiState.value.myOpenPost?.id)
        assertEquals(RideShareMapMode.MATCHING, viewModel.uiState.value.mode)
    }

    @Test
    fun samples_requireOptInAndOnlyAppearForTheConfiguredAccountAndRoute() {
        val now = Instant.parse("2026-12-31T08:00:00Z")
        val email = "demo@example.com"
        val filters = RideMapFilters()
        assertTrue(filters.sampleRides(email, "", now).isEmpty())
        assertTrue(filters.sampleRides(null, email, now).isEmpty())
        assertTrue(filters.sampleRides("other@example.com", email, now).isEmpty())
        assertTrue(filters.copy(eventStart = 1L).sampleRides(email, email, now).isEmpty())
        assertTrue(filters.copy(campus = UthCampus.CS2_THU_DUC).sampleRides(email, email, now).isEmpty())
        assertTrue(filters.copy(direction = RideDirection.FROM_CAMPUS).sampleRides(email, email, now).isEmpty())
        val samples = filters.sampleRides(email.uppercase(), email, now)
        assertEquals(listOf(1800L, 3600L, 5400L), samples.map { it.departureAt.epochSecond - now.epochSecond })
        assertTrue(samples.all { it.isSample && it.areaLabel.startsWith("[DEMO]") })
        assertEquals(1, filters.copy(role = RideRole.PASSENGER).sampleRides(email, email, now).size)
    }

    @Test
    fun confirmationLocksBothRolesEvenWhenNoOpenPostOrEventLink() = runTest {
        for (isOwner in listOf(true, false)) {
            val confirmed = RideMatchSummary(
                id = "receipt",
                targetPostId = "full-car",
                requesterId = "requester",
                isTargetAuthor = isOwner,
                status = RideMatchStatus.CONFIRMED,
            )
            val repo = FakeRideShareRepository().apply {
                myMatchesResult = Result.success(listOf(confirmed))
                if (isOwner) {
                    myPostsResult = Result.success(
                        listOf(samplePost("full-car", RideRole.DRIVER).copy(status = RidePostStatus.MATCHED)),
                    )
                }
            }
            val vm = createViewModel(repo, args = SavedStateHandle(mapOf("eventStart" to 1L)))
            assertTrue(vm.uiState.value.connected)
            assertTrue(vm.uiState.value.candidates.isEmpty())
            vm.onAction(RideShareMapAction.OpenCreatePost(RideRole.PASSENGER))
            vm.onAction(RideShareMapAction.OpenChat(confirmed.id))
            assertEquals(RideShareMapEvent.NavigateToMatch(confirmed.id, chat = true), vm.events.first())
            repo.myMatchesResult = Result.success(listOf(confirmed.copy(status = RideMatchStatus.COMPLETED)))
            vm.onAction(RideShareMapAction.Refresh)
            assertFalse(vm.uiState.value.connected)
            vm.onAction(RideShareMapAction.OpenCreatePost(RideRole.DRIVER))
            assertEquals(RideShareMapEvent.NavigateToCreatePost("DRIVER"), vm.events.first())
        }
    }

    @Test
    fun newPassengerAppearsOnceAndDoesNotDisplaceIncomingRequest() = runTest {
        val repo = FakeRideShareRepository().apply {
            myPostsResult = Result.success(listOf(samplePost("own", RideRole.DRIVER)))
        }
        val vm = createViewModel(repo)
        assertEquals(null, vm.uiState.value.suggestion)
        val near = RideCandidate(samplePost("near", RideRole.PASSENGER))
        val far = RideCandidate(samplePost("far", RideRole.PASSENGER, GeoPoint(10.81, 106.72)))
        repo.candidatesResult = Result.success(listOf(far, near))
        vm.checkSuggestions()
        assertEquals("near", vm.uiState.value.suggestion?.post?.id)
        vm.onAction(RideShareMapAction.DismissSuggestion)
        vm.checkSuggestions()
        assertEquals(null, vm.uiState.value.suggestion)
        repo.myMatchesResult = Result.success(
            listOf(RideMatchSummary("invite", "own", "other", status = RideMatchStatus.PENDING, isTargetAuthor = true)),
        )
        repo.candidatesResult = Result.success(listOf(far))
        vm.onAction(RideShareMapAction.Refresh)
        assertEquals(null, vm.uiState.value.suggestion)
        assertEquals("invite", vm.uiState.value.activeMatch?.id)
    }

    @Test
    fun searchRemembersAccountAndRouteWithoutLearningTemporaryEvent() {
        val saved = mutableMapOf<String, RideSearch>()
        val memory = object : RideSearchMemory {
            override fun recall(account: String) = saved[account]
            override fun remember(account: String, search: RideSearch) {
                saved[account] = search
            }
        }
        val filters = RideMapFilters(RideDirection.FROM_CAMPUS, UthCampus.CS2_THU_DUC, RideRole.DRIVER)
        val first = RideSearchState("one", memory)
        first.save(filters)
        first.save(RideMapFilters(eventStart = 1))
        fun restore(id: String) = RideSearchState(id, memory).filters(RideMapFilters(), null, emptyList(), false)
        assertEquals(filters, restore("one"))
        assertEquals(RideMapFilters(), restore("two"))
        val previous = samplePost("last", RideRole.DRIVER).copy(status = RidePostStatus.COMPLETED)
        val next = RideSearchState("two", memory).filters(RideMapFilters(), null, listOf(previous), false)
        assertEquals(RideRole.PASSENGER, next.role)
    }

    @Test
    fun incomingAndAcceptedRequestsNotifyOnlyTheirRecipientOnce() = runTest {
        val user = StudentProfile("1", "student@ut.edu.vn", "An", "A", "B", "C", uthVerified = true)
        val repo = FakeRideShareRepository()
        val vm = RideAlertViewModel(
            AccessStudentSessionUseCase(FakeSessionRepository(user)),
            ObserveRideMatchUseCase(repo),
        )
        val job = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.watch("account") {} }
        val sent = RideMatchSummary("sent", "car", "self", status = RideMatchStatus.PENDING)
        val received = sent.copy(id = "received", isTargetAuthor = true)
        suspend fun notify(vararg items: RideMatchSummary) {
            repo.myMatchesResult = Result.success(items.toList())
            repo.inboxEvents.emit(Unit)
            runCurrent()
        }
        runCurrent()
        notify(sent)
        assertEquals(null, vm.current.value)
        notify(sent, received)
        assertEquals(received, vm.current.value)
        vm.dismiss()
        notify(received)
        assertEquals(null, vm.current.value)
        notify(sent.copy(status = RideMatchStatus.CONFIRMED))
        assertEquals("sent", vm.current.value?.id)
        notify(sent.copy(status = RideMatchStatus.COMPLETED))
        assertEquals(null, vm.current.value)
        job.cancel()
    }

    private fun createViewModel(
        repo: FakeRideShareRepository,
        estimator: FakeRideRouteEstimator = FakeRideRouteEstimator(),
        verified: Boolean = true,
        args: SavedStateHandle = SavedStateHandle(),
        role: UserRole = UserRole.STUDENT,
    ): RideShareMapViewModel {
        val profile = StudentProfile(
            studentId = "2251120001",
            email = "sv@ut.edu.vn",
            displayName = "Nguyễn Văn A",
            className = "CN22",
            major = "CNTT",
            faculty = "CNTT",
            phoneNumber = "0901234567",
            uthVerified = verified,
            role = role,
        )
        val sessionRepo = FakeSessionRepository(profile)
        return RideShareMapViewModel(
            getMyRideActivity = GetMyRideActivityUseCase(repo),
            findRideCandidates = FindRideCandidatesUseCase(repo, estimator),
            browseRidePosts = BrowseRidePostsUseCase(repo),
            requestRideMatch = RequestRideMatchUseCase(repo),
            observeRideMatch = ObserveRideMatchUseCase(repo),
            routeEstimator = estimator,
            sessions = AccessStudentSessionUseCase(sessionRepo),
            savedStateHandle = args,
        )
    }

    private fun samplePost(
        id: String,
        role: RideRole,
        location: GeoPoint = GeoPoint(10.8021, 106.7125),
    ) = RidePostSummary(
        id = id,
        author = RideAuthorSummary(id = "author-$id", displayName = "Sinh viên $id", studentVerified = true),
        role = role,
        direction = RideDirection.TO_CAMPUS,
        destinationCampus = UthCampus.CS1_QUANG_TRUNG,
        publicLocation = location,
        areaLabel = "Hàng Xanh",
        departureAt = Instant.parse("2026-12-31T08:00:00Z"),
        seatsLeft = 2,
        seatsTotal = 2,
        cost = RideCost.FREE,
        status = RidePostStatus.OPEN,
    )

    private class FakeSessionRepository(profile: StudentProfile?) : SessionRepository {
        override val session = MutableStateFlow(StudentSession(isRestoring = false, profile = profile))
        override suspend fun start(profile: StudentProfile, remember: Boolean) = Unit
        override suspend fun restore() = Unit
        override suspend fun updateProfile(profile: StudentProfile) {
            session.value = StudentSession(isRestoring = false, profile = profile)
        }

        override suspend fun signOut() = Unit
    }
}
