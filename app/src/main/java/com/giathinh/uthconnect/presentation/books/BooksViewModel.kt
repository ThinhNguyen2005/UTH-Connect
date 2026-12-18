package com.giathinh.uthconnect.presentation.books

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.giathinh.uthconnect.core.util.AppErrorReporter
import com.giathinh.uthconnect.data.network.NetworkMonitor
import com.giathinh.uthconnect.domain.model.BookListing
import com.giathinh.uthconnect.domain.model.BookListingStatus
import com.giathinh.uthconnect.domain.repository.BookListingsQuery
import com.giathinh.uthconnect.domain.repository.HttpStatusError
import com.giathinh.uthconnect.domain.usecase.BookListingUseCases
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.NoRouteToHostException
import java.net.UnknownHostException
import javax.inject.Inject

private const val LAST_SERVER_ERROR_STATUS = 599
private const val LOG_TAG = "BooksViewModel"
internal const val BOOK_CACHE_STALE_TTL_MS = 30_000L

private object AlwaysOnlineNetworkMonitor : NetworkMonitor {
    override val isOnline: Flow<Boolean> = flowOf(true)
}

@HiltViewModel
@Suppress("TooManyFunctions") // ViewModel coordinates user-scoped feed, query slices, deep link, and mutations.
class BooksViewModel internal constructor(
    private val listings: BookListingUseCases,
    private val networkMonitor: NetworkMonitor = AlwaysOnlineNetworkMonitor,
    private val clockMillis: () -> Long = System::currentTimeMillis,
) : ViewModel() {

    @Inject
    constructor(
        listings: BookListingUseCases,
        networkMonitor: NetworkMonitor,
    ) : this(listings, networkMonitor, System::currentTimeMillis)

    private val _uiState = MutableStateFlow(BooksUiState())
    val uiState = _uiState.asStateFlow()
    private var observation: Job? = null
    private var paginationJob: Job? = null
    private var activeQuery: BookListingsQuery = BookListingsQuery()
    private var filterDebounceJob: Job? = null
    private var deepLinkJob: Job? = null
    private var lastSyncedAtMillis = 0L
    private var wasOffline = false

    private val mutations = CoroutineScope(
        viewModelScope.coroutineContext + SupervisorJob(viewModelScope.coroutineContext[Job]),
    )

    init {
        viewModelScope.launch {
            listings.observeUserIds().collect { uid ->
                observation?.cancel()
                paginationJob?.cancel()
                filterDebounceJob?.cancel()
                deepLinkJob?.cancel()
                mutations.coroutineContext.cancelChildren()
                val initialState = BooksUiState(currentUserUid = uid, isLoading = uid != null)
                lastSyncedAtMillis = 0L
                activeQuery = initialState.toQuery()
                _uiState.value = initialState
                if (uid == null) {
                    _uiState.update { it.copy(loadFailure = BooksFailure.LOAD_FAILED) }
                } else {
                    observePaginationState(uid, activeQuery)
                    observe(uid, activeQuery)
                }
            }
        }
        viewModelScope.launch {
            networkMonitor.isOnline.distinctUntilChanged().collect { online ->
                if (!online) {
                    wasOffline = true
                } else if (wasOffline) {
                    wasOffline = false
                    refresh(announce = false)
                }
            }
        }
    }

    fun onAction(action: BooksAction) {
        when (action) {
            BooksAction.Refresh, BooksAction.Retry -> refresh(announce = true)

            BooksAction.Resumed -> {
                val state = _uiState.value
                val stale = lastSyncedAtMillis <= 0L ||
                    (clockMillis() - lastSyncedAtMillis) >= BOOK_CACHE_STALE_TTL_MS
                if (stale || state.loadFailure != null) {
                    refresh(announce = false)
                }
            }

            BooksAction.LoadMore -> loadMore()

            BooksAction.ResetFilters,
            is BooksAction.Search,
            is BooksAction.SetFilter,
            is BooksAction.SetCondition,
            is BooksAction.SetPriceRange,
            is BooksAction.SetSort,
            is BooksAction.IncludeSold,
            is BooksAction.SetOnlyMine,
            -> updateFilter(action)

            is BooksAction.Save -> save(action.listing)

            is BooksAction.SetStatus -> setStatus(action.listing.id, action.status)

            is BooksAction.Delete -> delete(action.id)

            is BooksAction.OpenDeepLink -> openDeepLink(action.id)

            BooksAction.ClearDeepLink -> {
                deepLinkJob?.cancel()
                _uiState.update { it.copy(deepLinkDetail = null) }
            }

            is BooksAction.DismissError -> _uiState.update { it.copy(saveFailure = null) }
        }
    }

    private fun updateFilter(action: BooksAction) {
        _uiState.update { it.withFilterAction(action) }
        val nextQuery = _uiState.value.toQuery()
        if (nextQuery == activeQuery) return
        filterDebounceJob?.cancel()
        val shouldDebounce = (action is BooksAction.Search && action.value.isNotBlank()) ||
            action is BooksAction.SetPriceRange
        if (shouldDebounce) {
            filterDebounceJob = viewModelScope.launch {
                delay(FILTER_DEBOUNCE_MS)
                val uid = _uiState.value.currentUserUid ?: return@launch
                val latestQuery = _uiState.value.toQuery()
                if (latestQuery != activeQuery) {
                    activeQuery = latestQuery
                    observePaginationState(uid, latestQuery)
                    observe(uid, latestQuery)
                }
            }
        } else {
            val uid = _uiState.value.currentUserUid ?: return
            activeQuery = nextQuery
            observePaginationState(uid, nextQuery)
            observe(uid, nextQuery)
        }
    }

    fun consumeRefreshSuccess() {
        _uiState.update { it.copy(refreshSucceeded = false) }
    }

    private fun observePaginationState(uid: String, query: BookListingsQuery) {
        paginationJob?.cancel()
        lastSyncedAtMillis = 0L
        paginationJob = viewModelScope.launch {
            listings.observePaginationState(query).collect { pagination ->
                if (uid == listings.currentUserId()) {
                    val previousSyncedAt = lastSyncedAtMillis
                    lastSyncedAtMillis = pagination.lastSyncedAtMillis
                    _uiState.update {
                        it.copy(
                            hasMore = pagination.hasMore,
                            isLoadingMore = pagination.isLoadingMore,
                            loadMoreFailed = pagination.loadMoreFailed,
                        )
                    }
                    val currentState = _uiState.value
                    val invalidated = previousSyncedAt > 0L && pagination.lastSyncedAtMillis == 0L
                    val canRefresh = currentState.hasSnapshot && !currentState.isLoading && !currentState.isRefreshing
                    if (invalidated && canRefresh) {
                        refresh(announce = false)
                    }
                }
            }
        }
    }

    private fun refresh(announce: Boolean = true) {
        val state = _uiState.value
        val uid = state.currentUserUid ?: return
        filterDebounceJob?.cancel()
        val targetQuery = state.toQuery()
        if (targetQuery != activeQuery) {
            activeQuery = targetQuery
            observePaginationState(uid, targetQuery)
            observe(uid, targetQuery, forceRefresh = true, announceRefresh = announce)
            return
        }
        if (!state.isLoading && !state.isRefreshing && !state.isLoadingMore) {
            observe(uid, activeQuery, forceRefresh = true, announceRefresh = announce)
        }
    }

    private fun loadMore() {
        val state = _uiState.value
        val uid = state.currentUserUid ?: return
        val busy = state.isLoading || state.isRefreshing || state.isLoadingMore
        if (!state.hasMore || busy) return
        _uiState.update { it.copy(isLoadingMore = true, loadMoreFailed = false) }
        viewModelScope.launch {
            listings.loadNextPage(activeQuery).fold(
                onSuccess = {
                    if (uid == listings.currentUserId()) {
                        _uiState.update { it.copy(isLoadingMore = false, loadMoreFailed = false) }
                    }
                },
                onFailure = { throwable ->
                    if (uid == listings.currentUserId()) {
                        val failure = throwable.toBooksLoadFailure()
                        _uiState.update {
                            val snapshot = if (
                                failure == BooksFailure.LOAD_UNAUTHENTICATED || failure == BooksFailure.LOAD_FORBIDDEN
                            ) {
                                it.copy(hasSnapshot = false, listings = emptyList(), loadFailure = failure)
                            } else {
                                it
                            }
                            snapshot.copy(isLoadingMore = false, loadMoreFailed = true)
                        }
                    }
                },
            )
        }
    }

    private fun observe(
        uid: String,
        query: BookListingsQuery = activeQuery,
        forceRefresh: Boolean = false,
        announceRefresh: Boolean = false,
    ) {
        observation?.cancel()
        if (forceRefresh) {
            listings.refresh()
        }
        _uiState.update {
            it.copy(isLoading = !it.hasSnapshot, isRefreshing = forceRefresh, loadFailure = null)
        }
        observation = viewModelScope.launch {
            var firstResponse = true
            listings.observeListings(query).catch { throwable ->
                if (throwable is CancellationException) throw throwable
                if (uid == listings.currentUserId()) {
                    val failure = throwable.toBooksLoadFailure()
                    _uiState.update {
                        val snapshot = if (
                            failure == BooksFailure.LOAD_UNAUTHENTICATED || failure == BooksFailure.LOAD_FORBIDDEN
                        ) {
                            it.copy(hasSnapshot = false, listings = emptyList())
                        } else {
                            it
                        }
                        snapshot.copy(isLoading = false, isRefreshing = false, loadFailure = failure)
                    }
                }
            }.collect { values ->
                if (uid == listings.currentUserId()) {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isRefreshing = false,
                            hasSnapshot = true,
                            refreshSucceeded = it.refreshSucceeded || (firstResponse && announceRefresh),
                            listings = values,
                            loadFailure = null,
                        )
                    }
                    firstResponse = false
                }
            }
        }
    }

    private fun openDeepLink(id: String) {
        val state = _uiState.value
        val expectedUid = state.currentUserUid ?: return
        val inFeed = state.resolveInitialDetail(id)
        if (inFeed != null) {
            deepLinkJob?.cancel()
            _uiState.update { it.copy(deepLinkDetail = inFeed) }
            return
        }
        deepLinkJob?.cancel()
        deepLinkJob = viewModelScope.launch {
            val fetched = listings.getById(id).getOrNull()
            if (expectedUid != listings.currentUserId()) return@launch
            val available = fetched?.takeIf { it.status == BookListingStatus.AVAILABLE }
            _uiState.update { it.copy(deepLinkDetail = available) }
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
                            _uiState.update { state ->
                                val updatedDetail = state.deepLinkDetail
                                    ?.takeIf { it.id == id }
                                    ?.copy(status = status)
                                    ?.takeIf { state.includeSold || it.status == BookListingStatus.AVAILABLE }
                                state.copy(
                                    saveFailure = null,
                                    deepLinkDetail = if (state.deepLinkDetail?.id == id) {
                                        updatedDetail
                                    } else {
                                        state.deepLinkDetail
                                    },
                                )
                            }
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
                            _uiState.update { state ->
                                state.copy(
                                    saveFailure = null,
                                    deepLinkDetail = state.deepLinkDetail?.takeUnless { it.id == id },
                                )
                            }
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
                            _uiState.update { state ->
                                state.copy(
                                    isSaving = false,
                                    saveFailure = null,
                                    lastSavedId = listing.id,
                                    deepLinkDetail = if (state.deepLinkDetail?.id == listing.id) {
                                        listing
                                    } else {
                                        state.deepLinkDetail
                                    },
                                )
                            }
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

private const val FILTER_DEBOUNCE_MS = 300L

private fun BooksUiState.withFilterAction(action: BooksAction): BooksUiState = when (action) {
    BooksAction.ResetFilters -> copy(
        query = "",
        filter = BooksFilter.ALL,
        condition = null,
        minimumPrice = "",
        maximumPrice = "",
        sort = BooksSort.NEWEST,
        includeSold = false,
        onlyMine = false,
    )

    is BooksAction.Search -> copy(query = action.value)

    is BooksAction.SetFilter -> copy(filter = action.value)

    is BooksAction.SetCondition -> copy(condition = action.value)

    is BooksAction.SetPriceRange -> copy(
        minimumPrice = action.minimum,
        maximumPrice = action.maximum,
    )

    is BooksAction.SetSort -> copy(sort = action.value)

    is BooksAction.IncludeSold -> copy(includeSold = action.value)

    is BooksAction.SetOnlyMine -> copy(onlyMine = action.value)

    else -> this
}

private fun Throwable.toBooksLoadFailure(): BooksFailure = when (this) {
    is UnknownHostException, is NoRouteToHostException, is ConnectException -> BooksFailure.LOAD_NETWORK

    is HttpStatusError -> when (status) {
        HttpURLConnection.HTTP_UNAUTHORIZED -> BooksFailure.LOAD_UNAUTHENTICATED
        HttpURLConnection.HTTP_FORBIDDEN -> BooksFailure.LOAD_FORBIDDEN
        in HttpURLConnection.HTTP_INTERNAL_ERROR..LAST_SERVER_ERROR_STATUS -> BooksFailure.LOAD_SERVER
        else -> BooksFailure.LOAD_FAILED
    }

    else -> BooksFailure.LOAD_FAILED
}
