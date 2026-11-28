package com.giathinh.uthconnect.presentation.reels

import com.giathinh.uthconnect.domain.model.ReelVideo

data class ReelsUiState(
    val isLoading: Boolean = true,
    val failed: Boolean = false,
    val videos: List<ReelVideo> = emptyList(),
    val pendingLikes: Set<String> = emptySet(),
    val muted: Boolean = true,
    val message: ReelsMessage? = null,
)

enum class ReelsMessage { LOGIN_REQUIRED, LIKE_FAILED }
