package com.giathinh.uthconnect.presentation.rideshare.create

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.component.UthPrimaryButton
import com.giathinh.uthconnect.core.designsystem.component.uthInputFieldColors
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.core.designsystem.theme.UthTheme
import com.giathinh.uthconnect.domain.model.GenderPreference
import com.giathinh.uthconnect.domain.model.RideCost
import com.giathinh.uthconnect.domain.model.RideDirection
import com.giathinh.uthconnect.domain.model.RideGender
import com.giathinh.uthconnect.domain.model.RideInputField
import com.giathinh.uthconnect.domain.model.RideRole
import com.giathinh.uthconnect.domain.model.RideShareRules
import com.giathinh.uthconnect.domain.model.RideTiming
import com.giathinh.uthconnect.domain.model.RideVehicle
import com.giathinh.uthconnect.domain.model.UthCampus
import com.giathinh.uthconnect.presentation.rideshare.map.labelRes
import com.giathinh.uthconnect.presentation.rideshare.map.messageRes
import com.giathinh.uthconnect.presentation.rideshare.map.rideFullLabelRes
import com.giathinh.uthconnect.presentation.rideshare.map.rideLabelRes

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateRidePostScreen(
    uiState: CreateRidePostUiState,
    onAction: (CreateRidePostAction) -> Unit,
    onNavigateBack: () -> Unit,
    onPickLocation: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showTimePicker by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    LaunchedEffect(uiState.validationNonce) {
        if (uiState.fieldError != null || uiState.submitError != null) {
            listState.animateScrollToItem(0)
        }
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .imePadding(),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.rideshare_create_title),
                        style = MaterialTheme.typography.titleLarge,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.rideshare_back),
                        )
                    }
                },
            )
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = UthDimens.Elevation.BottomBar,
            ) {
                UthPrimaryButton(
                    text = stringResource(R.string.rideshare_create_submit),
                    onClick = { onAction(CreateRidePostAction.Submit) },
                    enabled = uiState.canSubmit,
                    loading = uiState.isSubmitting,
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = UthDimens.Spacing.Lg, vertical = UthDimens.Spacing.Md),
                )
            }
        },
    ) { innerPadding ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surface)
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding),
            contentPadding = PaddingValues(bottom = UthDimens.Spacing.Xxl),
        ) {
            val errorRes = uiState.fieldError?.messageRes() ?: uiState.submitError?.messageRes()
            if (errorRes != null) {
                item(key = "error_banner") {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = UthTheme.extendedColors.dangerContainer,
                        contentColor = UthTheme.extendedColors.onDangerContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = UthDimens.Spacing.Lg, vertical = UthDimens.Spacing.Md),
                    ) {
                        Text(
                            text = stringResource(errorRes),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(UthDimens.Spacing.Md),
                        )
                    }
                }
            }
            item(key = "role") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(UthDimens.Spacing.Lg),
                    verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
                ) {
                    StepTitle(stringResource(R.string.rideshare_create_step_role))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
                        verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs),
                    ) {
                        RideRole.entries.forEach { role ->
                            FilterChip(
                                selected = uiState.role == role,
                                onClick = { onAction(CreateRidePostAction.ChangeRole(role)) },
                                label = { Text(stringResource(role.labelRes())) },
                            )
                        }
                    }
                }
            }
            item {
                HorizontalDivider(
                    thickness = UthDimens.Spacing.Sm,
                    color = UthTheme.extendedColors.surfaceSubtle,
                )
            }
            item(key = "route") {
                RouteAndLocationSection(
                    uiState = uiState,
                    onAction = onAction,
                    onPickLocation = onPickLocation,
                )
            }
            item {
                HorizontalDivider(
                    thickness = UthDimens.Spacing.Sm,
                    color = UthTheme.extendedColors.surfaceSubtle,
                )
            }
            item(key = "timing") {
                TimingSection(
                    uiState = uiState,
                    onAction = onAction,
                    onOpenTimePicker = { showTimePicker = true },
                )
            }
            item {
                HorizontalDivider(
                    thickness = UthDimens.Spacing.Sm,
                    color = UthTheme.extendedColors.surfaceSubtle,
                )
            }
            item(key = "seats_cost") {
                SeatsAndCostSection(
                    role = uiState.role,
                    seatsTotal = uiState.seatsTotal,
                    bike = uiState.vehicle == RideVehicle.MOTORBIKE,
                    cost = uiState.cost,
                    onSeatsChange = { onAction(CreateRidePostAction.ChangeSeats(it)) },
                    onCostChange = { onAction(CreateRidePostAction.ChangeCost(it)) },
                )
            }
            item {
                HorizontalDivider(
                    thickness = UthDimens.Spacing.Sm,
                    color = UthTheme.extendedColors.surfaceSubtle,
                )
            }
            item(key = "preferences") {
                PreferencesAndVehicleSection(uiState = uiState, onAction = onAction)
            }
            item {
                HorizontalDivider(
                    thickness = UthDimens.Spacing.Sm,
                    color = UthTheme.extendedColors.surfaceSubtle,
                )
            }
            item(key = "contact_note") {
                ContactAndNoteSection(uiState = uiState, onAction = onAction)
            }
        }
    }

    if (showTimePicker) {
        val pickerState = rememberTimePickerState(
            initialHour = uiState.hour,
            initialMinute = uiState.minute,
            is24Hour = true,
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            confirmButton = {
                Button(
                    onClick = {
                        onAction(CreateRidePostAction.ChangeTime(pickerState.hour, pickerState.minute))
                        showTimePicker = false
                    },
                ) {
                    Text(stringResource(R.string.rideshare_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) {
                    Text(stringResource(R.string.rideshare_cancel))
                }
            },
            text = { TimePicker(state = pickerState) },
        )
    }
}

@Composable
private fun StepTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RouteAndLocationSection(
    uiState: CreateRidePostUiState,
    onAction: (CreateRidePostAction) -> Unit,
    onPickLocation: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(UthDimens.Spacing.Lg),
        verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Md),
    ) {
        StepTitle(stringResource(R.string.rideshare_create_step_direction))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
            verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs),
        ) {
            RideDirection.entries.forEach { direction ->
                FilterChip(
                    selected = uiState.direction == direction,
                    onClick = { onAction(CreateRidePostAction.ChangeDirection(direction)) },
                    label = { Text(stringResource(direction.labelRes())) },
                )
            }
        }
        if (uiState.direction != RideDirection.TO_CAMPUS) {
            CampusSelector(
                label = stringResource(R.string.rideshare_create_origin_campus),
                selected = uiState.originCampus,
                onSelect = { onAction(CreateRidePostAction.ChangeOriginCampus(it)) },
            )
        }
        if (uiState.direction != RideDirection.FROM_CAMPUS) {
            CampusSelector(
                label = stringResource(R.string.rideshare_create_dest_campus),
                selected = uiState.destinationCampus,
                onSelect = { onAction(CreateRidePostAction.ChangeDestinationCampus(it)) },
            )
        }
        if (uiState.needsPin) {
            RideMeetingPoints(uiState, onAction)
            LocationPinFields(
                hasPin = uiState.hasRequiredPin,
                exactAddress = uiState.exactAddress,
                areaLabel = uiState.areaLabel,
                onPickLocation = onPickLocation,
                onAreaLabelChange = { onAction(CreateRidePostAction.ChangeAreaLabel(it)) },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CampusSelector(
    label: String,
    selected: UthCampus,
    onSelect: (UthCampus) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = UthTheme.extendedColors.textSecondary,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
            verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs),
        ) {
            UthCampus.entries.forEach { campus ->
                FilterChip(
                    selected = selected == campus,
                    onClick = { onSelect(campus) },
                    label = { Text(stringResource(campus.rideFullLabelRes())) },
                )
            }
        }
    }
}

