package com.giathinh.uthconnect.presentation.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.giathinh.uthconnect.domain.model.Announcement
import com.giathinh.uthconnect.domain.model.AnnouncementCursor
import com.giathinh.uthconnect.domain.usecase.GetCampusAnnouncementsUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class CampusAnnouncementsUiState(
    val query: String = "",
    val items: List<Announcement> = emptyList(),
    val nextCursor: AnnouncementCursor? = null,
    val isLoading: Boolean = true,
    val failed: Boolean = false,
)

@HiltViewModel
class CampusAnnouncementsViewModel @Inject constructor(
    private val getCampusAnnouncements: GetCampusAnnouncementsUseCase,
) : ViewModel() {
    private val state = MutableStateFlow(CampusAnnouncementsUiState())
    val uiState = state.asStateFlow()
    private var loadJob: Job? = null

    init {
        loadPage()
    }

    fun updateQuery(query: String) {
        if (query.trim() == state.value.query.trim()) {
            state.update { it.copy(query = query) }
            return
        }
        loadJob?.cancel()
        state.value = CampusAnnouncementsUiState(query = query)
        loadPage(debounce = true)
    }

    fun updatePin(id: String, pinned: Boolean) {
        state.update { current ->
            current.copy(items = current.items.map { if (it.id == id) it.copy(isPinned = pinned) else it })
        }
    }

    fun retry() {
        if (state.value.failed && loadJob?.isActive != true) loadPage(state.value.nextCursor)
    }

    fun loadMore() {
        if (state.value.failed || loadJob?.isActive == true) return
        state.value.nextCursor?.let { loadPage(it) }
    }

    private fun loadPage(cursor: AnnouncementCursor? = null, debounce: Boolean = false) {
        val query = state.value.query
        state.update { it.copy(isLoading = true, failed = false) }
        loadJob = viewModelScope.launch {
            if (debounce) delay(SEARCH_DELAY_MS)
            val result = getCampusAnnouncements(query, cursor)
            ensureActive()
            result.fold(
                onSuccess = { page ->
                    state.update {
                        it.copy(
                            items = (it.items + page.items).distinctBy(Announcement::id),
                            nextCursor = page.nextCursor,
                            isLoading = false,
                        )
                    }
                },
                onFailure = { state.update { it.copy(isLoading = false, failed = true) } },
            )
        }
    }

    private companion object {
        const val SEARCH_DELAY_MS = 300L
    }
}
