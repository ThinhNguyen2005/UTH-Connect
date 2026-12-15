package com.giathinh.uthconnect.presentation.reels

import androidx.compose.runtime.Immutable
import com.giathinh.uthconnect.domain.model.ReelSourceMetadata
import com.giathinh.uthconnect.domain.model.ReelVideo
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.ImmutableSet
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.persistentSetOf

@Immutable
data class ReelsUiState(
    val isLoading: Boolean = true,
    val failed: Boolean = false,
    val videos: ImmutableList<ReelVideo> = persistentListOf(),
    val pendingLikes: ImmutableSet<String> = persistentSetOf(),
    val resolvedMetadata: ImmutableMap<String, ReelSourceMetadata> = persistentMapOf(),
    val muted: Boolean = true,
    val message: ReelsMessage? = null,
)

enum class ReelsMessage { LOGIN_REQUIRED, LIKE_FAILED }
