package com.giathinh.uthconnect.presentation.housing.detail

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.progressSemantics
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.component.UthCard
import com.giathinh.uthconnect.core.designsystem.component.UthSkeletonBlock
import com.giathinh.uthconnect.core.designsystem.component.rememberUthSkeletonProgress
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.core.designsystem.theme.UthTheme
import com.giathinh.uthconnect.domain.model.HousingListing
import com.giathinh.uthconnect.domain.model.RoomAmenity
import com.giathinh.uthconnect.domain.model.UthCampus
import java.text.NumberFormat
import java.util.Locale

/** Thanh liên hệ cố định: Gọi điện (tonal pill) + Nhắn Zalo (primary pill) và cam kết an toàn. */
@Composable
internal fun DetailBottomBar(
    listing: HousingListing,
    onCall: () -> Unit,
    onZalo: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val callEnabled = listing.contactPhone.isNotBlank()
    Surface(
        modifier = modifier.fillMaxWidth(),
        shadowElevation = UthDimens.Elevation.BottomBar,
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = UthDimens.Spacing.Lg, vertical = UthDimens.Spacing.Sm),
            verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Md),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilledTonalButton(
                    onClick = onCall,
                    enabled = callEnabled,
                    shape = MaterialTheme.shapes.small,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        disabledContainerColor = UthTheme.extendedColors.surfaceSubtle.copy(
                            alpha = DISABLED_CONTENT_ALPHA,
                        ),
                        disabledContentColor = MaterialTheme.colorScheme.onSurface.copy(
                            alpha = DISABLED_CONTENT_ALPHA,
                        ),
                    ),
                    contentPadding = PaddingValues(horizontal = UthDimens.Spacing.Md),
                    modifier = Modifier
                        .weight(1f)
                        .height(UthDimens.Size.ButtonHeight),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Phone,
                        contentDescription = null,
                        tint = if (callEnabled) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = DISABLED_CONTENT_ALPHA)
                        },
                        modifier = Modifier.size(UthDimens.Size.IconInline),
                    )
                    Spacer(modifier = Modifier.width(UthDimens.Spacing.Sm))
                    Text(
                        text = stringResource(R.string.housing_detail_call_now),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                // Chủ tin tắt Zalo thì ẩn hẳn nút — không fallback SĐT trái ý chủ tin.
                if (listing.contactZaloEnabled) {
                    Button(
                        onClick = onZalo,
                        shape = MaterialTheme.shapes.small,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                        contentPadding = PaddingValues(horizontal = UthDimens.Spacing.Md),
                        modifier = Modifier
                            .weight(1f)
                            .height(UthDimens.Size.ButtonHeight),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = null,
                            modifier = Modifier.size(UthDimens.Size.IconInline),
                        )
                        Spacer(modifier = Modifier.width(UthDimens.Spacing.Sm))
                        Text(
                            text = stringResource(R.string.housing_detail_message_zalo),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_verified_shield),
                    contentDescription = null,
                    tint = UthTheme.extendedColors.success,
                    modifier = Modifier.size(UthDimens.Size.IconBadge),
                )
                Text(
                    text = stringResource(R.string.housing_detail_privacy_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/**
 * Skeleton trạng thái tải (mục 4.2 Design-system): gallery + khối thông tin chính + khối chủ tin
 * đúng cấu trúc nội dung thật để layout không nhảy khi dữ liệu về, cộng shimmer
 * `Motion.ShimmerMillis`; hệ thống tắt animation thì skeleton đứng yên.
 */
@Composable
internal fun HousingDetailSkeleton(modifier: Modifier = Modifier) {
    val loadingLabel = stringResource(R.string.housing_loading)
    val shimmerProgress = rememberUthSkeletonProgress()
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(UthDimens.Spacing.Lg)
            .progressSemantics()
            .semantics { contentDescription = loadingLabel },
        verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Md),
    ) {
        UthSkeletonBlock(
            progress = shimmerProgress,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(UthDimens.Layout.HousingGalleryAspectRatio),
        )
        DetailPrimaryInfoSkeleton(progress = shimmerProgress)
        DetailHostSkeleton(progress = shimmerProgress)
    }
}

/** Khối giữ chỗ cho [PrimaryInfoCard]: tiêu đề, hàng giá/cọc, địa chỉ và hộp khoảng cách. */
@Composable
internal fun DetailPrimaryInfoSkeleton(progress: State<Float>?, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = UthDimens.Spacing.Md),
    ) {
        UthSkeletonBlock(
            progress = progress,
            modifier = Modifier
                .fillMaxWidth(UthDimens.Layout.HousingSkeletonTitleFraction)
                .height(UthDimens.Size.Icon),
        )
        Spacer(modifier = Modifier.height(UthDimens.Spacing.Sm))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Bottom,
        ) {
            UthSkeletonBlock(
                progress = progress,
                modifier = Modifier
                    .weight(1f)
                    .height(UthDimens.Size.Icon),
            )
            Spacer(modifier = Modifier.width(UthDimens.Spacing.Md))
            UthSkeletonBlock(
                progress = progress,
                modifier = Modifier
                    .fillMaxWidth(UthDimens.Layout.HousingSkeletonBadgeFraction)
                    .height(UthDimens.Size.IconInline),
            )
        }
        Spacer(modifier = Modifier.height(UthDimens.Spacing.Sm))
        UthSkeletonBlock(
            progress = progress,
            modifier = Modifier
                .fillMaxWidth()
                .height(UthDimens.Size.Stroke),
        )
        Spacer(modifier = Modifier.height(UthDimens.Spacing.Sm))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
        ) {
            UthSkeletonBlock(progress = progress, modifier = Modifier.size(UthDimens.Size.IconInline))
            UthSkeletonBlock(
                progress = progress,
                modifier = Modifier
                    .weight(1f)
                    .height(UthDimens.Size.IconInline),
            )
        }
        Spacer(modifier = Modifier.height(UthDimens.Spacing.Sm))
        UthSkeletonBlock(
            progress = progress,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier
                .fillMaxWidth()
                .height(UthDimens.Layout.HousingSkeletonInsetBoxHeight),
        )
    }
}

