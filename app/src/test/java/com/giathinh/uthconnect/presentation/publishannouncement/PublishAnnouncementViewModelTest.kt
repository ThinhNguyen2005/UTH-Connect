package com.giathinh.uthconnect.presentation.publishannouncement

import com.giathinh.uthconnect.domain.model.AnnouncementDraft
import com.giathinh.uthconnect.domain.model.AnnouncementRecipient
import com.giathinh.uthconnect.domain.model.StudentProfile
import com.giathinh.uthconnect.domain.model.UserRole
import com.giathinh.uthconnect.domain.repository.AnnouncementPublishingRepository
import com.giathinh.uthconnect.domain.repository.SessionRepository
import com.giathinh.uthconnect.domain.repository.StudentSession
import com.giathinh.uthconnect.domain.usecase.PublishAnnouncementUseCase
import com.giathinh.uthconnect.testing.MainDispatcherRule
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PublishAnnouncementViewModelTest {
    @get:Rule val mainDispatcherRule = MainDispatcherRule()

    private val repository = RecordingPublisher()
    private lateinit var viewModel: PublishAnnouncementViewModel
    private val state get() = viewModel.uiState.value

    @Before
    fun setUp() {
        viewModel = PublishAnnouncementViewModel(PublishAnnouncementUseCase(repository, PublisherSession()))
    }

    @Test
    fun publishesOnlyTheLatestCoverAndClearsItAfterSuccess() = runTest {
        advanceUntilIdle()
        viewModel.onAction(PublishAnnouncementAction.EditTitle("Exam schedule"))
        viewModel.onAction(PublishAnnouncementAction.EditContent("Exams start on Monday."))
        viewModel.prepareCoverImage { byteArrayOf(1) }
        advanceUntilIdle()

        val latest = byteArrayOf(2)
        viewModel.prepareCoverImage { latest }
        advanceUntilIdle()
        assertArrayEquals(latest, state.coverImage?.bytes)

        viewModel.onAction(PublishAnnouncementAction.RequestConfirmation)
        viewModel.onAction(PublishAnnouncementAction.Confirm)
        advanceUntilIdle()

        assertArrayEquals(latest, repository.savedDraft?.coverImage?.bytes)
        assertTrue(state.published)
        assertNull(state.coverImage)
    }

    @Test
    fun keepsThePreviousPreviewWhenReplacingItFailsAndCanRemoveIt() = runTest {
        advanceUntilIdle()
        val selected = byteArrayOf(1)
        viewModel.prepareCoverImage { selected }
        advanceUntilIdle()
        viewModel.prepareCoverImage { null }
        advanceUntilIdle()

        assertTrue(state.coverImageFailed)
        assertArrayEquals(selected, state.coverImage?.bytes)

        viewModel.onAction(PublishAnnouncementAction.RemoveCover)
        assertNull(state.coverImage)
        assertFalse(state.coverImageFailed)
    }

    @Test
    fun switchingToPersonalCancelsAnInProgressCover() = runTest {
        viewModel = PublishAnnouncementViewModel(
            PublishAnnouncementUseCase(repository, PublisherSession(UserRole.ADMIN)),
        )
        advanceUntilIdle()
        val compressed = CompletableDeferred<ByteArray>()
        viewModel.prepareCoverImage { compressed.await() }
        runCurrent()
        assertTrue(state.isPreparingCover)

        viewModel.onAction(PublishAnnouncementAction.SelectScope(PublishAnnouncementScope.PERSONAL))
        compressed.complete(byteArrayOf(1))
        advanceUntilIdle()

        assertNull(state.coverImage)
        assertFalse(state.isPreparingCover)
        viewModel.prepareCoverImage { byteArrayOf(2) }
        advanceUntilIdle()
        assertNull(state.coverImage)
    }

    @Test
    fun organizerCannotSwitchToPersonalAnnouncements() = runTest {
        advanceUntilIdle()

        viewModel.onAction(PublishAnnouncementAction.SelectScope(PublishAnnouncementScope.PERSONAL))

        assertTrue(state.organizerOnly)
        assertEquals(PublishAnnouncementScope.GENERAL, state.scope)
    }

    @Test
    fun publishesTheCampusSummaryAndClearsItAfterSuccess() = runTest {
        advanceUntilIdle()
        viewModel.onAction(PublishAnnouncementAction.EditTitle("Exam schedule"))
        viewModel.onAction(PublishAnnouncementAction.EditSummary("Dates and rooms"))
        viewModel.onAction(PublishAnnouncementAction.EditContent("Exams start on Monday."))

        viewModel.onAction(PublishAnnouncementAction.RequestConfirmation)
        viewModel.onAction(PublishAnnouncementAction.Confirm)
        advanceUntilIdle()

        assertEquals("Dates and rooms", repository.savedDraft?.summary)
        assertEquals("", state.summary)
    }

    private class RecordingPublisher : AnnouncementPublishingRepository {
        var savedDraft: AnnouncementDraft? = null

        override suspend fun findRecipient(identifier: String) = Result.success<AnnouncementRecipient?>(null)

        override suspend fun publish(draft: AnnouncementDraft, author: String): Result<Unit> {
            savedDraft = draft
            return Result.success(Unit)
        }
    }

    private class PublisherSession(private val role: UserRole = UserRole.ORGANIZER) : SessionRepository {
        override val session = MutableStateFlow(
            StudentSession(
                isRestoring = false,
                profile = StudentProfile(
                    studentId = "publisher",
                    email = "publisher@example.org",
                    displayName = "Publisher",
                    className = "",
                    major = "",
                    faculty = "",
                    role = role,
                ),
            ),
        )
        override suspend fun restore() = Unit
        override suspend fun start(profile: StudentProfile, remember: Boolean) = Unit
        override suspend fun updateProfile(profile: StudentProfile) = Unit
        override suspend fun signOut() = Unit
    }
}
