package com.giathinh.uthconnect.presentation.rideshare.map

import com.giathinh.uthconnect.domain.model.RideCandidate
import com.giathinh.uthconnect.domain.model.RideDirection
import com.giathinh.uthconnect.domain.model.RideMatchStatus
import com.giathinh.uthconnect.domain.model.RideMatchSummary
import com.giathinh.uthconnect.domain.model.RidePostSummary
import com.giathinh.uthconnect.domain.model.RideRole
import com.giathinh.uthconnect.domain.usecase.rideshare.RideSearch
import com.giathinh.uthconnect.domain.usecase.rideshare.RideSearchMemory
import kotlinx.collections.immutable.toImmutableList

internal class RideSearchState(private val account: String?, private val memory: RideSearchMemory?) {
    private var initialized = false

    fun save(filters: RideMapFilters) {
        if (filters.eventStart != null || account.isNullOrBlank()) return
        initialized = true
        memory?.remember(account, RideSearch(filters.campus, filters.direction, filters.role ?: RideRole.DRIVER))
    }

    fun filters(
        current: RideMapFilters,
        open: RidePostSummary?,
        posts: List<RidePostSummary>,
        connected: Boolean,
    ): RideMapFilters = when {
        current.eventStart != null || connected -> current

        open != null -> open.search().also(::save)

        initialized -> current

        else -> {
            initialized = true
            val recent = account?.let { memory?.recall(it) }
            recent?.let { RideMapFilters(it.direction, it.campus, it.lookingFor) }
                ?: posts.firstOrNull()?.search() ?: current
        }
    }

    private fun RidePostSummary.search() = RideMapFilters(
        direction = direction,
        campus = if (direction == RideDirection.TO_CAMPUS) {
            destinationCampus ?: RideMapFilters().campus
        } else {
            originCampus ?: RideMapFilters().campus
        },
        role = if (role == RideRole.DRIVER) RideRole.PASSENGER else RideRole.DRIVER,
    )
}

internal fun RideShareMapUiState.withMatches(items: List<RideMatchSummary>): RideShareMapUiState {
    val confirmed = items.firstOrNull { it.status == RideMatchStatus.CONFIRMED }
    val pending = items.filter { it.status == RideMatchStatus.PENDING }
    return copy(
        matches = items.toImmutableList(),
        activeMatch = confirmed ?: pending.firstOrNull { it.isTargetAuthor } ?: pending.firstOrNull(),
        activeMatchCount = pending.size + items.count { it.status == RideMatchStatus.CONFIRMED },
    )
}

internal val RideShareMapUiState.canRefreshCandidates: Boolean
    get() = !connected && loadState == RideShareMapLoadState.Content && !isSendingRequest &&
        selectedPostId == null && !isFilterSheetOpen

internal fun RideShareMapUiState.withCandidates(
    items: List<RideCandidate>,
    dismissed: Set<String>,
): RideShareMapUiState {
    val pending = matches.filter { it.status == RideMatchStatus.PENDING }
    val available = items.filterNot { candidate ->
        candidate.post.id in ownPostIds || pending.any {
            it.targetPostId == candidate.post.id || it.requesterPostId == candidate.post.id ||
                it.counterpartId == candidate.post.author.id
        }
    }.toImmutableList()
    val next = available.firstOrNull()?.takeIf {
        myOpenPost?.role == RideRole.DRIVER && it.post.role == RideRole.PASSENGER &&
            !it.post.isSample && it.post.id !in dismissed && pending.none { match -> match.isTargetAuthor }
    }
    return copy(candidates = available, suggestion = next)
}