/** Khối giữ chỗ cho [HostCard]: nhãn, avatar lớn và tên/MSSV chủ tin. */
@Composable
internal fun DetailHostSkeleton(progress: State<Float>?, modifier: Modifier = Modifier) {
    UthCard(modifier = modifier.fillMaxWidth()) {
        UthSkeletonBlock(
            progress = progress,
            modifier = Modifier
                .fillMaxWidth(UthDimens.Layout.HousingSkeletonBadgeFraction)
                .height(UthDimens.Size.IconInline),
        )
        Spacer(modifier = Modifier.height(UthDimens.Spacing.Md))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Md),
        ) {
            UthSkeletonBlock(
                progress = progress,
                shape = CircleShape,
                modifier = Modifier.size(UthDimens.Size.AvatarLarge),
            )
            Column(modifier = Modifier.weight(1f)) {
                UthSkeletonBlock(
                    progress = progress,
                    modifier = Modifier
                        .fillMaxWidth(UthDimens.Layout.HousingSkeletonTitleFraction)
                        .height(UthDimens.Size.Icon),
                )
                Spacer(modifier = Modifier.height(UthDimens.Spacing.Xxs))
                UthSkeletonBlock(
                    progress = progress,
                    modifier = Modifier
                        .fillMaxWidth(UthDimens.Layout.HousingSkeletonBodyFraction)
                        .height(UthDimens.Size.IconInline),
                )
            }
        }
    }
}

/**
 * Khối giữ chỗ có shimmer (mục 4.2): nền `surfaceSubtle` cộng dải sáng `surface` chạy ngang,
 * cả hai vẽ trong [drawBehind] để nền không che dải sáng. [progress] null khi hệ thống
 * tắt chuyển động — chỉ vẽ nền tĩnh.
 */
