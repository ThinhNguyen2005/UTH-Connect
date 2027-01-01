@file:Suppress("TooManyFunctions")

package com.giathinh.uthconnect.presentation.rideshare.tracking

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.component.UthCard
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.domain.model.RideOperation
import com.giathinh.uthconnect.domain.model.RidePhase
import com.giathinh.uthconnect.domain.model.RideTracking
import com.giathinh.uthconnect.domain.model.RideUpdate
import com.giathinh.uthconnect.presentation.common.map.MapPin
import com.giathinh.uthconnect.presentation.common.map.MapPinKind
import com.giathinh.uthconnect.presentation.common.map.UthOsmMapCanvas
import kotlinx.collections.immutable.persistentListOf
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private typealias Send = (RideUpdate) -> Unit

private fun Instant.clock(): String = DateTimeFormatter.ofPattern("HH:mm · dd/MM")
    .withZone(ZoneId.systemDefault()).format(this)

internal fun RidePhase.label() = when (this) {
    RidePhase.INVITED -> R.string.rt_invited
    RidePhase.CONFIRMED -> R.string.rt_confirmed
    RidePhase.PICKUP -> R.string.rt_pickup
    RidePhase.WAITING -> R.string.rt_waiting
    RidePhase.RIDING -> R.string.rt_riding
    RidePhase.ENDING -> R.string.rt_ending
    RidePhase.DONE -> R.string.rt_done
    RidePhase.COMPLETED -> R.string.rt_completed
    RidePhase.CANCELLED -> R.string.rt_cancelled
    RidePhase.UNCONFIRMED -> R.string.rt_unconfirmed
    RidePhase.EXPIRED -> R.string.rt_expired
    RidePhase.NO_SHOW -> R.string.rt_no_show
}

@Composable
internal fun TrackingScreen(state: TrackingState, back: () -> Unit, open: () -> Unit, send: Send) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = back) { Text(stringResource(R.string.rt_back)) }
            Text(stringResource(R.string.rt_title), style = MaterialTheme.typography.titleLarge)
        }
        if (state.busy || (state.ride == null && !state.failed)) LinearProgressIndicator(Modifier.fillMaxWidth())
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(UthDimens.Spacing.Lg),
            verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Md),
        ) {
            if (state.failed) Text(stringResource(R.string.rt_error), color = MaterialTheme.colorScheme.error)
            state.ride?.let { ride ->
                UthCard(Modifier.fillMaxWidth()) {
                    Heading(ride.phase.label())
                    if (ride.phase != RidePhase.INVITED) {
                        ride.name?.let { Text(it) }
                    }
                    ride.deadline?.takeIf { ride.phase.active }?.let {
                        Text(stringResource(R.string.rt_until, it.clock()))
                    }
                    PhaseControls(ride, state.remaining, send)
                    if (ride.phase != RidePhase.INVITED) {
                        TextButton(onClick = open) { Text(stringResource(R.string.rt_open)) }
                    }
                }
                if (ride.phase.active) {
                    Safety(ride, send)
                    if (ride.phase != RidePhase.ENDING) {
                        Location(ride, send)
                        ShareOptions(state, ride, send)
                    }
                }
                if (ride.history.isNotEmpty()) {
                    Heading(R.string.rt_timeline)
                    ride.history.forEach { (phase, time) -> Text(time.clock() + "   " + stringResource(phase.label())) }
                }
            }
        }
    }
}

@Composable
private fun Heading(title: Int) {
    Text(
        stringResource(title),
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(vertical = UthDimens.Spacing.Sm),
    )
}

@Composable
private fun Action(title: Int, operation: RideOperation, send: Send, value: String = "", enabled: Boolean = true) {
    OutlinedButton(
        onClick = { send(RideUpdate(operation, value)) },
        enabled = enabled,
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.small,
    ) { Text(stringResource(title)) }
}

