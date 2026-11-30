package com.giathinh.uthconnect.presentation.reels

sealed interface ReelsAction {
    data object SignIn : ReelsAction
    data object Retry : ReelsAction
    data class ToggleLike(val reelId: String) : ReelsAction
    data object ToggleMute : ReelsAction
    data object MessageShown : ReelsAction
}
