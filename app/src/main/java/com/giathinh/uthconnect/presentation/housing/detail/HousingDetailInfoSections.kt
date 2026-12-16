package com.giathinh.uthconnect.presentation.housing.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.component.BadgeTone
import com.giathinh.uthconnect.core.designsystem.component.UthStatusBadge
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.core.designsystem.theme.UthTheme
import com.giathinh.uthconnect.domain.model.HousingListing
import com.giathinh.uthconnect.domain.model.HousingListingType
import com.giathinh.uthconnect.presentation.housing.formatHousingAddress

/** Thẻ thông tin chính: tiêu đề, giá lớn + cọc, chip thông số nhanh, địa chỉ + sao chép và hộp chỉ đường. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PrimaryInfoCard(
    listing: HousingListing,
    isOwner: Boolean,
    onCopyAddress: () -> Unit,
    onOpenMap: () -> Unit,
    onOpenReport: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val largeText = LocalDensity.current.fontScale >= UthDimens.Layout.LargeTextScale
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = UthDimens.Spacing.Lg, vertical = UthDimens.Spacing.Lg),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
        ) {
            Text(
                text = listing.title,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .weight(1f)
                    .semantics { heading() },
            )
            if (!isOwner) {
                IconButton(
                    onClick = onOpenReport,
                    modifier = Modifier.size(UthDimens.Size.HeaderAction),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Warning,
                        contentDescription = stringResource(R.string.housing_report),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(UthDimens.Size.Icon),
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(UthDimens.Spacing.Sm))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
            verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs),
        ) {
            val typeLabel = when (listing.type) {
                HousingListingType.ROOM_FOR_RENT -> stringResource(R.string.housing_type_room_for_rent)
                HousingListingType.LOOKING_FOR_ROOMMATE -> stringResource(R.string.housing_type_looking_for_roommate)
                HousingListingType.LOOKING_FOR_ROOM -> stringResource(R.string.housing_type_looking_for_room)
            }
            UthStatusBadge(text = typeLabel, tone = BadgeTone.Info, icon = null)
            val areaM2 = listing.areaM2
            if (areaM2 != null && areaM2 > 0) {
                UthStatusBadge(
                    text = stringResource(R.string.housing_area_sqm, areaM2),
                    tone = BadgeTone.Neutral,
                    icon = null,
                )
            }
            if (listing.utilitiesIncluded) {
                UthStatusBadge(
                    text = stringResource(R.string.housing_utilities_included),
                    tone = BadgeTone.Success,
                    icon = null,
                )
            }
        }
        Spacer(modifier = Modifier.height(UthDimens.Spacing.Md))
        if (largeText) {
            Column(verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm)) {
                RentMetricBlock(monthlyRentVnd = listing.monthlyRentVnd)
                DepositMetricBlock(depositVnd = listing.depositVnd, alignEnd = false)
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                RentMetricBlock(
                    monthlyRentVnd = listing.monthlyRentVnd,
                    modifier = Modifier.weight(1f),
                )
                DepositMetricBlock(depositVnd = listing.depositVnd, alignEnd = true)
            }
        }
        if (listing.electricityPrice.isNotBlank() ||
            listing.waterPrice.isNotBlank() ||
            listing.serviceFee.isNotBlank()
        ) {
            Spacer(modifier = Modifier.height(UthDimens.Spacing.Md))
            UtilityFeesSection(listing = listing)
        }
        Spacer(modifier = Modifier.height(UthDimens.Spacing.Sm))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = DIVIDER_ALPHA))
        Spacer(modifier = Modifier.height(UthDimens.Spacing.Xs))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
        ) {
            Icon(
                imageVector = Icons.Filled.LocationOn,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(UthDimens.Size.IconInline),
            )
            Text(
                text = formatHousingAddress(listing.addressLabel),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            TextButton(
                onClick = onCopyAddress,
                contentPadding = PaddingValues(horizontal = UthDimens.Spacing.Sm),
                modifier = Modifier.defaultMinSize(minHeight = UthDimens.Size.MinTouchTarget, minWidth = 0.dp),
            ) {
                Text(
                    text = stringResource(R.string.housing_detail_copy_address),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
        Spacer(modifier = Modifier.height(UthDimens.Spacing.Xs))
        ProximityBox(listing = listing, onOpenMap = onOpenMap)
    }
}

@Composable
internal fun RentMetricBlock(monthlyRentVnd: Int, modifier: Modifier = Modifier) {
    Column(modifier = modifier.semantics(mergeDescendants = true) { }) {
        Text(
            text = stringResource(R.string.housing_detail_rent_label).uppercase(),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = UthTheme.extendedColors.textSecondary,
        )
        Spacer(modifier = Modifier.height(UthDimens.Spacing.Xxs))
        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs),
        ) {
            Text(
                text = formatVnd(monthlyRentVnd),
                style = MaterialTheme.typography.headlineMedium.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = stringResource(R.string.housing_price_unit),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(bottom = UthDimens.Spacing.Xxs),
            )
        }
    }
}

@Composable
internal fun DepositMetricBlock(
    depositVnd: Int,
    alignEnd: Boolean,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.semantics(mergeDescendants = true) { },
        horizontalAlignment = if (alignEnd) Alignment.End else Alignment.Start,
    ) {
        Text(
            text = stringResource(R.string.housing_detail_deposit_label).uppercase(),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = UthTheme.extendedColors.textSecondary,
        )
        Spacer(modifier = Modifier.height(UthDimens.Spacing.Xxs))
        Text(
            text = stringResource(
                R.string.housing_detail_deposit_amount,
                formatVnd(depositVnd),
            ),
            style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
internal fun UtilityFeesSection(listing: HousingListing, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = UthTheme.extendedColors.surfaceSubtle,
    ) {
        Column(
            modifier = Modifier.padding(UthDimens.Spacing.Md),
            verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs),
        ) {
            Text(
                text = stringResource(R.string.housing_detail_utilities_heading).uppercase(),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = UthTheme.extendedColors.textSecondary,
            )
            if (listing.electricityPrice.isNotBlank()) {
                UtilityFeeRow(
                    label = stringResource(R.string.housing_detail_electricity),
                    value = formatUtilityFee(listing.electricityPrice, isPerKwh = true),
                )
            }
            if (listing.waterPrice.isNotBlank()) {
                UtilityFeeRow(
                    label = stringResource(R.string.housing_detail_water),
                    value = formatUtilityFee(listing.waterPrice, isPerKwh = false),
                )
            }
            if (listing.serviceFee.isNotBlank()) {
                UtilityFeeRow(
                    label = stringResource(R.string.housing_detail_service),
                    value = formatUtilityFee(listing.serviceFee, isPerKwh = false),
                )
            }
        }
    }
}

@Composable
internal fun UtilityFeeRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = UthTheme.extendedColors.textSecondary,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
internal fun formatUtilityFee(raw: String, isPerKwh: Boolean): String {
    val trimmed = raw.trim()
    val numeric = trimmed.toIntOrNull()
    return if (numeric != null && numeric > 0) {
        if (isPerKwh) {
            stringResource(R.string.housing_price_per_kwh, formatVnd(numeric))
        } else {
            stringResource(R.string.housing_price_per_month, formatVnd(numeric))
        }
    } else {
        trimmed
    }
}

internal enum class HousingDetailDistanceKind {
    ROUTED,
    STRAIGHT_LINE,
    UNKNOWN,
}

internal data class HousingDetailDistanceDisplay(
    val kind: HousingDetailDistanceKind,
    val meters: Int,
)

internal fun HousingListing.detailDistanceDisplay(): HousingDetailDistanceDisplay {
    val routed = routedDistanceToCampusM
    return when {
        routed != null && routed > 0 ->
            HousingDetailDistanceDisplay(HousingDetailDistanceKind.ROUTED, routed)

        distanceToCampusM > 0 ->
            HousingDetailDistanceDisplay(HousingDetailDistanceKind.STRAIGHT_LINE, distanceToCampusM)

        else ->
            HousingDetailDistanceDisplay(HousingDetailDistanceKind.UNKNOWN, 0)
    }
}

/** Ô nhấn khoảng cách tới cơ sở — bấm 1 chạm mở bản đồ chỉ đường. */
@Composable
internal fun ProximityBox(
    listing: HousingListing,
    onOpenMap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val directionsLabel = stringResource(R.string.housing_detail_open_directions)
    val distanceDisplay = listing.detailDistanceDisplay()
    Surface(
        onClick = onOpenMap,
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = directionsLabel
            },
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.primary.copy(alpha = PROXIMITY_CONTAINER_ALPHA),
    ) {
        Row(
            modifier = Modifier.padding(UthDimens.Spacing.Md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Md),
        ) {
            Box(
                modifier = Modifier
                    .size(UthDimens.Size.Avatar)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = PROXIMITY_ICON_BG_ALPHA)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_utilities_campuses),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(UthDimens.Size.Icon),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                when (distanceDisplay.kind) {
                    HousingDetailDistanceKind.ROUTED -> {
                        Text(
                            text = stringResource(
                                R.string.housing_detail_proximity_routed,
                                stringResource(listing.campus.labelRes()),
                                distanceText(distanceDisplay.meters),
                            ),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }

                    HousingDetailDistanceKind.STRAIGHT_LINE -> {
                        Text(
                            text = stringResource(
                                R.string.housing_detail_proximity,
                                stringResource(listing.campus.labelRes()),
                                distanceText(distanceDisplay.meters),
                            ),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = stringResource(R.string.housing_detail_proximity_straight_line_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    HousingDetailDistanceKind.UNKNOWN -> {
                        // Tin chưa gắn tọa độ: chỉ nêu cơ sở, không bịa khoảng cách 0 m.
                        Text(
                            text = stringResource(listing.campus.labelRes()),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = stringResource(R.string.housing_detail_proximity_unknown),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(UthDimens.Size.Icon),
            )
        }
    }
}