@StringRes
internal fun UthCampus.labelRes(): Int = when (this) {
    UthCampus.CS1_QUANG_TRUNG -> R.string.housing_campus_cs1
    UthCampus.CS2_THU_DUC -> R.string.housing_campus_cs2
    UthCampus.CS3_TO_KY -> R.string.housing_campus_cs3
}

@StringRes
internal fun RoomAmenity.labelRes(): Int = when (this) {
    RoomAmenity.MEZZANINE -> R.string.housing_amenity_mezzanine
    RoomAmenity.AIR_CONDITIONER -> R.string.housing_amenity_air_conditioner
    RoomAmenity.MACHINE_WASH -> R.string.housing_amenity_machine_wash
    RoomAmenity.FREE_HOURS -> R.string.housing_amenity_free_hours
    RoomAmenity.GOVERNMENT_UTILITY_RATES -> R.string.housing_amenity_government_utility_rates
    RoomAmenity.SECURED_PARKING -> R.string.housing_amenity_secured_parking
    RoomAmenity.COOKING -> R.string.housing_amenity_cooking
    RoomAmenity.HIGH_SPEED_WIFI -> R.string.housing_amenity_wifi
    RoomAmenity.HOT_WATER -> R.string.housing_amenity_hot_water
    RoomAmenity.BALCONY -> R.string.housing_amenity_balcony
    RoomAmenity.KEY_CARD -> R.string.housing_amenity_key_card
}

@DrawableRes
internal fun RoomAmenity.iconRes(): Int = when (this) {
    RoomAmenity.MEZZANINE -> R.drawable.ic_amenity_mezzanine
    RoomAmenity.AIR_CONDITIONER -> R.drawable.ic_amenity_ac
    RoomAmenity.MACHINE_WASH -> R.drawable.ic_amenity_washing
    RoomAmenity.FREE_HOURS -> R.drawable.ic_amenity_free_hours
    RoomAmenity.GOVERNMENT_UTILITY_RATES -> R.drawable.ic_amenity_bolt
    RoomAmenity.SECURED_PARKING -> R.drawable.ic_amenity_parking
    RoomAmenity.COOKING -> R.drawable.ic_amenity_cooking
    RoomAmenity.HIGH_SPEED_WIFI -> R.drawable.ic_amenity_wifi
    RoomAmenity.HOT_WATER -> R.drawable.ic_amenity_hot_water
    RoomAmenity.BALCONY -> R.drawable.ic_amenity_balcony
    RoomAmenity.KEY_CARD -> R.drawable.ic_amenity_key_card
}

internal const val METERS_PER_KM = 1000
internal const val DISABLED_CONTENT_ALPHA = 0.38f
internal const val PROXIMITY_CONTAINER_ALPHA = 0.06f
internal const val PROXIMITY_ICON_BG_ALPHA = 0.12f
internal const val DIVIDER_ALPHA = 0.5f
internal const val GALLERY_COUNTER_ALPHA = 0.85f
internal const val MAP_CONTAINER_ALPHA = 0.5f
internal const val DETAIL_MAP_ZOOM = 16.0

@Composable
internal fun distanceText(meters: Int): String = if (meters < METERS_PER_KM) {
    stringResource(R.string.housing_distance_m, meters)
} else {
    stringResource(R.string.housing_distance_km, meters / METERS_PER_KM.toFloat())
}

/** Chữ cái đầu của từ đầu và từ cuối tên chủ tin (vd. "Trần Minh Thư" → "TT"). */
internal fun initialsOf(name: String): String {
    val parts = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    return when {
        parts.isEmpty() -> "?"
        parts.size == 1 -> parts.first().take(2).uppercase()
        else -> (parts.first().take(1) + parts.last().take(1)).uppercase()
    }
}

/** Tiền luôn nhóm chữ số kiểu Việt Nam (`1.500.000đ` theo docs/Design-system.md), không theo locale máy. */
internal fun formatVnd(amount: Int): String {
    val formatter = NumberFormat.getIntegerInstance(Locale.forLanguageTag("vi-VN"))
    return formatter.format(amount)
}
