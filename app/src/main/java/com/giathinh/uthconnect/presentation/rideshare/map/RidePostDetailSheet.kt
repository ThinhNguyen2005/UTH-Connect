package com.giathinh.uthconnect.presentation.rideshare.map

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.component.BadgeTone
import com.giathinh.uthconnect.core.designsystem.component.UthFormBottomSheet
import com.giathinh.uthconnect.core.designsystem.component.UthPrimaryButton
import com.giathinh.uthconnect.core.designsystem.component.UthStatusBadge
import com.giathinh.uthconnect.core.designsystem.component.uthInputFieldColors
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.core.designsystem.theme.UthTheme
import com.giathinh.uthconnect.domain.model.DetourEstimate
import com.giathinh.uthconnect.domain.model.RideCandidate
import com.giathinh.uthconnect.domain.model.RideDirection
import com.giathinh.uthconnect.domain.model.RideRole
import com.giathinh.uthconnect.domain.model.RideShareFailure
import com.giathinh.uthconnect.domain.model.RideShareRules
import com.giathinh.uthconnect.domain.model.RideVehicle
import com.giathinh.uthconnect.domain.model.UthCampus

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RidePostDetailSheet(
    candidate: RideCandidate,
    displayDirection: RideDirection,
    displayOriginCampus: UthCampus?,
    displayDestinationCampus: UthCampus?,
    isOwnPost: Boolean,
    requestSeats: Int,
    requestIntro: String,
    isSendingRequest: Boolean,
    requestError: RideShareFailure?,
    onSeatsChange: (Int) -> Unit,
    onIntroChange: (String) -> Unit,
    onSendRequest: () -> Unit,
    onManageOwnPost: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val post = candidate.post
    val groupRide = post.role == RideRole.DRIVER && post.vehicle == RideVehicle.CAR
    val maxSeats = post.seatsLeft.coerceIn(0, if (groupRide) RideShareRules.SEATS_MAX else 1)
    val routeSummary = formatRideRouteSummary(
        areaLabel = post.areaLabel,
        direction = displayDirection,
        originCampus = displayOriginCampus,
        destinationCampus = displayDestinationCampus,
    )

    UthFormBottomSheet(
        title = stringResource(R.string.rideshare_detail_title),
        subtitle = routeSummary,
        onDismiss = onDismiss,
        modifier = modifier,
        dismissEnabled = !isSendingRequest,
        closeContentDescription = stringResource(R.string.rideshare_detail_close_cd),
        footerBanner = requestError?.let { error ->
            {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = UthTheme.extendedColors.dangerContainer,
                    contentColor = UthTheme.extendedColors.onDangerContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = stringResource(error.messageRes()),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(
                            horizontal = UthDimens.Spacing.Md,
                            vertical = UthDimens.Spacing.Sm,
                        ),
                    )
                }
            }
        },
        footer = {
            if (post.isSample) {
                Text(stringResource(R.string.ride_sample_only))
            } else if (isOwnPost) {
                Button(
                    onClick = onManageOwnPost,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(text = stringResource(R.string.rideshare_detail_manage_post))
                }
            } else {
                UthPrimaryButton(
                    text = stringResource(R.string.rideshare_detail_send_request),
                    onClick = onSendRequest,
                    enabled = post.seatsLeft > 0,
                    loading = isSendingRequest,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
    ) {
        RideAuthorHeader(
            name = post.author.displayName,
            verified = post.author.studentVerified,
            role = post.role,
            areaLabel = post.areaLabel,
        )

        DetourAndTimingInfo(
            departureAtText = formatRideDeparture(post.departureAt),
            estimate = candidate.estimate,
        )

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
            verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs),
        ) {
            UthStatusBadge(
                text = stringResource(R.string.rideshare_seats_left_total, post.seatsLeft, post.seatsTotal),
                tone = if (post.seatsLeft > 0) BadgeTone.Info else BadgeTone.Neutral,
                icon = null,
            )
            UthStatusBadge(
                text = stringResource(post.cost.labelRes()),
                tone = BadgeTone.Accent,
                icon = null,
            )
            if (post.role == RideRole.DRIVER) {
                post.vehicle?.let { vehicle ->
                    VehicleBadge(vehicle = vehicle)
                }
                if (post.hasSpareHelmet) {
                    SpareHelmetBadge()
                }
            }
        }

        Text(
            text = stringResource(
                R.string.rideshare_detail_gender_pref,
                stringResource(post.genderPreference.rideLabelRes()),
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )

        RideNoteCard(note = post.note)

        PrivacyHintBanner()

        if (isOwnPost) {
            Surface(
                shape = MaterialTheme.shapes.small,
                color = UthTheme.extendedColors.infoContainer,
                contentColor = UthTheme.extendedColors.onInfoContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = stringResource(R.string.rideshare_detail_own_post_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(UthDimens.Spacing.Md),
                )
            }
        } else if (!post.isSample && maxSeats > 0) {
            SeatRequestSection(
                selectedSeats = requestSeats.coerceIn(RideShareRules.SEATS_MIN, maxSeats),
                maxSeats = maxSeats,
                intro = requestIntro,
                onSeatsChange = onSeatsChange,
                onIntroChange = onIntroChange,
            )
        }
    }
}

