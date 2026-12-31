package com.giathinh.uthconnect.presentation.rideshare.match

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.component.UthCard
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens

@Composable
internal fun RideRatingCard(state: RideRatingState, completed: Boolean, onRate: (Int?) -> Unit) {
    val rating = state.rating
    if (rating == null && !state.failed) return
    UthCard {
        if (rating != null) {
            Text(
                text = if (rating.count > 0) {
                    stringResource(R.string.ride_rating, rating.average, rating.count)
                } else {
                    stringResource(R.string.ride_no_rating)
                },
                style = MaterialTheme.typography.labelLarge,
            )
            if (rating.mine != null) {
                Text(stringResource(R.string.ride_rated, rating.mine))
            } else if (completed) {
                RatingInput(state.busy, onRate)
            }
        }
        if (state.failed) {
            Text(stringResource(R.string.ride_error), color = MaterialTheme.colorScheme.error)
            TextButton(onClick = { onRate(null) }) { Text(stringResource(R.string.rideshare_retry)) }
        }
    }
}

@Composable
private fun RatingInput(busy: Boolean, onRate: (Int) -> Unit) {
    var selected by rememberSaveable { mutableIntStateOf(0) }
    Text(stringResource(R.string.ride_rate), style = MaterialTheme.typography.titleSmall)
    Row(horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs)) {
        for (star in 1..5) {
            IconButton(onClick = { selected = star }, enabled = !busy) {
                Icon(
                    Icons.Filled.Star,
                    contentDescription = stringResource(R.string.ride_star, star),
                    tint = if (star <= selected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.outline
                    },
                )
            }
        }
    }
    Button(onClick = { onRate(selected) }, enabled = selected > 0 && !busy) {
        Text(stringResource(R.string.ride_send))
    }
}