@Composable
private fun LocationPinFields(
    hasPin: Boolean,
    exactAddress: String,
    areaLabel: String,
    onPickLocation: () -> Unit,
    onAreaLabelChange: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm)) {
        OutlinedButton(
            onClick = onPickLocation,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = UthDimens.Size.ButtonHeight),
            shape = UthDimens.Radius.LgShape,
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = UthTheme.extendedColors.surfaceSubtle,
            ),
            border = BorderStroke(
                UthDimens.Size.Stroke,
                MaterialTheme.colorScheme.outlineVariant,
            ),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_ride_location),
                contentDescription = null,
                modifier = Modifier.size(UthDimens.Size.IconInline),
            )
            Spacer(Modifier.width(UthDimens.Spacing.Sm))
            Text(
                text = stringResource(
                    if (hasPin) R.string.rideshare_create_change_pin_btn else R.string.rideshare_create_pickup_pin_btn,
                ),
            )
        }
        Text(
            text = if (hasPin && exactAddress.isNotBlank()) {
                stringResource(R.string.rideshare_create_selected_address, exactAddress)
            } else {
                stringResource(R.string.rideshare_create_missing_pin_hint)
            },
            style = MaterialTheme.typography.bodySmall,
            color = if (hasPin) UthTheme.extendedColors.success else UthTheme.extendedColors.textSecondary,
        )
        OutlinedTextField(
            value = areaLabel,
            onValueChange = onAreaLabelChange,
            label = { Text(stringResource(R.string.rideshare_create_area_label)) },
            placeholder = { Text(stringResource(R.string.rideshare_create_area_hint)) },
            supportingText = { Text(stringResource(R.string.rideshare_create_area_helper)) },
            colors = uthInputFieldColors(),
            shape = UthDimens.Radius.LgShape,
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TimingSection(
    uiState: CreateRidePostUiState,
    onAction: (CreateRidePostAction) -> Unit,
    onOpenTimePicker: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(UthDimens.Spacing.Lg),
        verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
    ) {
        StepTitle(stringResource(R.string.rideshare_create_step_timing))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
            verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs),
        ) {
            RideTiming.entries.forEach { timing ->
                FilterChip(
                    selected = uiState.timing == timing,
                    onClick = { onAction(CreateRidePostAction.ChangeTiming(timing)) },
                    label = { Text(stringResource(timing.labelRes())) },
                )
            }
        }
        if (uiState.timing == RideTiming.SCHEDULED) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
                verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs),
            ) {
                FilterChip(
                    selected = uiState.dayOffset == 0,
                    onClick = { onAction(CreateRidePostAction.ChangeDayOffset(0)) },
                    label = { Text(stringResource(R.string.rideshare_create_day_today)) },
                )
                FilterChip(
                    selected = uiState.dayOffset == 1,
                    onClick = { onAction(CreateRidePostAction.ChangeDayOffset(1)) },
                    label = { Text(stringResource(R.string.rideshare_create_day_tomorrow)) },
                )
            }
            OutlinedButton(
                onClick = onOpenTimePicker,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = UthDimens.Size.ButtonHeight),
                shape = UthDimens.Radius.LgShape,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_ride_schedule),
                    contentDescription = null,
                    modifier = Modifier.size(UthDimens.Size.IconInline),
                )
                Spacer(Modifier.width(UthDimens.Spacing.Sm))
                Text(stringResource(R.string.rideshare_create_time_picker_label, uiState.formattedTime))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SeatsAndCostSection(
    role: RideRole,
    seatsTotal: Int,
    bike: Boolean,
    cost: RideCost,
    onSeatsChange: (Int) -> Unit,
    onCostChange: (RideCost) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(UthDimens.Spacing.Lg),
        verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Md),
    ) {
        StepTitle(stringResource(R.string.rideshare_create_step_seats_cost))
        Text(
            text = stringResource(
                if (role == RideRole.DRIVER) {
                    R.string.rideshare_create_seats_driver_label
                } else {
                    R.string.rideshare_create_seats_passenger_label
                },
            ),
            style = MaterialTheme.typography.labelLarge,
            color = UthTheme.extendedColors.textSecondary,
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Md),
        ) {
            FilledTonalIconButton(
                onClick = { onSeatsChange(seatsTotal - 1) },
                enabled = seatsTotal > RideShareRules.SEATS_MIN,
                modifier = Modifier.size(UthDimens.RideShare.SeatButtonSize),
            ) {
                Text(text = "−", style = MaterialTheme.typography.titleMedium)
            }
            Text(
                text = stringResource(R.string.rideshare_seats_count, seatsTotal),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            FilledTonalIconButton(
                onClick = { onSeatsChange(seatsTotal + 1) },
                enabled = !bike && seatsTotal < RideShareRules.SEATS_MAX,
                modifier = Modifier.size(UthDimens.RideShare.SeatButtonSize),
            ) {
                Text(text = "+", style = MaterialTheme.typography.titleMedium)
            }
        }
        Text(
            text = stringResource(R.string.rideshare_create_cost_label),
            style = MaterialTheme.typography.labelLarge,
            color = UthTheme.extendedColors.textSecondary,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
            verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs),
        ) {
            RideCost.entries.forEach { option ->
                FilterChip(
                    selected = cost == option,
                    onClick = { onCostChange(option) },
                    label = { Text(stringResource(option.labelRes())) },
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PreferencesAndVehicleSection(
    uiState: CreateRidePostUiState,
    onAction: (CreateRidePostAction) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(UthDimens.Spacing.Lg),
        verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Md),
    ) {
        StepTitle(stringResource(R.string.rideshare_create_step_preferences))
        Text(
            text = stringResource(R.string.rideshare_create_author_gender),
            style = MaterialTheme.typography.labelLarge,
            color = if (uiState.fieldError == RideInputField.AUTHOR_GENDER) {
                MaterialTheme.colorScheme.error
            } else {
                UthTheme.extendedColors.textSecondary
            },
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
            verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs),
        ) {
            RideGender.entries.forEach { gender ->
                FilterChip(
                    selected = uiState.authorGender == gender,
                    onClick = { onAction(CreateRidePostAction.ChangeAuthorGender(gender)) },
                    label = { Text(stringResource(gender.labelRes())) },
                )
            }
        }
        Text(
            text = stringResource(R.string.rideshare_create_gender_pref),
            style = MaterialTheme.typography.labelLarge,
            color = UthTheme.extendedColors.textSecondary,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
            verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs),
        ) {
            GenderPreference.entries.forEach { preference ->
                FilterChip(
                    selected = uiState.genderPreference == preference,
                    onClick = { onAction(CreateRidePostAction.ChangeGenderPreference(preference)) },
                    label = { Text(stringResource(preference.rideLabelRes())) },
                )
            }
        }
        if (uiState.role == RideRole.DRIVER) {
            DriverVehicleFields(uiState = uiState, onAction = onAction)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DriverVehicleFields(
    uiState: CreateRidePostUiState,
    onAction: (CreateRidePostAction) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm)) {
        Text(
            text = stringResource(R.string.rideshare_create_vehicle_label),
            style = MaterialTheme.typography.labelLarge,
            color = if (uiState.fieldError == RideInputField.VEHICLE) {
                MaterialTheme.colorScheme.error
            } else {
                UthTheme.extendedColors.textSecondary
            },
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
            verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs),
        ) {
            RideVehicle.entries.forEach { vehicle ->
                FilterChip(
                    selected = uiState.vehicle == vehicle,
                    onClick = { onAction(CreateRidePostAction.ChangeVehicle(vehicle)) },
                    label = { Text(stringResource(vehicle.labelRes())) },
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(R.string.rideshare_create_spare_helmet_toggle),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
            Switch(
                checked = uiState.hasSpareHelmet,
                onCheckedChange = { onAction(CreateRidePostAction.ChangeSpareHelmet(it)) },
            )
        }
        OutlinedTextField(
            value = uiState.vehiclePlate,
            onValueChange = { onAction(CreateRidePostAction.ChangeVehiclePlate(it)) },
            label = { Text(stringResource(R.string.rideshare_create_plate_label)) },
            placeholder = { Text(stringResource(R.string.rideshare_create_plate_hint)) },
            supportingText = { Text(stringResource(R.string.rideshare_create_plate_helper)) },
            isError = uiState.fieldError == RideInputField.VEHICLE_PLATE,
            colors = uthInputFieldColors(),
            shape = UthDimens.Radius.LgShape,
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun ContactAndNoteSection(
    uiState: CreateRidePostUiState,
    onAction: (CreateRidePostAction) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(UthDimens.Spacing.Lg),
        verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Md),
    ) {
        StepTitle(stringResource(R.string.rideshare_create_step_contact))
        OutlinedTextField(
            value = uiState.contactPhone,
            onValueChange = { onAction(CreateRidePostAction.ChangeContactPhone(it)) },
            label = { Text(stringResource(R.string.rideshare_create_phone_label)) },
            placeholder = { Text(stringResource(R.string.rideshare_create_phone_hint)) },
            isError = uiState.fieldError == RideInputField.CONTACT_PHONE,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            colors = uthInputFieldColors(),
            shape = UthDimens.Radius.LgShape,
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(R.string.rideshare_create_zalo_toggle),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
            Switch(
                checked = uiState.contactZaloEnabled,
                onCheckedChange = { onAction(CreateRidePostAction.ChangeZaloEnabled(it)) },
            )
        }
        OutlinedTextField(
            value = uiState.note,
            onValueChange = { onAction(CreateRidePostAction.ChangeNote(it)) },
            label = { Text(stringResource(R.string.rideshare_create_note_label)) },
            placeholder = { Text(stringResource(R.string.rideshare_create_note_hint)) },
            supportingText = { Text("${uiState.note.length}/${RideShareRules.MAX_NOTE_LENGTH}") },
            isError = uiState.fieldError == RideInputField.NOTE,
            colors = uthInputFieldColors(),
            shape = UthDimens.Radius.LgShape,
            maxLines = 4,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = UthDimens.Size.ButtonHeight),
        )
    }
}
