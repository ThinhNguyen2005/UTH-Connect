package com.giathinh.uthconnect.presentation.housing.create

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.component.UthPrimaryButton
import com.giathinh.uthconnect.core.designsystem.component.uthTonalButtonColors
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.core.designsystem.theme.UthTheme
import com.giathinh.uthconnect.domain.model.RoomAmenity
import com.giathinh.uthconnect.domain.model.UthCampus

/** Cụm 7: Hộp lưu ý cộng đồng UTH Connect. */
@Composable
internal fun GuidelinesNotice(modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.small,
        color = UthTheme.extendedColors.infoContainer,
    ) {
        Row(
            modifier = Modifier.padding(UthDimens.Spacing.Md),
            horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
            verticalAlignment = Alignment.Top,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_verified_shield),
                contentDescription = null,
                tint = UthTheme.extendedColors.onInfoContainer,
                modifier = Modifier.size(UthDimens.Size.IconInline),
            )
            Column {
                Text(
                    text = stringResource(R.string.housing_create_guidelines_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = UthTheme.extendedColors.onInfoContainer,
                )
                Text(
                    text = stringResource(R.string.housing_create_guidelines_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = UthTheme.extendedColors.onInfoContainer,
                )
            }
        }
    }
}

@Composable
internal fun ValidationErrorBanner(error: CreateHousingPostError, modifier: Modifier = Modifier) {
    val messageRes = when (error) {
        CreateHousingPostError.EMPTY_TITLE -> R.string.housing_create_error_title
        CreateHousingPostError.INVALID_TITLE_LENGTH -> R.string.housing_create_error_title_length
        CreateHousingPostError.INVALID_RENT -> R.string.housing_create_error_rent
        CreateHousingPostError.INVALID_DEPOSIT -> R.string.housing_create_error_deposit
        CreateHousingPostError.INVALID_AREA -> R.string.housing_create_error_area
        CreateHousingPostError.EMPTY_ADDRESS -> R.string.housing_create_error_address
        CreateHousingPostError.EMPTY_PHONE -> R.string.housing_create_error_phone
        CreateHousingPostError.SIGN_IN_REQUIRED -> R.string.housing_create_sign_in_required
    }
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.errorContainer,
    ) {
        Row(
            modifier = Modifier.padding(UthDimens.Spacing.Md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
        ) {
            Icon(
                imageVector = Icons.Filled.Warning,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.size(UthDimens.Size.IconInline),
            )
            Text(
                text = stringResource(messageRes),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onErrorContainer,
            )
        }
    }
}

/** Thanh hành động cố định: Lưu nháp (tonal, ẩn khi sửa) + Đăng tin / Lưu thay đổi (primary). */
@Composable
internal fun CreateBottomBar(
    isEditing: Boolean,
    isSubmitting: Boolean,
    onSaveDraft: () -> Unit,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shadowElevation = UthDimens.Elevation.BottomBar,
        color = MaterialTheme.colorScheme.surface,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = UthDimens.Spacing.Lg, vertical = UthDimens.Spacing.Md),
            horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!isEditing) {
                FilledTonalButton(
                    onClick = onSaveDraft,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = UthDimens.Size.ButtonHeight),
                    shape = MaterialTheme.shapes.small,
                    colors = uthTonalButtonColors(),
                ) {
                    Text(
                        text = stringResource(R.string.housing_create_save_draft),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
            UthPrimaryButton(
                text = stringResource(if (isEditing) R.string.housing_edit_submit else R.string.housing_create_submit),
                onClick = onSubmit,
                loading = isSubmitting,
                leadingIcon = Icons.Filled.Send,
                modifier = Modifier.weight(1f),
            )
        }
    }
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

@StringRes
internal fun UthCampus.labelRes(): Int = when (this) {
    UthCampus.CS1_QUANG_TRUNG -> R.string.housing_campus_cs1
    UthCampus.CS2_THU_DUC -> R.string.housing_campus_cs2
    UthCampus.CS3_TO_KY -> R.string.housing_campus_cs3
}

/**
 * Nhóm 3 chữ số bằng dấu chấm ngay trong ô nhập (`1500000` → `1.500.000`);
 * UiState vẫn giữ chuỗi chữ số thô nên `parseAmount` bên ViewModel không đổi.
 */
internal class MoneyVisualTransformation : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val digits = text.text
        val grouped = formatGroupedMoney(digits)
        // Ranh giới đặt dấu chấm tính từ phải sang: sau 1, 4, 7… chữ số (với "1500000").
        val boundaries = (digits.length - GROUP_SIZE downTo 1 step GROUP_SIZE).sorted()
        val dotOffsets = boundaries.mapIndexed { index, boundary -> boundary + index }
        val mapping = object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int = offset + boundaries.count { it < offset }
            override fun transformedToOriginal(offset: Int): Int = offset - dotOffsets.count { it < offset }
        }
        return TransformedText(AnnotatedString(grouped), mapping)
    }

    private companion object {
        /** Kiểu nhóm chữ số Việt Nam: mỗi 3 chữ số một dấu chấm. */
        const val GROUP_SIZE = 3
    }
}

/** Tự cuộn ô nhập lên vùng nhìn thấy khi bàn phím mở che phần đáy màn hình. */
@Composable
internal fun Modifier.bringIntoViewOnFocus(): Modifier {
    val requester = remember { BringIntoViewRequester() }
    var isFocused by remember { mutableStateOf(false) }
    val density = LocalDensity.current
    val imeBottom = WindowInsets.ime.getBottom(density)
    LaunchedEffect(isFocused, imeBottom) {
        if (isFocused && imeBottom > 0) {
            requester.bringIntoView()
        }
    }
    return this
        .bringIntoViewRequester(requester)
        .onFocusChanged { isFocused = it.isFocused }
}
