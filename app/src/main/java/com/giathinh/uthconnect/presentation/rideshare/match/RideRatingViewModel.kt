package com.giathinh.uthconnect.presentation.rideshare.match

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.giathinh.uthconnect.domain.model.RideRating
import com.giathinh.uthconnect.domain.usecase.rideshare.ManageRideExtrasUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

data class RideRatingState(
    val rating: RideRating? = null,
    val busy: Boolean = false,
    val failed: Boolean = false,
)

@HiltViewModel
class RideRatingViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val extras: ManageRideExtrasUseCase,
) : ViewModel() {
    private val matchId = checkNotNull(savedStateHandle.get<String>("matchId"))
    private val state = MutableStateFlow(RideRatingState())
    val uiState = state.asStateFlow()

    init {
        load()
    }

    fun load(stars: Int? = null) {
        if (state.value.busy || (stars != null && state.value.rating?.mine != null)) return
        state.value = state.value.copy(busy = true, failed = false)
        viewModelScope.launch {
            state.value = extras.rating(matchId, stars).fold(
                onSuccess = { RideRatingState(rating = it) },
                onFailure = { state.value.copy(busy = false, failed = true) },
            )
        }
    }
}