@Composable
private fun PhaseControls(ride: RideTracking, remaining: Int?, send: Send) {
    when (ride.phase) {
        RidePhase.INVITED -> {
            Text(listOfNotNull(ride.name, ride.campus, ride.departure?.clock()).joinToString(" · "))
            Action(R.string.rt_accept, RideOperation.ACCEPT, send)
            Action(R.string.rt_decline, RideOperation.DECLINE, send)
        }

        RidePhase.CONFIRMED -> Reservations(ride, send)

        RidePhase.PICKUP -> if (ride.driver) Action(R.string.rt_arrive, RideOperation.ARRIVE, send)

        RidePhase.WAITING -> Pickup(ride, remaining, send)

        RidePhase.ENDING -> Text(stringResource(R.string.rt_wait))

        else -> Unit
    }
    if (ride.mayEnd) {
        val endLabel = if (ride.driver) R.string.rt_arrived else R.string.rt_exit
        ConfirmAction(endLabel) { send(RideUpdate(RideOperation.END)) }
    }
    val canExtend = ride.phase.active && ride.phase != RidePhase.ENDING
    if (ride.extend && ride.driver && canExtend) {
        Action(R.string.rt_extend, RideOperation.EXTEND, send)
    }
}

@Composable
private fun Reservations(ride: RideTracking, send: Send) {
    if (ride.seats > 1) {
        Text(stringResource(R.string.rt_seats, ride.seats - 1, ride.pending))
        if (ride.canInvite) {
            var student by remember { mutableStateOf("") }
            OutlinedTextField(student, { student = it.take(20) }, label = { Text(stringResource(R.string.rt_student)) })
            Action(R.string.rt_invite, RideOperation.INVITE, send, student.trim(), student.isNotBlank())
        }
        if (!ride.driver) ConfirmAction(R.string.rt_release) { send(RideUpdate(RideOperation.RELEASE)) }
    } else if (ride.driver) {
        if (!ride.canStart) Text(stringResource(R.string.rt_early))
        Action(R.string.rt_start, RideOperation.START, send, enabled = ride.canStart)
    }
}

@Composable
private fun ConfirmAction(label: Int, action: () -> Unit) {
    var confirming by remember { mutableStateOf(false) }
    Button(onClick = { confirming = true }, shape = MaterialTheme.shapes.small) { Text(stringResource(label)) }
    if (confirming) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text(stringResource(label)) },
            confirmButton = {
                Button(onClick = {
                    confirming = false
                    action()
                }) { Text(stringResource(R.string.rt_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { confirming = false }) { Text(stringResource(R.string.rt_back)) }
            },
        )
    }
}

@Composable
private fun Pickup(ride: RideTracking, remaining: Int?, send: Send) {
    if (ride.locked || ride.renew) Text(stringResource(R.string.rt_locked))
    if (ride.driver) {
        var code by remember { mutableStateOf("") }
        OutlinedTextField(
            code,
            { code = it.filter(Char::isDigit).take(4) },
            label = { Text(stringResource(R.string.rt_pin)) },
        )
        remaining?.let { Text(stringResource(R.string.rt_wrong, it), color = MaterialTheme.colorScheme.error) }
        Action(R.string.rt_board, RideOperation.PIN, send, code, code.length == 4 && !ride.locked && !ride.renew)
    } else {
        Text(stringResource(R.string.rt_pin_hint))
        ride.pin?.let { Text(it, style = MaterialTheme.typography.headlineLarge) }
        if (ride.renew) Action(R.string.rt_renew, RideOperation.RENEW, send)
    }
    if (ride.noShow) {
        var reason by remember { mutableStateOf("") }
        OutlinedTextField(reason, { reason = it.take(250) }, label = { Text(stringResource(R.string.rt_reason)) })
        Action(R.string.rt_missed, RideOperation.NO_SHOW, send, reason, reason.isNotBlank())
    }
}

@Composable
private fun Location(ride: RideTracking, send: Send) {
    UthCard(Modifier.fillMaxWidth()) {
        Heading(R.string.rt_title)
        val now = Instant.now()
        val fix = ride.location?.takeIf { it.visibleAt(now) }
        if (fix != null) {
            Text(stringResource(if (fix.freshAt(now)) R.string.rt_live else R.string.rt_stale, fix.at.clock()))
            if (ride.estimatedMinutes != null && ride.distance != null) {
                Text(stringResource(R.string.rt_estimate, ride.distance, ride.estimatedMinutes))
            }
            UthOsmMapCanvas(
                pins = persistentListOf(MapPin("car", fix.point, MapPinKind.DRIVER)),
                route = persistentListOf(),
                privacyCircles = persistentListOf(),
                center = fix.point,
                onPinClick = {},
                modifier = Modifier.fillMaxWidth().height(UthDimens.Size.MapPreviewHeight),
            )
        } else {
            Text(stringResource(R.string.rt_unavailable))
        }
        if (ride.driver) {
            Text(stringResource(R.string.rt_privacy), style = MaterialTheme.typography.bodySmall)
            if (ride.gps) Action(R.string.rt_stop_gps, RideOperation.STOP_GPS, send)
            if (!ride.gps || fix == null) Action(R.string.rt_gps, RideOperation.GPS, send)
            Consent(ride, send)
        }
    }
}

