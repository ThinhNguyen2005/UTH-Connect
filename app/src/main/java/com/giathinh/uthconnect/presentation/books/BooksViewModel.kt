package com.giathinh.uthconnect.presentation.books

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.giathinh.uthconnect.core.util.AppErrorReporter
import com.giathinh.uthconnect.domain.model.BookListing
import com.giathinh.uthconnect.domain.model.BookListingStatus
import com.giathinh.uthconnect.domain.usecase.BookListingUseCases
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val LOG_TAG = "BooksViewModel"

@HiltViewModel
class BooksViewModel @Inject constructor(
    private val listings: BookListingUseCases,
) : ViewModel() {
    private val _uiState = MutableStateFlow(BooksUiState())
    val uiState = _uiState.asStateFlow()
    private var observation: Job? = null

    private val mutations = CoroutineScope(
        viewModelScope.coroutineContext + SupervisorJob(viewModelScope.coroutineContext[Job]),
    )

    init {
        viewModelScope.launch {
            listings.observeUserIds().collect { uid ->
                observation?.cancel()
                mutations.coroutineContext.cancelChildren()
                _uiState.value = BooksUiState(currentUserUid = uid, isLoading = uid != null)
                if (uid == null) {
                    _uiState.update { it.copy(loadFailure = BooksFailure.LOAD_FAILED) }
                } else {
                    observe(uid)
                }
            }
        }
    }

    fun onAction(action: BooksAction) {
        when (action) {
            BooksAction.Refresh, BooksAction.Retry -> refresh()

            BooksAction.ResetFilters -> _uiState.update {
                it.copy(
                    query = "",
                    filter = BooksFilter.ALL,
                    condition = null,
                    minimumPrice = "",
                    maximumPrice = "",
                    sort = BooksSort.NEWEST,
                    includeSold = false,
                    onlyMine = false,
                )
            }

            is BooksAction.Search -> _uiState.update { it.copy(query = action.value) }

            is BooksAction.SetFilter -> _uiState.update { it.copy(filter = action.value) }

            is BooksAction.SetCondition -> _uiState.update { it.copy(condition = action.value) }

            is BooksAction.SetPriceRange -> _uiState.update { it.copy(minimumPrice = action.minimum, maximumPrice = action.maximum) }

            is BooksAction.SetSort -> _uiState.update { it.copy(sort = action.value) }

            is BooksAction.IncludeSold -> _uiState.update { it.copy(includeSold = action.value) }

            is BooksAction.SetOnlyMine -> _uiState.update { it.copy(onlyMine = action.value) }

            is BooksAction.Save -> save(action.listing)

            is BooksAction.SetStatus -> setStatus(action.listing.id, action.status)

            is BooksAction.Delete -> delete(action.id)

            is BooksAction.DismissError -> _uiState.update { it.copy(saveFailure = null) }
        }
    }

    private fun refresh() {
        val state = _uiState.value
        if (!state.isLoading && !state.isRefreshing) state.currentUserUid?.let(::observe)
    }

    private fun observe(uid: String) {
        observation?.cancel()
        _uiState.update { it.copy(isLoading = !it.hasSnapshot, isRefreshing = it.hasSnapshot, loadFailure = null) }
        observation = viewModelScope.launch {
            listings.observeListings().catch { throwable ->
                if (throwable is CancellationException) throw throwable
                if (uid == listings.currentUserId()) {
                    _uiState.update {
                        it.copy(isLoading = false, isRefreshing = false, loadFailure = BooksFailure.LOAD_FAILED)
                    }
                }
            }.collect { values ->
                if (uid == listings.currentUserId()) {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isRefreshing = false,
                            hasSnapshot = true,
                            listings = values,
                            loadFailure = null,
                        )
                    }
                }
            }
        }
    }

    private fun setStatus(id: String, status: BookListingStatus) {
        if (id in _uiState.value.mutatingIds) return
        _uiState.update { it.copy(mutatingIds = it.mutatingIds + id, saveFailure = null) }
        mutations.launch {
            try {
                AppErrorReporter.runReporting(
                    tag = LOG_TAG,
                    operation = "updateStatus",
                    onFailure = { _uiState.update { it.copy(saveFailure = BooksFailure.UPDATE_STATUS_FAILED) } },
                ) {
                    listings.updateStatus(id, status).fold(
                        onSuccess = {
                            _uiState.update { it.copy(saveFailure = null) }
                        },
                        onFailure = {
                            _uiState.update { it.copy(saveFailure = BooksFailure.UPDATE_STATUS_FAILED) }
                        },
                    )
                }
            } finally {
                _uiState.update { it.copy(mutatingIds = it.mutatingIds - id) }
            }
        }
    }

    private fun delete(id: String) {
        if (id in _uiState.value.mutatingIds) return
        _uiState.update { it.copy(mutatingIds = it.mutatingIds + id, saveFailure = null) }
        mutations.launch {
            try {
                AppErrorReporter.runReporting(
                    tag = LOG_TAG,
                    operation = "deleteListing",
                    onFailure = { _uiState.update { it.copy(saveFailure = BooksFailure.DELETE_FAILED) } },
                ) {
                    listings.delete(id).fold(
                        onSuccess = {
                            _uiState.update { it.copy(saveFailure = null) }
                        },
                        onFailure = {
                            _uiState.update { it.copy(saveFailure = BooksFailure.DELETE_FAILED) }
                        },
                    )
                }
            } finally {
                _uiState.update { it.copy(mutatingIds = it.mutatingIds - id) }
            }
        }
    }

    private fun save(listing: BookListing) {
        if (_uiState.value.isSaving) return
        _uiState.update { it.copy(isSaving = true, saveFailure = null) }
        mutations.launch {
            try {
                AppErrorReporter.runReporting(
                    tag = LOG_TAG,
                    operation = "saveListing",
                    onFailure = {
                        _uiState.update { it.copy(isSaving = false, saveFailure = BooksFailure.SAVE_FAILED) }
                    },
                ) {
                    listings.save(listing).fold(
                        onSuccess = {
                            _uiState.update { it.copy(isSaving = false, saveFailure = null, lastSavedId = listing.id) }
                        },
                        onFailure = {
                            _uiState.update { it.copy(isSaving = false, saveFailure = BooksFailure.SAVE_FAILED) }
                        },
                    )
                }
            } catch (cancelled: CancellationException) {
                _uiState.update { it.copy(isSaving = false) }
                throw cancelled
            }
        }
    }
}
