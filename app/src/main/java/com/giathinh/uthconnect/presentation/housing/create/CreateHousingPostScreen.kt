package com.giathinh.uthconnect.presentation.housing.create

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.component.UthContentSkeleton
import com.giathinh.uthconnect.core.designsystem.component.UthEmptyState
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.core.designsystem.theme.UthTheme

/**
 * Form đăng tin Ghép trọ — tuân thủ Design System (core/designsystem).
 * Header nhận diện thương hiệu UTH (nền Navy, ambient rings, logo UTH),
 * các cụm card thông tin có icon nhóm, không có banner xác thực theo yêu cầu.
 */
@Composable
fun CreateHousingPostScreen(
    uiState: CreateHousingPostUiState,
    onAction: (CreateHousingPostAction) -> Unit,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    onPickPhotos: () -> Unit = {},
    onPickLocation: () -> Unit = {},
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            CreateHousingHeader(
                isEditing = uiState.isEditing,
                onNavigateBack = onNavigateBack,
            )
        },
        bottomBar = {
            if (!uiState.isLoadingInitial && !uiState.editLoadFailed) {
                CreateBottomBar(
                    isEditing = uiState.isEditing,
                    isSubmitting = uiState.isSubmitting,
                    onSaveDraft = { onAction(CreateHousingPostAction.SaveDraft) },
                    onSubmit = { onAction(CreateHousingPostAction.Submit) },
                )
            }
        },
    ) { innerPadding ->
        if (uiState.isLoadingInitial) {
            UthContentSkeleton(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            )
            return@Scaffold
        }
        if (uiState.editLoadFailed) {
            UthEmptyState(
                title = stringResource(R.string.housing_load_error_title),
                body = stringResource(R.string.housing_load_error_body),
                icon = Icons.Filled.Warning,
                actionLabel = stringResource(R.string.common_retry),
                onAction = { onAction(CreateHousingPostAction.RetryEditLoad) },
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            )
            return@Scaffold
        }
        val listState = rememberLazyListState()
        LaunchedEffect(uiState.validationNonce) {
            if (uiState.validationError != null) {
                listState.animateScrollToItem(0)
            }
        }
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surface)
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .imePadding(),
            contentPadding = PaddingValues(bottom = UthDimens.Spacing.Xxl),
            verticalArrangement = Arrangement.Top,
        ) {
            if (uiState.validationError != null) {
                item {
                    ValidationErrorBanner(
                        error = uiState.validationError,
                        modifier = Modifier.padding(
                            horizontal = UthDimens.Spacing.Lg,
                            vertical = UthDimens.Spacing.Md,
                        ),
                    )
                }
            }
            item {
                TypeAndCampusCard(
                    type = uiState.type,
                    campus = uiState.campus,
                    onTypeChange = { onAction(CreateHousingPostAction.ChangeType(it)) },
                    onCampusChange = { onAction(CreateHousingPostAction.ChangeCampus(it)) },
                )
            }
            item {
                HorizontalDivider(
                    thickness = UthDimens.Spacing.Sm,
                    color = UthTheme.extendedColors.surfaceSubtle,
                )
            }
            item {
                LocationTitleCard(
                    title = uiState.title,
                    address = uiState.address,
                    area = uiState.areaInput,
                    hasLocation = uiState.hasLocation,
                    onTitleChange = { onAction(CreateHousingPostAction.ChangeTitle(it)) },
                    onAddressChange = { onAction(CreateHousingPostAction.ChangeAddress(it)) },
                    onAreaChange = { onAction(CreateHousingPostAction.ChangeArea(it)) },
                    onPickLocation = onPickLocation,
                )
            }
            item {
                HorizontalDivider(
                    thickness = UthDimens.Spacing.Sm,
                    color = UthTheme.extendedColors.surfaceSubtle,
                )
            }
            item {
                CostRequirementsCard(
                    rentInput = uiState.rentInput,
                    depositInput = uiState.depositInput,
                    utilitiesIncluded = uiState.utilitiesIncluded,
                    electricityPrice = uiState.electricityPrice,
                    waterPrice = uiState.waterPrice,
                    waterFeeUnit = uiState.waterFeeUnit,
                    serviceFee = uiState.serviceFee,
                    serviceFeeUnit = uiState.serviceFeeUnit,
                    slots = uiState.slots,
                    gender = uiState.genderPreference,
                    scheduleNote = uiState.scheduleNote,
                    onRentChange = { onAction(CreateHousingPostAction.ChangeRent(it)) },
                    onDepositChange = { onAction(CreateHousingPostAction.ChangeDeposit(it)) },
                    onUtilitiesChange = { onAction(CreateHousingPostAction.ChangeUtilitiesIncluded(it)) },
                    onElectricityChange = { onAction(CreateHousingPostAction.ChangeElectricityPrice(it)) },
                    onWaterChange = { onAction(CreateHousingPostAction.ChangeWaterPrice(it)) },
                    onWaterUnitChange = { onAction(CreateHousingPostAction.ChangeWaterFeeUnit(it)) },
                    onServiceChange = { onAction(CreateHousingPostAction.ChangeServiceFee(it)) },
                    onServiceUnitChange = { onAction(CreateHousingPostAction.ChangeServiceFeeUnit(it)) },
                    onSlotsChange = { onAction(CreateHousingPostAction.ChangeSlots(it)) },
                    onGenderChange = { onAction(CreateHousingPostAction.ChangeGender(it)) },
                    onScheduleChange = { onAction(CreateHousingPostAction.ChangeScheduleNote(it)) },
                )
            }
            item {
                HorizontalDivider(
                    thickness = UthDimens.Spacing.Sm,
                    color = UthTheme.extendedColors.surfaceSubtle,
                )
            }
            item {
                AmenitiesCard(
                    selectedAmenities = uiState.selectedAmenities,
                    onToggle = { onAction(CreateHousingPostAction.ToggleAmenity(it)) },
                )
            }
            item {
                HorizontalDivider(
                    thickness = UthDimens.Spacing.Sm,
                    color = UthTheme.extendedColors.surfaceSubtle,
                )
            }
            item {
                PhotosCard(
                    photos = uiState.photos,
                    onAddPhoto = onPickPhotos,
                    onRemovePhoto = { onAction(CreateHousingPostAction.RemovePhoto(it)) },
                )
            }
            item {
                HorizontalDivider(
                    thickness = UthDimens.Spacing.Sm,
                    color = UthTheme.extendedColors.surfaceSubtle,
                )
            }
            item {
                DescriptionContactCard(
                    description = uiState.description,
                    phone = uiState.contactPhone,
                    onDescriptionChange = { onAction(CreateHousingPostAction.ChangeDescription(it)) },
                    onPhoneChange = { onAction(CreateHousingPostAction.ChangeContactPhone(it)) },
                )
            }
            item {
                GuidelinesNotice(
                    modifier = Modifier.padding(
                        horizontal = UthDimens.Spacing.Lg,
                        vertical = UthDimens.Spacing.Md,
                    ),
                )
            }
        }
    }
}

