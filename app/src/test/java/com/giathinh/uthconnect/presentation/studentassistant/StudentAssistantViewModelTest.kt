package com.giathinh.uthconnect.presentation.studentassistant

import androidx.lifecycle.ViewModelStore
import com.giathinh.uthconnect.domain.model.AppSettings
import com.giathinh.uthconnect.domain.model.StudentAssistantError
import com.giathinh.uthconnect.domain.model.StudentAssistantFailure
import com.giathinh.uthconnect.domain.model.StudentAssistantMessageCode
import com.giathinh.uthconnect.domain.model.StudentAssistantRequest
import com.giathinh.uthconnect.domain.model.StudentAssistantResponse
import com.giathinh.uthconnect.domain.model.StudentAssistantStatus
import com.giathinh.uthconnect.domain.model.StudentAssistantTopic
import com.giathinh.uthconnect.domain.model.StudentProfile
import com.giathinh.uthconnect.domain.model.ThemeMode
import com.giathinh.uthconnect.domain.repository.SessionRepository
import com.giathinh.uthconnect.domain.repository.SettingsRepository
import com.giathinh.uthconnect.domain.repository.StudentAssistantRepository
import com.giathinh.uthconnect.domain.repository.StudentSession
import com.giathinh.uthconnect.domain.usecase.GetSettingsUseCase
import com.giathinh.uthconnect.domain.usecase.SearchStudentAssistantUseCase
import com.giathinh.uthconnect.testing.MainDispatcherRule
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class StudentAssistantViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun `submit trims question uses app locale and accepts one response`() = runTest {
        val repository = FakeAssistantRepository { successResponse(it.requestId) }
        val viewModel = viewModel(repository, settings = FakeSettingsRepository(AppSettings(languageTag = "en")))
        val collecting = collectUiState(viewModel)
        viewModel.onAction(StudentAssistantAction.QuestionChanged("  tìm phòng  "))
        viewModel.onAction(StudentAssistantAction.Submit)
        advanceUntilIdle()

        assertEquals("tìm phòng", repository.requests.single().question)
        assertEquals("en", repository.requests.single().locale.wireValue)
        assertEquals("tìm phòng", viewModel.uiState.value.submittedQuestion)
        assertEquals("", viewModel.uiState.value.draftQuestion)
        assertEquals("EXACT_MATCH", viewModel.uiState.value.response?.status?.name)
        collecting.cancel()
    }

    @Test
    fun `AI availability does not overwrite explicit consent and defaults off`() = runTest {
        val repository = FakeAssistantRepository { successResponse(it.requestId) }
        val aiModeState = StudentAssistantAiModeState()
        val viewModel = viewModel(repository, aiModeState = aiModeState)
        val collecting = collectUiState(viewModel)
        assertFalse(viewModel.uiState.value.groqConsent)
        assertFalse(viewModel.uiState.value.viettelConsent)
        viewModel.onAction(StudentAssistantAction.GroqConsentChanged(true))
        viewModel.onAction(StudentAssistantAction.QuestionChanged("find a room"))
        viewModel.onAction(StudentAssistantAction.Submit)
        advanceUntilIdle()
        assertTrue(repository.requests.last().groqConsent)

        // Live Firebase Remote Config stream flips false while screen is already open (no Route recomposition needed).
        aiModeState.update(false)
        runCurrent()
        assertTrue(viewModel.uiState.value.groqConsent)
        assertFalse(viewModel.uiState.value.aiAvailable)
        viewModel.onAction(StudentAssistantAction.QuestionChanged("find a book"))
        viewModel.onAction(StudentAssistantAction.Submit)
        advanceUntilIdle()
        assertFalse(repository.requests.last().groqConsent)

        // Clear (+) must retain the active Remote Config AI state.
        viewModel.onAction(StudentAssistantAction.Clear)
        assertTrue(viewModel.uiState.value.groqConsent)
        assertFalse(viewModel.uiState.value.aiAvailable)
        viewModel.onAction(StudentAssistantAction.QuestionChanged("find an event"))
        viewModel.onAction(StudentAssistantAction.Submit)
        advanceUntilIdle()
        assertFalse(repository.requests.last().groqConsent)
        collecting.cancel()
    }

    @Test
    fun `v2 context is forwarded only after submitting selected follow up`() = runTest {
        val v2Context = "v2.${System.currentTimeMillis() + 120_000}.eyJ2ZXJzaW9uIjoyfQ.signature"
        val repository = FakeAssistantRepository { request ->
            successResponse(request.requestId, context = v2Context)
        }
        val viewModel = viewModel(repository)
        val collecting = collectUiState(viewModel)

        viewModel.onAction(StudentAssistantAction.QuestionChanged("1 tín chỉ bằng mấy tiết?"))
        viewModel.onAction(StudentAssistantAction.Submit)
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.hasActiveContext)

        viewModel.onAction(
            StudentAssistantAction.SelectFollowUp(
                question = "Còn môn tự chọn bị rớt thì sao?",
                clearContext = false,
            ),
        )
        advanceUntilIdle()
        assertEquals(1, repository.requests.size)
        assertEquals("Còn môn tự chọn bị rớt thì sao?", viewModel.uiState.value.draftQuestion)
        assertEquals("1 tín chỉ bằng mấy tiết?", viewModel.uiState.value.submittedQuestion)
        assertTrue(viewModel.uiState.value.hasActiveContext)
        viewModel.onAction(StudentAssistantAction.Submit)
        advanceUntilIdle()
        assertEquals(2, repository.requests.size)
        assertEquals(v2Context, repository.requests.last().context)
        collecting.cancel()
    }

    @Test
    fun `broadening a search keeps current context until explicit submit then clears it`() = runTest {
        val token = "v1.${System.currentTimeMillis() + 120_000}.eyJ2ZXJzaW9uIjoxfQ.signature"
        val repository = FakeAssistantRepository { request -> successResponse(request.requestId, context = token) }
        val viewModel = viewModel(repository)
        val collecting = collectUiState(viewModel)
        viewModel.onAction(StudentAssistantAction.QuestionChanged("Trọ gần CS2"))
        viewModel.onAction(StudentAssistantAction.Submit)
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.hasActiveContext)

        viewModel.onAction(StudentAssistantAction.SelectFollowUp("Trọ mọi cơ sở", clearContext = true))
        advanceUntilIdle()
        assertEquals(1, repository.requests.size)
        assertTrue(viewModel.uiState.value.hasActiveContext)
        assertEquals("Trọ gần CS2", viewModel.uiState.value.submittedQuestion)
        viewModel.onAction(StudentAssistantAction.QuestionChanged("Trọ mọi cơ sở dưới 3 triệu"))
        viewModel.onAction(StudentAssistantAction.Submit)
        advanceUntilIdle()
        assertEquals(2, repository.requests.size)
        assertNull(repository.requests.last().context)
        assertEquals("Trọ mọi cơ sở dưới 3 triệu", repository.requests.last().question)
        collecting.cancel()
    }

    @Test
    fun `follow up carries only a valid short lived opaque context`() = runTest {
        val context = "v1.${System.currentTimeMillis() + 120_000}.eyJ2ZXJzaW9uIjoxfQ.signature"
        val repository = FakeAssistantRepository { request -> successResponse(request.requestId) }
        var calls = 0
        repository.reply = { request ->
            calls++
            successResponse(request.requestId, if (calls == 1) context else null)
        }
        val viewModel = viewModel(repository)
        val collecting = collectUiState(viewModel)
        viewModel.onAction(StudentAssistantAction.QuestionChanged("events tomorrow"))
        viewModel.onAction(StudentAssistantAction.Submit)
        advanceUntilIdle()
        viewModel.onAction(StudentAssistantAction.QuestionChanged("events Friday"))
        viewModel.onAction(StudentAssistantAction.Submit)

        assertEquals(context, repository.requests.last().context)
        collecting.cancel()
    }

    @Test
    fun `fresh context survives wall skew then expires on monotonic receipt and retry cannot replay it`() = runTest {
        val token = "v2.${System.currentTimeMillis() + 360_000}.opaque.signature"
        var calls = 0
        val repository = FakeAssistantRepository { request ->
            calls++
            if (calls == 1) {
                successResponse(request.requestId, token)
            } else {
                Result.failure(StudentAssistantError(StudentAssistantFailure.Unavailable))
            }
        }
        val receipt = StudentAssistantContextReceipt { testScheduler.currentTime }
        val viewModel = viewModel(repository, contextReceipt = receipt)
        val collecting = collectUiState(viewModel)
        viewModel.onAction(StudentAssistantAction.QuestionChanged("Một tín chỉ bằng mấy tiết?"))
        viewModel.onAction(StudentAssistantAction.Submit)
        runCurrent()
        assertTrue(viewModel.uiState.value.hasActiveContext)

        advanceTimeBy(299_999)
        viewModel.onAction(StudentAssistantAction.SelectFollowUp("Còn môn tự chọn?"))
        runCurrent()
        assertEquals(1, repository.requests.size)
        viewModel.onAction(StudentAssistantAction.Submit)
        runCurrent()
        assertEquals(token, repository.requests.last().context)
        assertEquals(StudentAssistantFailure.Unavailable, viewModel.uiState.value.failure)

        advanceTimeBy(1)
        runCurrent()
        assertFalse(viewModel.uiState.value.hasActiveContext)
        viewModel.onAction(StudentAssistantAction.Retry)
        runCurrent()
        assertEquals(2, repository.requests.size)
        assertEquals(StudentAssistantFailure.InvalidRequest, viewModel.uiState.value.failure)
        viewModel.onAction(StudentAssistantAction.SelectFollowUp("Còn khóa 2026?"))
        runCurrent()
        assertEquals(2, repository.requests.size)
        assertEquals("Còn khóa 2026?", viewModel.uiState.value.draftQuestion)

        viewModel.onAction(StudentAssistantAction.QuestionChanged("Câu hỏi mới"))
        viewModel.onAction(StudentAssistantAction.Submit)
        runCurrent()
        assertNull(repository.requests.last().context)
        collecting.cancel()
    }

    @Test
    fun `session profile change clears response and prevents late result from restoring it`() = runTest {
        val pending = CompletableDeferred<StudentAssistantResponse>()
        val repository = FakeAssistantRepository {
            Result.success(withContext(NonCancellable) { pending.await() })
        }
        val sessions = FakeSessionRepository(StudentSession(isRestoring = false, profile = profile))
        val viewModel = viewModel(repository, sessions = sessions)
        val collecting = collectUiState(viewModel)
        viewModel.onAction(StudentAssistantAction.QuestionChanged("find a book"))
        viewModel.onAction(StudentAssistantAction.Submit)
        sessions.session.value = StudentSession(
            isRestoring = false,
            profile = profile.copy(email = "changed@example.edu"),
        )
        pending.complete(successResponse("123e4567-e89b-42d3-a456-426614174000").getOrThrow())
        advanceUntilIdle()

        assertEquals(StudentAssistantUiState(), viewModel.uiState.value)
        collecting.cancel()
    }

    @Test
    fun `editing the draft keeps the pending turn and duplicate submit is ignored`() = runTest {
        val pending = CompletableDeferred<Result<StudentAssistantResponse>>()
        val repository = FakeAssistantRepository { withContext(NonCancellable) { pending.await() } }
        val viewModel = viewModel(repository)
        val collecting = collectUiState(viewModel)
        viewModel.onAction(StudentAssistantAction.QuestionChanged("old query"))
        viewModel.onAction(StudentAssistantAction.Submit)
        viewModel.onAction(StudentAssistantAction.QuestionChanged("new query"))
        viewModel.onAction(StudentAssistantAction.Submit)
        runCurrent()
        assertEquals(1, repository.requests.size)
        assertTrue(viewModel.uiState.value.isSubmitting)
        assertEquals("old query", viewModel.uiState.value.submittedQuestion)

        val response = successResponse(repository.requests.single().requestId)
        pending.complete(response)
        advanceUntilIdle()
        viewModel.onAction(StudentAssistantAction.QuestionChanged("new query, edited"))
        runCurrent()

        assertEquals("new query, edited", viewModel.uiState.value.draftQuestion)
        assertEquals("old query", viewModel.uiState.value.submittedQuestion)
        assertEquals(response.getOrThrow(), viewModel.uiState.value.response)
        assertFalse(viewModel.uiState.value.isSubmitting)
        collecting.cancel()
    }

    @Test
    fun `clear removes the turn and draft and ignores a late result`() = runTest {
        val pending = CompletableDeferred<Result<StudentAssistantResponse>>()
        val repository = FakeAssistantRepository { withContext(NonCancellable) { pending.await() } }
        val viewModel = viewModel(repository)
        val collecting = collectUiState(viewModel)
        viewModel.onAction(StudentAssistantAction.QuestionChanged("books"))
        viewModel.onAction(StudentAssistantAction.Submit)
        viewModel.onAction(StudentAssistantAction.QuestionChanged("events"))
        runCurrent()
        viewModel.onAction(StudentAssistantAction.Clear)
        pending.complete(successResponse(repository.requests.single().requestId))
        advanceUntilIdle()

        assertEquals(StudentAssistantUiState(), viewModel.uiState.value)
        collecting.cancel()
    }

    @Test
    fun `not authenticated session shows typed failure without repository call`() = runTest {
        val repository = FakeAssistantRepository { successResponse(it.requestId) }
        val viewModel = viewModel(repository, sessions = FakeSessionRepository(StudentSession(isRestoring = false)))
        val collecting = collectUiState(viewModel)
        viewModel.onAction(StudentAssistantAction.QuestionChanged("events"))
        viewModel.onAction(StudentAssistantAction.Submit)

        assertEquals(StudentAssistantFailure.NotAuthenticated, viewModel.uiState.value.failure)
        assertTrue(repository.requests.isEmpty())
        collecting.cancel()
    }

    @Test
    fun `blank question fails locally without submitting`() = runTest {
        val repository = FakeAssistantRepository { successResponse(it.requestId) }
        val viewModel = viewModel(repository)
        val collecting = collectUiState(viewModel)
        viewModel.onAction(StudentAssistantAction.QuestionChanged("  \n "))
        viewModel.onAction(StudentAssistantAction.Submit)

        assertEquals(StudentAssistantFailure.InvalidRequest, viewModel.uiState.value.failure)
        assertFalse(viewModel.uiState.value.isSubmitting)
        assertTrue(repository.requests.isEmpty())
        collecting.cancel()
    }

    @Test
    fun `oversized follow-up shows validation failure and keeps previous answer`() = runTest {
        val repository = FakeAssistantRepository { successResponse(it.requestId) }
        val viewModel = viewModel(repository)
        val collecting = collectUiState(viewModel)
        viewModel.onAction(StudentAssistantAction.QuestionChanged("first question"))
        viewModel.onAction(StudentAssistantAction.Submit)
        advanceUntilIdle()
        val previousResponse = viewModel.uiState.value.response

        viewModel.onAction(StudentAssistantAction.QuestionChanged("x".repeat(401)))
        viewModel.onAction(StudentAssistantAction.Submit)

        assertEquals(StudentAssistantFailure.InvalidRequest, viewModel.uiState.value.failure)
        assertEquals(previousResponse, viewModel.uiState.value.response)
        assertEquals("first question", viewModel.uiState.value.submittedQuestion)
        assertEquals(1, repository.requests.size)

        viewModel.onAction(StudentAssistantAction.QuestionChanged("short follow-up"))
        assertNull(viewModel.uiState.value.failure)
        assertEquals(previousResponse, viewModel.uiState.value.response)
        collecting.cancel()
    }

    @Test
    fun `network failure is exposed as a typed failure`() = runTest {
        val repository = FakeAssistantRepository {
            Result.failure(StudentAssistantError(StudentAssistantFailure.Network))
        }
        val viewModel = viewModel(repository)
        val collecting = collectUiState(viewModel)
        viewModel.onAction(StudentAssistantAction.QuestionChanged("find events"))
        viewModel.onAction(StudentAssistantAction.Submit)
        advanceUntilIdle()

        assertEquals(StudentAssistantFailure.Network, viewModel.uiState.value.failure)
        assertFalse(viewModel.uiState.value.isSubmitting)
        collecting.cancel()
    }

    @Test
    fun `retry resends exact failed request preserving the draft`() = runTest {
        var calls = 0
        val repository = FakeAssistantRepository { request ->
            calls++
            if (calls == 1) {
                Result.failure(StudentAssistantError(StudentAssistantFailure.Unavailable))
            } else {
                successResponse(request.requestId)
            }
        }
        val viewModel = viewModel(repository)
        val collecting = collectUiState(viewModel)
        viewModel.onAction(StudentAssistantAction.GroqConsentChanged(true))
        viewModel.onAction(StudentAssistantAction.QuestionChanged("find books"))
        viewModel.onAction(StudentAssistantAction.Submit)
        advanceUntilIdle()
        val failedRequest = repository.requests.single()

        viewModel.onAction(StudentAssistantAction.QuestionChanged("find events"))
        runCurrent()
        assertEquals(StudentAssistantFailure.Unavailable, viewModel.uiState.value.failure)
        viewModel.onAction(StudentAssistantAction.Retry)
        advanceUntilIdle()

        assertEquals(2, repository.requests.size)
        assertTrue(failedRequest.groqConsent)
        assertEquals(failedRequest.requestId, repository.requests.last().requestId)
        assertEquals(failedRequest.question, repository.requests.last().question)
        assertEquals(failedRequest, repository.requests.last())
        assertEquals("find events", viewModel.uiState.value.draftQuestion)
        assertEquals("find books", viewModel.uiState.value.submittedQuestion)
        assertEquals("EXACT_MATCH", viewModel.uiState.value.response?.status?.name)
        assertNull(viewModel.uiState.value.failure)
        collecting.cancel()
    }

    @Test
    fun `submitting an oversized draft keeps the previous network failure retryable`() = runTest {
        var attempts = 0
        val repository = FakeAssistantRepository { request ->
            attempts += 1
            if (attempts == 1) {
                Result.failure(StudentAssistantError(StudentAssistantFailure.Network))
            } else {
                successResponse(request.requestId)
            }
        }
        val viewModel = viewModel(repository)
        val collecting = collectUiState(viewModel)
        val submitted = "Find books"
        val oversizedDraft = "b".repeat(MAX_QUESTION_LENGTH + 1)

        viewModel.onAction(StudentAssistantAction.QuestionChanged(submitted))
        viewModel.onAction(StudentAssistantAction.Submit)
        advanceUntilIdle()
        assertEquals(StudentAssistantFailure.Network, viewModel.uiState.value.failure)

        viewModel.onAction(StudentAssistantAction.QuestionChanged(oversizedDraft))
        viewModel.onAction(StudentAssistantAction.Submit)
        advanceUntilIdle()
        assertEquals(StudentAssistantFailure.Network, viewModel.uiState.value.failure)
        assertEquals(listOf(submitted), repository.requests.map { it.question })

        viewModel.onAction(StudentAssistantAction.Retry)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(listOf(submitted, submitted), repository.requests.map { it.question })
        assertEquals(submitted, state.submittedQuestion)
        assertEquals(oversizedDraft, state.draftQuestion)
        assertEquals(StudentAssistantStatus.EXACT_MATCH, state.response?.status)
        assertNull(state.failure)
        collecting.cancel()
    }

    @Test
    fun `submitting an oversized draft preserves a previous non-retryable conversation failure`() = runTest {
        val repository = FakeAssistantRepository {
            Result.failure(StudentAssistantError(StudentAssistantFailure.RateLimited))
        }
        val viewModel = viewModel(repository)
        val collecting = collectUiState(viewModel)

        viewModel.onAction(StudentAssistantAction.QuestionChanged("Find books"))
        viewModel.onAction(StudentAssistantAction.Submit)
        advanceUntilIdle()
        assertEquals(StudentAssistantFailure.RateLimited, viewModel.uiState.value.failure)

        viewModel.onAction(StudentAssistantAction.QuestionChanged("b".repeat(MAX_QUESTION_LENGTH + 1)))
        viewModel.onAction(StudentAssistantAction.Submit)
        advanceUntilIdle()

        assertEquals(StudentAssistantFailure.RateLimited, viewModel.uiState.value.failure)
        assertEquals("Find books", viewModel.uiState.value.submittedQuestion)
        collecting.cancel()
    }

    @Test
    fun `session recovery does not replay a rejected request`() = runTest {
        val repository = FakeAssistantRepository { successResponse(it.requestId) }
        val sessions = FakeSessionRepository(StudentSession(isRestoring = true))
        val viewModel = viewModel(repository, sessions = sessions)
        val collecting = collectUiState(viewModel)
        viewModel.onAction(StudentAssistantAction.QuestionChanged("find housing"))
        viewModel.onAction(StudentAssistantAction.Submit)
        sessions.session.value = StudentSession(isRestoring = false, profile = profile)
        runCurrent()

        assertTrue(repository.requests.isEmpty())
        assertEquals(StudentAssistantUiState(), viewModel.uiState.value)
        collecting.cancel()
    }

    @Test
    fun `logout clears context and ignores a late result from the pending request`() = runTest {
        val context = "v1.${System.currentTimeMillis() + 120_000}.opaque.signature"
        val pending = CompletableDeferred<Result<StudentAssistantResponse>>()
        var calls = 0
        val repository = FakeAssistantRepository { request ->
            calls++
            when (calls) {
                1 -> successResponse(request.requestId, context)
                2 -> withContext(NonCancellable) { pending.await() }
                else -> successResponse(request.requestId)
            }
        }
        val sessions = FakeSessionRepository(StudentSession(isRestoring = false, profile = profile))
        val viewModel = viewModel(repository, sessions = sessions)
        val collecting = collectUiState(viewModel)
        viewModel.onAction(StudentAssistantAction.QuestionChanged("first query"))
        viewModel.onAction(StudentAssistantAction.Submit)
        advanceUntilIdle()
        viewModel.onAction(StudentAssistantAction.QuestionChanged("pending query"))
        viewModel.onAction(StudentAssistantAction.Submit)
        assertEquals(context, repository.requests.last().context)
        viewModel.onAction(StudentAssistantAction.QuestionChanged("unsent draft"))

        sessions.session.value = StudentSession(isRestoring = false)
        runCurrent()
        pending.complete(successResponse(repository.requests[1].requestId, context))
        advanceUntilIdle()
        assertEquals(StudentAssistantUiState(), viewModel.uiState.value)

        sessions.session.value = StudentSession(isRestoring = false, profile = profile)
        runCurrent()
        viewModel.onAction(StudentAssistantAction.QuestionChanged("after logout"))
        viewModel.onAction(StudentAssistantAction.Submit)
        advanceUntilIdle()

        assertNull(repository.requests.last().context)
        assertEquals("EXACT_MATCH", viewModel.uiState.value.response?.status?.name)
        collecting.cancel()
    }

    @Test
    fun `TC278 ViewModelStore clear cancels the pending search when the route exits`() = runTest {
        val cancellationObserved = CompletableDeferred<Unit>()
        val repository = FakeAssistantRepository {
            try {
                awaitCancellation()
            } finally {
                cancellationObserved.complete(Unit)
            }
        }
        val viewModel = viewModel(repository)
        val store = ViewModelStore().apply { put("student-assistant", viewModel) }
        val collecting = collectUiState(viewModel)
        viewModel.onAction(StudentAssistantAction.QuestionChanged("find a book"))
        viewModel.onAction(StudentAssistantAction.Submit)
        runCurrent()
        assertEquals(1, repository.requests.size)

        store.clear()
        runCurrent()

        assertTrue(cancellationObserved.isCompleted)
        collecting.cancel()
    }

    @Test
    fun `TC279 detaching and reattaching collection keeps one pending request on the same ViewModel`() = runTest {
        val pending = CompletableDeferred<Result<StudentAssistantResponse>>()
        val repository = FakeAssistantRepository { pending.await() }
        val viewModel = viewModel(repository)
        val firstCollector = collectUiState(viewModel)
        viewModel.onAction(StudentAssistantAction.QuestionChanged("find a book"))
        viewModel.onAction(StudentAssistantAction.Submit)
        runCurrent()
        assertEquals(1, repository.requests.size)

        firstCollector.cancel()
        runCurrent()
        val reattachedCollector = collectUiState(viewModel)
        runCurrent()
        pending.complete(successResponse(repository.requests.single().requestId))
        advanceUntilIdle()

        assertEquals(1, repository.requests.size)
        assertEquals("EXACT_MATCH", viewModel.uiState.value.response?.status?.name)
        assertFalse(viewModel.uiState.value.isSubmitting)
        reattachedCollector.cancel()
    }

    @Test
    fun `retains up to four completed history turns in RAM alongside current turn and clears on Clear`() = runTest {
        val context = "v1.${System.currentTimeMillis() + 120_000}.opaque.signature"
        val repository = FakeAssistantRepository { request -> successResponse(request.requestId, context) }
        val viewModel = viewModel(repository)
        val collecting = collectUiState(viewModel)

        repeat(6) { idx ->
            viewModel.onAction(StudentAssistantAction.QuestionChanged("query-${idx + 1}"))
            viewModel.onAction(StudentAssistantAction.Submit)
            advanceUntilIdle()
        }

        val state = viewModel.uiState.value
        assertEquals("query-6", state.submittedQuestion)
        assertEquals(listOf("query-2", "query-3", "query-4", "query-5"), state.history.map { it.question })
        assertTrue(state.hasActiveContext)

        viewModel.onAction(StudentAssistantAction.DismissContext)
        assertFalse(viewModel.uiState.value.hasActiveContext)
        assertEquals("query-6", viewModel.uiState.value.submittedQuestion)

        viewModel.onAction(StudentAssistantAction.SelectFollowUp("follow-up without context"))
        advanceUntilIdle()
        assertEquals("query-6", viewModel.uiState.value.submittedQuestion)
        assertEquals("follow-up without context", viewModel.uiState.value.draftQuestion)
        viewModel.onAction(StudentAssistantAction.Submit)
        advanceUntilIdle()
        assertNull(repository.requests.last().context)
        assertEquals("follow-up without context", viewModel.uiState.value.submittedQuestion)

        viewModel.onAction(StudentAssistantAction.Clear)
        assertEquals(StudentAssistantUiState(), viewModel.uiState.value)
        collecting.cancel()
    }

    @Test
    fun `consent is independent and reset on account change while revoked consent prevents replay`() = runTest {
        val repository = FakeAssistantRepository {
            Result.failure(StudentAssistantError(StudentAssistantFailure.Network))
        }
        val sessions = FakeSessionRepository(StudentSession(isRestoring = false, profile = profile))
        val viewModel = viewModel(repository, sessions = sessions)
        val collecting = collectUiState(viewModel)
        viewModel.onAction(StudentAssistantAction.ViettelConsentChanged(true))
        viewModel.onAction(StudentAssistantAction.QuestionChanged("ask tuition"))
        viewModel.onAction(StudentAssistantAction.Submit)
        advanceUntilIdle()

        assertFalse(repository.requests.single().groqConsent)
        assertTrue(repository.requests.single().viettelConsent)
        viewModel.onAction(StudentAssistantAction.ViettelConsentChanged(false))
        viewModel.onAction(StudentAssistantAction.Retry)
        advanceUntilIdle()
        assertEquals(1, repository.requests.size)

        viewModel.onAction(StudentAssistantAction.GroqConsentChanged(true))
        sessions.session.value = StudentSession(isRestoring = false, profile = null)
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.groqConsent)
        assertFalse(viewModel.uiState.value.viettelConsent)
        assertEquals("", viewModel.uiState.value.draftQuestion)
        collecting.cancel()
    }

    private fun viewModel(
        repository: FakeAssistantRepository,
        sessions: FakeSessionRepository = FakeSessionRepository(StudentSession(isRestoring = false, profile = profile)),
        settings: FakeSettingsRepository = FakeSettingsRepository(),
        aiModeState: StudentAssistantAiModeState = StudentAssistantAiModeState(),
        contextReceipt: StudentAssistantContextReceipt =
            StudentAssistantContextReceipt { System.nanoTime() / 1_000_000 },
    ) = StudentAssistantViewModel(
        SearchStudentAssistantUseCase(repository),
        sessions,
        GetSettingsUseCase(settings),
        aiModeState,
        contextReceipt,
    )

    private class FakeAssistantRepository(
        var reply: suspend (StudentAssistantRequest) -> Result<StudentAssistantResponse>,
    ) : StudentAssistantRepository {
        val requests = mutableListOf<StudentAssistantRequest>()
        override suspend fun search(request: StudentAssistantRequest): Result<StudentAssistantResponse> {
            requests += request
            return reply(request)
        }
    }

    private class FakeSessionRepository(override val session: MutableStateFlow<StudentSession>) : SessionRepository {
        constructor(initial: StudentSession) : this(MutableStateFlow(initial))
        override suspend fun restore() = Unit
        override suspend fun start(profile: StudentProfile, remember: Boolean) {
            session.value = StudentSession(isRestoring = false, profile = profile, remembered = remember)
        }
        override suspend fun updateProfile(profile: StudentProfile) {
            session.value = session.value.copy(profile = profile)
        }
        override suspend fun signOut() {
            session.value = StudentSession(isRestoring = false)
        }
    }

    private class FakeSettingsRepository(settings: AppSettings = AppSettings()) : SettingsRepository {
        private val values = MutableStateFlow(settings)
        override fun getSettings(): Flow<AppSettings> = values.asStateFlow()
        override fun currentLanguageTag(): String = values.value.languageTag
        override suspend fun updateTuitionReminder(enabled: Boolean) = Unit
        override suspend fun updateTrainingPointNotif(enabled: Boolean) = Unit
        override suspend fun setLanguageTag(languageTag: String) {
            values.value = values.value.copy(languageTag = languageTag)
        }
        override suspend fun setThemeMode(themeMode: ThemeMode) = Unit
    }

    companion object {
        private val profile = StudentProfile("001", "student@example.edu", "Student", "", "", "")
    }
}

private fun successResponse(
    requestId: String,
    context: String? = null,
): Result<StudentAssistantResponse> = Result.success(
    StudentAssistantResponse(
        requestId = requestId,
        status = StudentAssistantStatus.EXACT_MATCH,
        topic = StudentAssistantTopic.HOUSING_SEARCH,
        messageCode = StudentAssistantMessageCode.SEARCH_MATCHES,
        items = emptyList(),
        parts = emptyList(),
        actions = emptyList(),
        incomplete = false,
        degraded = false,
        context = context,
    ),
)

private fun TestScope.collectUiState(viewModel: StudentAssistantViewModel) = backgroundScope.launch(
    UnconfinedTestDispatcher(testScheduler),
) {
    viewModel.uiState.collect {}
}