@Composable
private fun RideAuthorHeader(
    name: String,
    verified: Boolean,
    role: RideRole,
    areaLabel: String,
) {
    Column(verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
        ) {
            Text(
                text = name.ifBlank { stringResource(role.shortLabelRes()) },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (verified) {
                Icon(
                    painter = painterResource(R.drawable.ic_verified_shield),
                    contentDescription = stringResource(R.string.rideshare_verified_badge),
                    tint = UthTheme.extendedColors.success,
                    modifier = Modifier.size(UthDimens.Size.IconInline),
                )
            }
            UthStatusBadge(
                text = stringResource(role.shortLabelRes()),
                tone = if (role == RideRole.DRIVER) BadgeTone.Info else BadgeTone.Warning,
                icon = null,
            )
        }
        if (areaLabel.isNotBlank()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    painter = painterResource(R.drawable.ic_ride_location),
                    contentDescription = null,
                    tint = UthTheme.extendedColors.textSecondary,
                    modifier = Modifier.size(UthDimens.Size.IconCompact),
                )
                Spacer(Modifier.width(UthDimens.Spacing.Xs))
                Text(
                    text = areaLabel,
                    style = MaterialTheme.typography.bodyMedium,
                    color = UthTheme.extendedColors.textSecondary,
                )
            }
        }
    }
}