/** Header nền xanh thương hiệu UTH đồng bộ với màn Ghép trọ. */
@Composable
internal fun CreateHousingHeader(
    isEditing: Boolean,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .background(colors.primary)
            .drawBehind {
                val ringRadius = size.width * UthDimens.Layout.HomeRingRadiusFraction
                val ringStroke = size.width * UthDimens.Layout.HomeRingStrokeFraction
                drawCircle(
                    color = colors.onPrimary.copy(alpha = UthDimens.Opacity.HomeHeaderRing),
                    radius = ringRadius,
                    center = Offset(size.width + ringRadius * UthDimens.Layout.HomeRingOffsetFraction, size.height),
                    style = Stroke(width = ringStroke),
                )
                drawCircle(
                    color = colors.secondary.copy(alpha = UthDimens.Opacity.HomeHeaderAccentRing),
                    radius = ringRadius * UthDimens.Layout.HomeAccentRingRadiusFactor,
                    center = Offset(size.width * UthDimens.Layout.HomeAccentRingCenterFraction, 0f),
                    style = Stroke(width = ringStroke * UthDimens.Layout.HomeAccentRingStrokeFactor),
                )
            }
            .padding(
                start = UthDimens.Spacing.Sm,
                end = UthDimens.Spacing.Lg,
                top = UthDimens.Spacing.Sm,
                bottom = UthDimens.Spacing.Sm,
            ),
    ) {
        IconButton(
            onClick = onNavigateBack,
            modifier = Modifier.size(UthDimens.Size.Avatar),
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.nav_back),
                tint = colors.onPrimary,
            )
        }
        Spacer(Modifier.width(UthDimens.Spacing.Sm))
        Box(
            modifier = Modifier
                .size(UthDimens.Size.Avatar)
                .clip(MaterialTheme.shapes.small)
                .background(colors.onPrimary),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = stringResource(R.string.home_logo_abbr),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = colors.primary,
            )
        }
        Spacer(Modifier.width(UthDimens.Spacing.Md))
        Text(
            text = stringResource(if (isEditing) R.string.housing_edit_title else R.string.housing_create_title),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = colors.onPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

/** Tiêu đề nhóm mục có icon danh mục nhận diện trực quan. */
@Composable
internal fun FormSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    iconVector: ImageVector? = null,
    iconRes: Int? = null,
    trailing: @Composable (() -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
    ) {
        if (iconVector != null) {
            Icon(
                imageVector = iconVector,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(UthDimens.Size.Icon),
            )
        } else if (iconRes != null) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(UthDimens.Size.Icon),
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        trailing?.invoke()
    }
}