@Composable
private fun Toggle(label: Int, checked: Boolean, change: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked, onCheckedChange = change)
        Text(stringResource(label))
    }
}

private fun flags(gps: Boolean, identity: Boolean) = (if (gps) "G" else "") + (if (identity) "I" else "")

@Composable
private fun Consent(ride: RideTracking, send: Send) {
    var gps by remember(ride.forward, ride.gps) { mutableStateOf(ride.forward) }
    var name by remember(ride.identify) { mutableStateOf(ride.identify) }
    if (ride.gps) Toggle(R.string.rt_forward, gps) { gps = it }
    Toggle(R.string.rt_identify, name) { name = it }
    if (gps != ride.forward || name != ride.identify) {
        Action(R.string.rt_save, RideOperation.OPTIONS, send, flags(gps, name))
    }
}

@Composable
private fun ShareOptions(state: TrackingState, ride: RideTracking, send: Send) {
    var gps by remember(ride.forward) { mutableStateOf(false) }
    var identity by remember(ride.identify) { mutableStateOf(false) }
    val options = flags(gps, identity)
    UthCard(Modifier.fillMaxWidth()) {
        Heading(R.string.rt_share_title)
        Text(stringResource(R.string.rt_share_hint))
        ride.linkExpiry?.let {
            Text(stringResource(R.string.rt_link, ride.views, it.clock()))
            if (state.revoking == ride.linkKey) Text(stringResource(R.string.rt_pending))
            Action(R.string.rt_revoke, RideOperation.REVOKE, send, ride.linkKey)
        }
        if (ride.forward) Toggle(R.string.rt_share_gps, gps) { gps = it }
        if (ride.identify) Toggle(R.string.rt_share_id, identity) { identity = it }
        Action(R.string.rt_preview, RideOperation.PREVIEW, send, options)
        if (state.previewOptions == options) {
            Text(
                listOfNotNull(stringResource(ride.phase.label()), ride.campus, state.preview)
                    .filter(String::isNotBlank).joinToString(" · "),
            )
            Action(R.string.rt_share, RideOperation.SHARE, send, options)
        }
    }
}

@Composable
private fun Safety(ride: RideTracking, send: Send) {
    var expanded by remember { mutableStateOf(false) }
    UthCard(Modifier.fillMaxWidth()) {
        TextButton(onClick = { expanded = !expanded }) { Text(stringResource(R.string.rt_safety)) }
        if (ride.incident || expanded) Text(stringResource(R.string.rt_emergency))
        if (ride.incident) {
            Text(stringResource(if (ride.assigned) R.string.rt_assigned else R.string.rt_sent))
            if (ride.viewing) Text(stringResource(R.string.rt_viewing))
            if (ride.sharing) {
                Action(R.string.rt_stop_help, RideOperation.STOP_HELP, send)
                Action(R.string.rt_extra, RideOperation.HELP, send)
            } else {
                Action(R.string.rt_once, RideOperation.ONCE, send)
                Action(R.string.rt_help, RideOperation.HELP, send)
            }
        } else if (expanded) {
            Report(send)
        }
    }
}

@Composable
private fun Report(send: Send) {
    var category by remember { mutableStateOf("DANGER") }
    var details by remember { mutableStateOf("") }
    listOf(
        "DANGER" to R.string.rt_danger,
        "ACCIDENT" to R.string.rt_accident,
        "ROUTE" to R.string.rt_route,
        "OTHER" to R.string.rt_other,
    ).forEach { (key, label) ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            RadioButton(category == key, { category = key })
            Text(stringResource(label))
        }
    }
    OutlinedTextField(details, { details = it.take(500) }, label = { Text(stringResource(R.string.rt_details)) })
    if (details.isNotBlank()) {
        ConfirmAction(R.string.rt_report) { send(RideUpdate(RideOperation.REPORT, category, details)) }
    }
}