@Composable
private fun DetourAndTimingInfo(
    departureAtText: String,
    estimate: DetourEstimate?,
) {
    Column(verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                painter = painterResource(R.drawable.ic_ride_schedule),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(UthDimens.Size.IconInline),
            )
            Spacer(Modifier.width(UthDimens.Spacing.Sm))
            Text(
                text = stringResource(R.string.rideshare_detail_departure, departureAtText),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        if (estimate != null) {
            val km = estimate.extraMeters / 1000.0
            val textRes = if (estimate.isEstimateFallback) {
                R.string.rideshare_detour_fallback
            } else {
                R.string.rideshare_detour_estimate
            }
            Text(
                text = stringResource(textRes, km, estimate.extraMinutes),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun VehicleBadge(vehicle: RideVehicle) {
    Surface(
        shape = MaterialTheme.shapes.extraSmall,
        color = UthTheme.extendedColors.surfaceSubtle,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = UthDimens.Spacing.Sm, vertical = UthDimens.Spacing.Xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs),
        ) {
            Icon(
                painter = painterResource(
                    if (vehicle == RideVehicle.MOTORBIKE) R.drawable.ic_ride_motorbike else R.drawable.ic_ride_car,
                ),
                contentDescription = null,
                modifier = Modifier.size(UthDimens.Size.IconBadge),
            )
            Text(
                text = stringResource(vehicle.labelRes()),
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}

@Composable
private fun SpareHelmetBadge() {
    Surface(
        shape = MaterialTheme.shapes.extraSmall,
        color = UthTheme.extendedColors.successContainer,
        contentColor = UthTheme.extendedColors.onSuccessContainer,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = UthDimens.Spacing.Sm, vertical = UthDimens.Spacing.Xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_ride_helmet),
                contentDescription = null,
                modifier = Modifier.size(UthDimens.Size.IconBadge),
            )
            Text(
                text = stringResource(R.string.rideshare_spare_helmet_badge),
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}

@Composable
private fun RideNoteCard(note: String) {
    Column(verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs)) {
        Text(
            text = stringResource(R.string.rideshare_detail_note_label),
            style = MaterialTheme.typography.labelLarge,
            color = UthTheme.extendedColors.textSecondary,
        )
        Surface(
            shape = MaterialTheme.shapes.small,
            color = UthTheme.extendedColors.surfaceSubtle,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = note.ifBlank { stringResource(R.string.rideshare_detail_no_note) },
                style = MaterialTheme.typography.bodyMedium,
                color = if (note.isNotBlank()) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    UthTheme.extendedColors.textSecondary
                },
                modifier = Modifier.padding(UthDimens.Spacing.Md),
            )
        }
    }
}

@Composable
private fun PrivacyHintBanner() {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = UthTheme.extendedColors.infoContainer,
        contentColor = UthTheme.extendedColors.onInfoContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(UthDimens.Spacing.Md),
            horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
            verticalAlignment = Alignment.Top,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_ride_shield),
                contentDescription = null,
                modifier = Modifier.size(UthDimens.Size.IconInline),
            )
            Column(verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xxs)) {
                Text(
                    text = stringResource(R.string.rideshare_privacy_radius_hint),
                    style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    text = stringResource(R.string.rideshare_detail_privacy_note),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

@Composable
private fun SeatRequestSection(
    selectedSeats: Int,
    maxSeats: Int,
    intro: String,
    onSeatsChange: (Int) -> Unit,
    onIntroChange: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm)) {
        Text(
            text = stringResource(R.string.rideshare_detail_seats_label),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Md),
        ) {
            FilledTonalIconButton(
                onClick = { onSeatsChange(selectedSeats - 1) },
                enabled = selectedSeats > RideShareRules.SEATS_MIN,
                modifier = Modifier.size(UthDimens.RideShare.SeatButtonSize),
            ) {
                Text(text = "−", style = MaterialTheme.typography.titleMedium)
            }
            Text(
                text = stringResource(R.string.rideshare_seats_count, selectedSeats),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            FilledTonalIconButton(
                onClick = { onSeatsChange(selectedSeats + 1) },
                enabled = selectedSeats < maxSeats,
                modifier = Modifier.size(UthDimens.RideShare.SeatButtonSize),
            ) {
                Text(text = "+", style = MaterialTheme.typography.titleMedium)
            }
        }
        OutlinedTextField(
            value = intro,
            onValueChange = onIntroChange,
            label = { Text(stringResource(R.string.rideshare_detail_intro_label)) },
            placeholder = { Text(stringResource(R.string.rideshare_detail_intro_hint)) },
            colors = uthInputFieldColors(),
            shape = UthDimens.Radius.LgShape,
            maxLines = 3,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
internal fun formatRideRouteSummary(
    areaLabel: String,
    direction: RideDirection,
    originCampus: UthCampus?,
    destinationCampus: UthCampus?,
): String {
    val originText = originCampus?.let { stringResource(it.rideShortLabelRes()) }
        ?: areaLabel.ifBlank { stringResource(direction.labelRes()) }
    val destinationText = destinationCampus?.let { stringResource(it.rideShortLabelRes()) }
        ?: areaLabel.ifBlank { stringResource(direction.labelRes()) }
    return when (direction) {
        RideDirection.TO_CAMPUS,
        RideDirection.FROM_CAMPUS,
        -> stringResource(R.string.rideshare_route_format, originText, destinationText)

        RideDirection.CAMPUS_TO_CAMPUS -> {
            if (originCampus != null && destinationCampus != null) {
                stringResource(
                    R.string.rideshare_route_format,
                    stringResource(originCampus.rideShortLabelRes()),
                    stringResource(destinationCampus.rideShortLabelRes()),
                )
            } else {
                stringResource(R.string.rideshare_direction_campus_to_campus)
            }
        }
    }
}
