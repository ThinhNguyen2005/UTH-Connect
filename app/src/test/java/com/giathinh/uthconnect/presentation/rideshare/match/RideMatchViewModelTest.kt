package com.giathinh.uthconnect.presentation.rideshare.match

import androidx.lifecycle.SavedStateHandle
import com.giathinh.uthconnect.domain.model.RideDirection
import com.giathinh.uthconnect.domain.model.RideMatchDetails
import com.giathinh.uthconnect.domain.model.RideMatchEvent
import com.giathinh.uthconnect.domain.model.RideMatchStatus
import com.giathinh.uthconnect.domain.model.RideMatchSummary
import com.giathinh.uthconnect.domain.model.RideMessage
import com.giathinh.uthconnect.domain.model.RideRole
import com.giathinh.uthconnect.domain.model.RideShareException
import com.giathinh.uthconnect.domain.model.RideShareFailure
import com.giathinh.uthconnect.domain.model.UthCampus
import com.giathinh.uthconnect.domain.repository.RideShareRepository
import com.giathinh.uthconnect.domain.usecase.rideshare.BlockRideUserUseCase
import com.giathinh.uthconnect.domain.usecase.rideshare.CancelRideMatchUseCase
import com.giathinh.uthconnect.domain.usecase.rideshare.GetMyRideActivityUseCase
import com.giathinh.uthconnect.domain.usecase.rideshare.GetRideMessagesUseCase
import com.giathinh.uthconnect.domain.usecase.rideshare.ObserveRideMatchUseCase
import com.giathinh.uthconnect.domain.usecase.rideshare.ReportRideUserUseCase
import com.giathinh.uthconnect.domain.usecase.rideshare.RespondRideMatchUseCase
import com.giathinh.uthconnect.domain.usecase.rideshare.RevealRideMatchUseCase
import com.giathinh.uthconnect.domain.usecase.rideshare.SendRideMessageUseCase
import com.giathinh.uthconnect.fake.FakeRideRouteEstimator
import com.giathinh.uthconnect.fake.FakeRideShareRepository
import com.giathinh.uthconnect.testing.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class RideMatchViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val matchId = "match-1"
    private val fixedNow = Instant.parse("2026-12-31T08:00:00Z")

    private fun baseMatch(
        status: RideMatchStatus = RideMatchStatus.PENDING,
        isTargetAuthor: Boolean = true,
        chatClosesAt: Instant? = null,
    ) = RideMatchSummary(
        id = matchId,
        targetPostId = "post-1",
        requesterId = "user-req",
        targetAuthorId = "user-host",
        counterpartId = if (isTargetAuthor) "user-req" else "user-host",
        counterpartName = "Minh Khoa",
        seatsRequested = 1,
        status = status,
        chatClosesAt = chatClosesAt,
        direction = RideDirection.TO_CAMPUS,
        destinationCampus = UthCampus.CS1_QUANG_TRUNG,
        areaLabel = "Hàng Xanh",
        departureAt = Instant.parse("2026-12-31T01:30:00Z"),
        targetRole = RideRole.DRIVER,
        counterpartVerified = true,
        isTargetAuthor = isTargetAuthor,
    )

    private fun createViewModel(
        repo: RideShareRepository,
        now: Instant = fixedNow,
    ): RideMatchViewModel = RideMatchViewModel(
        savedStateHandle = SavedStateHandle(mapOf("matchId" to matchId)),
        getMyRideActivity = GetMyRideActivityUseCase(repo),
        getMessages = GetRideMessagesUseCase(repo),
        observeMatch = ObserveRideMatchUseCase(repo),
        revealMatch = RevealRideMatchUseCase(repo),
        respondMatch = RespondRideMatchUseCase(repo),
        cancelMatch = CancelRideMatchUseCase(repo),
        sendMessage = SendRideMessageUseCase(repo),
        reportUser = ReportRideUserUseCase(repo),
        blockUser = BlockRideUserUseCase(repo),
        routeEstimator = FakeRideRouteEstimator(),
        nowProvider = { now },
    )

    @Test
    fun chatFollowsConnectionAndClosesEvenWithOldGracePeriod() = runTest {
        val pending = baseMatch()
        val repo = FakeRideShareRepository().apply { myMatchesResult = Result.success(listOf(pending)) }
        val vm = createViewModel(repo)
        advanceUntilIdle()
        fun send() {
            vm.onAction(RideMatchAction.DraftMessageChanged("Xin chào"))
            vm.onAction(RideMatchAction.SendDraftMessage)
        }
        send()
        advanceUntilIdle()
        assertTrue(vm.uiState.value.isChatClosed)
        assertTrue(repo.sentMessages.isEmpty())
        repo.matchEventsFlow.emit(RideMatchEvent.MatchUpdated(pending.copy(status = RideMatchStatus.CONFIRMED)))
        advanceUntilIdle()
        assertFalse(vm.uiState.value.isChatClosed)
        send()
        advanceUntilIdle()
        assertEquals(1, repo.sentMessages.size)
        val done = pending.copy(status = RideMatchStatus.COMPLETED, chatClosesAt = fixedNow.plusSeconds(3600))
        repo.matchEventsFlow.emit(RideMatchEvent.MatchUpdated(done))
        advanceUntilIdle()
        send()
        advanceUntilIdle()
        assertTrue(vm.uiState.value.isChatClosed)
        assertEquals(1, repo.sentMessages.size)
    }

    @Test
    fun `message inserted appends sorted without duplicates across reconnect reload`() = runTest {
        val m1 = RideMessage("m1", matchId, "user-req", "Chào bạn", createdAt = fixedNow.minusSeconds(60))
        val m2 = RideMessage("m2", matchId, "user-host", "Mình tới ngay", createdAt = fixedNow.minusSeconds(30))
        val m3 = RideMessage("m3", matchId, "user-req", "Đứng cổng A nha", createdAt = fixedNow)
        val repo = FakeRideShareRepository().apply {
            myMatchesResult = Result.success(listOf(baseMatch()))
            messagesResult = Result.success(listOf(m1))
        }

        val vm = createViewModel(repo)
        advanceUntilIdle()

        // First Reconnected simulates initial subscribe and should be ignored for the banner
        repo.matchEventsFlow.emit(RideMatchEvent.Reconnected)
        repo.matchEventsFlow.emit(RideMatchEvent.MessageInserted(m3))
        repo.matchEventsFlow.emit(RideMatchEvent.MessageInserted(m2))
        repo.matchEventsFlow.emit(RideMatchEvent.MessageInserted(m2))
        advanceUntilIdle()

        assertEquals(listOf("m1", "m2", "m3"), vm.uiState.value.messages.map { it.id })
        assertFalse(vm.uiState.value.showReconnectedNotice)

        // Subsequent reconnect reloads messages containing overlapping items without duplicates
        repo.messagesResult = Result.success(listOf(m3, m1, m2))
        repo.matchEventsFlow.emit(RideMatchEvent.Reconnected)
        advanceUntilIdle()

        assertEquals(listOf("m1", "m2", "m3"), vm.uiState.value.messages.map { it.id })
        assertTrue(vm.uiState.value.showReconnectedNotice)
    }

    @Test
    fun `match updated to confirmed triggers revealMatchDetails exactly once and preserves summary`() = runTest {
        var revealCalls = 0
        val base = FakeRideShareRepository().apply {
            myMatchesResult = Result.success(listOf(baseMatch(status = RideMatchStatus.PENDING)))
        }
        val countingRepo = object : RideShareRepository by base {
            override suspend fun revealMatchDetails(matchId: String): Result<RideMatchDetails> {
                revealCalls += 1
                return Result.success(
                    RideMatchDetails(
                        exactAddress = "600 Điện Biên Phủ",
                        vehiclePlate = "59X1-123.45",
                        contactPhone = "0901234567",
                    ),
                )
            }
        }

        val vm = createViewModel(countingRepo)
        advanceUntilIdle()
        assertEquals(0, revealCalls)

        // Raw realtime row without enriched RPC fields (empty counterpartName / null direction)
        val rawUpdate = RideMatchSummary(
            id = matchId,
            targetPostId = "post-1",
            requesterId = "user-req",
            status = RideMatchStatus.CONFIRMED,
        )
        base.matchEventsFlow.emit(RideMatchEvent.MatchUpdated(rawUpdate))
        base.matchEventsFlow.emit(RideMatchEvent.MatchUpdated(rawUpdate))
        advanceUntilIdle()

        assertEquals(1, revealCalls)
        assertEquals(RideMatchStatus.CONFIRMED, vm.uiState.value.match?.status)
        assertEquals("Minh Khoa", vm.uiState.value.match?.counterpartName)
        assertTrue(vm.uiState.value.match?.isTargetAuthor == true)
        assertEquals(RideDirection.TO_CAMPUS, vm.uiState.value.match?.direction)
        assertEquals("59X1-123.45", vm.uiState.value.revealedDetails?.vehiclePlate)
    }

    @Test
    fun `accept failing with PostFull emits localized failure and refreshes status to rejected`() = runTest {
        val repo = FakeRideShareRepository().apply {
            myMatchesResult = Result.success(listOf(baseMatch(status = RideMatchStatus.PENDING)))
            respondMatchResult = Result.failure(RideShareException(RideShareFailure.PostFull))
        }

        val vm = createViewModel(repo)
        advanceUntilIdle()

        var receivedEvent: RideMatchUiEvent? = null
        val job = launch { receivedEvent = vm.events.first() }

        repo.myMatchesResult = Result.success(listOf(baseMatch(status = RideMatchStatus.REJECTED)))
        vm.onAction(RideMatchAction.AcceptMatch)
        advanceUntilIdle()
        job.join()

        assertEquals(RideMatchUiEvent.ShowFailure(RideShareFailure.PostFull), receivedEvent)
        assertEquals(RideMatchStatus.REJECTED, vm.uiState.value.match?.status)
        assertTrue(vm.uiState.value.isChatClosed)
    }

    @Test
    fun `sendMessage returning ChatRateLimited surfaces failure cleanly`() = runTest {
        val repo = FakeRideShareRepository().apply {
            myMatchesResult = Result.success(listOf(baseMatch(status = RideMatchStatus.CONFIRMED)))
            sendMessageResult = Result.failure(RideShareException(RideShareFailure.ChatRateLimited))
        }

        val vm = createViewModel(repo)
        advanceUntilIdle()

        var receivedEvent: RideMatchUiEvent? = null
        val job = launch { receivedEvent = vm.events.first() }

        vm.onAction(RideMatchAction.DraftMessageChanged("Nhắn thử"))
        vm.onAction(RideMatchAction.SendDraftMessage)
        advanceUntilIdle()
        job.join()

        assertEquals(RideMatchUiEvent.ShowFailure(RideShareFailure.ChatRateLimited), receivedEvent)
        assertEquals("Nhắn thử", vm.uiState.value.draftMessage)
        assertFalse(vm.uiState.value.isSendingMessage)
        assertFalse(vm.uiState.value.isChatClosed)
    }

    @Test
    fun `chat closes when chatClosesAt has passed`() = runTest {
        val repo = FakeRideShareRepository().apply {
            myMatchesResult = Result.success(
                listOf(baseMatch(status = RideMatchStatus.COMPLETED, chatClosesAt = fixedNow)),
            )
        }

        val vm = createViewModel(repo, now = fixedNow)
        advanceUntilIdle()

        assertTrue(vm.uiState.value.isChatClosed)
    }
}
