package com.giathinh.uthconnect.presentation.rideshare.mine

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.component.UthCard
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.domain.model.WeeklyRide
import com.giathinh.uthconnect.presentation.rideshare.match.formatRideDateTime
import com.giathinh.uthconnect.presentation.rideshare.match.formatRideRoute
import com.giathinh.uthconnect.presentation.rideshare.match.shortLabelRes
import java.time.DayOfWeek
import java.time.Instant
import java.time.format.TextStyle
import java.util.Locale

@Composable
internal fun WeeklyRideCard(schedule: WeeklyRide, busy: Boolean, onEdit: () -> Unit, onPublish: () -> Unit) {
    var confirming by remember(schedule) { mutableStateOf(false) }
    val route = formatRideRoute(
        LocalContext.current,
        schedule.direction,
        schedule.origin,
        schedule.destination,
        schedule.area,
    )
    val title = stringResource(schedule.role.shortLabelRes()) + " · " + route
    val time = formatRideDateTime(schedule.next)
    val locale = LocalContext.current.resources.configuration.locales[0]
    UthCard(modifier = Modifier.fillMaxWidth()) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        Text(schedule.days.joinToString(" · ") { it.getDisplayName(TextStyle.SHORT, locale) })
        Text(stringResource(R.string.ride_next, time), color = MaterialTheme.colorScheme.primary)
        TextButton(enabled = !busy, onClick = onEdit) { Text(stringResource(R.string.ride_weekly)) }
        if (schedule.canConfirm(Instant.now())) {
            Button(enabled = !busy, onClick = { confirming = true }) {
                Text(stringResource(R.string.ride_confirm, time))
            }
        }
    }
    if (confirming) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text(stringResource(R.string.ride_confirm, time)) },
            text = { Text(title + "\n" + stringResource(R.string.ride_reuse)) },
            confirmButton = {
                TextButton(onClick = {
                    confirming = false
                    onPublish()
                }) { Text(stringResource(R.string.ride_publish)) }
            },
            dismissButton = {
                TextButton(onClick = { confirming = false }) { Text(stringResource(R.string.ride_cancel)) }
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RideWeekdayDialog(initial: Set<DayOfWeek>, dismiss: () -> Unit, save: (Set<DayOfWeek>) -> Unit) {
    var days by remember(initial) { mutableStateOf(initial) }
    val locale: Locale = LocalContext.current.resources.configuration.locales[0]
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(stringResource(R.string.ride_weekly)) },
        text = {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm)) {
                Text(stringResource(R.string.ride_weekly_help))
                DayOfWeek.values().forEach { day ->
                    FilterChip(
                        selected = day in days,
                        onClick = { days = if (day in days) days - day else days + day },
                        label = { Text(day.getDisplayName(TextStyle.SHORT, locale)) },
                    )
                }
            }
        },
        confirmButton = {
            TextButton(enabled = days != initial, onClick = { save(days) }) {
                Text(stringResource(if (days.isEmpty()) R.string.ride_stop else R.string.ride_save))
            }
        },
        dismissButton = {
            TextButton(onClick = dismiss) { Text(stringResource(R.string.ride_cancel)) }
        },
    )
}
