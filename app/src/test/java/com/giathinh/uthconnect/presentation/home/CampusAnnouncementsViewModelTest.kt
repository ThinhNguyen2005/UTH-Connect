package com.giathinh.uthconnect.presentation.home

import com.giathinh.uthconnect.domain.model.Announcement
import com.giathinh.uthconnect.domain.model.AnnouncementCategory
import com.giathinh.uthconnect.domain.model.AnnouncementCursor
import com.giathinh.uthconnect.domain.model.AnnouncementDetail
import com.giathinh.uthconnect.domain.model.AnnouncementPage
import com.giathinh.uthconnect.domain.model.HomeFeed
import com.giathinh.uthconnect.domain.repository.AnnouncementRepository
import com.giathinh.uthconnect.domain.usecase.GetCampusAnnouncementsUseCase
import com.giathinh.uthconnect.testing.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.Instant
import java.time.LocalDateTime

@OptIn(ExperimentalCoroutinesApi::class)
class CampusAnnouncementsViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule(StandardTestDispatcher())

    private val cursor = AnnouncementCursor(Instant.parse("2026-12-08T08:00:00Z"), "first")

    @Test
    fun `load more retains the current page on failure and retries the same cursor`() = runTest {
        val repository = ArchiveRepository {
            when (requests.size) {
                1 -> Result.success(AnnouncementPage(listOf(announcement("first")), cursor))
                2 -> Result.failure(IllegalStateException("offline"))
                else -> Result.success(AnnouncementPage(listOf(announcement("second")), null))
            }
        }
        val viewModel = CampusAnnouncementsViewModel(GetCampusAnnouncementsUseCase(repository))
        advanceUntilIdle()

        viewModel.loadMore()
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.failed)
        assertEquals(listOf("first"), viewModel.uiState.value.items.map(Announcement::id))
        assertEquals(cursor, viewModel.uiState.value.nextCursor)

        viewModel.retry()
        advanceUntilIdle()
        assertEquals(listOf(null, cursor, cursor), repository.requests.map { it.second })
        assertEquals(listOf("first", "second"), viewModel.uiState.value.items.map(Announcement::id))
        assertFalse(viewModel.uiState.value.failed)
        assertNull(viewModel.uiState.value.nextCursor)
    }

    @Test
    fun `typing a new search starts at the first page and requests only the latest query`() = runTest {
        val repository = ArchiveRepository { (query, _) ->
            if (query.isBlank()) {
                Result.success(AnnouncementPage(listOf(announcement("first")), cursor))
            } else {
                Result.success(AnnouncementPage(listOf(announcement("match")), null))
            }
        }
        val viewModel = CampusAnnouncementsViewModel(GetCampusAnnouncementsUseCase(repository))
        advanceUntilIdle()

        viewModel.updateQuery("hoc")
        viewModel.updateQuery("hoc phi")
        advanceUntilIdle()

        assertEquals(listOf("" to null, "hoc phi" to null), repository.requests)
        assertEquals(listOf("match"), viewModel.uiState.value.items.map(Announcement::id))
        assertNull(viewModel.uiState.value.nextCursor)
    }

    private fun announcement(id: String) = Announcement(
        id = id,
        category = AnnouncementCategory.TUITION,
        title = id,
        publisher = "UTH",
        publishedAt = LocalDateTime.of(2026, 12, 8, 15, 0),
    )

    private class ArchiveRepository(
        val page: ArchiveRepository.(Pair<String, AnnouncementCursor?>) -> Result<AnnouncementPage>,
    ) : AnnouncementRepository {
        val requests = mutableListOf<Pair<String, AnnouncementCursor?>>()

        override suspend fun campusAnnouncements(query: String, after: AnnouncementCursor?): Result<AnnouncementPage> {
            val request = query to after
            requests += request
            return page(request)
        }

        override suspend fun homeFeed(): Result<HomeFeed> = error("Archive does not call Home preview")

        override suspend fun detail(id: String): Result<AnnouncementDetail?> = error("Archive does not load detail")

        override suspend fun setPinned(id: String, pinned: Boolean): Result<Unit> = error("Not used")
    }
}
