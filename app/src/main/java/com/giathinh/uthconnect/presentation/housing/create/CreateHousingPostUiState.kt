package com.giathinh.uthconnect.presentation.housing.create

import com.giathinh.uthconnect.domain.model.GenderPreference
import com.giathinh.uthconnect.domain.model.HousingListingType
import com.giathinh.uthconnect.domain.model.RoomAmenity
import com.giathinh.uthconnect.domain.model.UthCampus
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import java.util.Locale

@Serializable
enum class UtilityFeeUnit(val storageSuffix: String) {
    PER_PERSON("đ/người"),
    PER_ROOM("đ/phòng"),
}

enum class CreateHousingPostError {
    EMPTY_TITLE,
    INVALID_TITLE_LENGTH,
    INVALID_RENT,
    INVALID_DEPOSIT,
    INVALID_AREA,
    EMPTY_ADDRESS,
    EMPTY_PHONE,
    SIGN_IN_REQUIRED,
}

/** Trần số ảnh phòng cho một tin — khớp ô "Tối đa 6" của form và chặn AddPhoto vượt trần. */
internal const val MAX_HOUSING_PHOTOS = 6

/** Serialize để lưu nháp cục bộ; hai trường trạng thái tức thời không đi theo nháp. */
@Serializable
data class CreateHousingPostUiState(
    val type: HousingListingType = HousingListingType.ROOM_FOR_RENT,
    val campus: UthCampus = UthCampus.CS1_QUANG_TRUNG,
    val title: String = "",
    val description: String = "",
    val rentInput: String = "",
    val depositInput: String = "",
    val utilitiesIncluded: Boolean = true,
    val electricityPrice: String = "",
    val waterPrice: String = "",
    val waterFeeUnit: UtilityFeeUnit = UtilityFeeUnit.PER_PERSON,
    val serviceFee: String = "",
    val serviceFeeUnit: UtilityFeeUnit = UtilityFeeUnit.PER_ROOM,
    val address: String = "",
    /** Tọa độ thật lấy từ picker bản đồ; (0,0) = chưa chấm pin, repository tự điền điểm cơ sở. */
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val areaInput: String = "",
    val slots: Int = 1,
    val genderPreference: GenderPreference = GenderPreference.ANY,
    val scheduleNote: String = "",
    val selectedAmenities: Set<RoomAmenity> = emptySet(),
    val contactPhone: String = "",
    val photos: List<String> = emptyList(),
    /**
     * ID tin cho lượt gửi hiện tại — giữ nguyên khi gửi lại sau lỗi (response
     * mất nhưng server có thể đã commit) để không nhân đôi tin; mọi sửa đổi
     * form xóa ID này. Đi theo nháp để khôi phục xong gửi lại vẫn đúng ID.
     */
    val submitId: String = "",
    @Transient val editingListingId: String? = null,
    @Transient val isLoadingInitial: Boolean = false,
    @Transient val editLoadFailed: Boolean = false,
    @Transient val isSubmitting: Boolean = false,
    @Transient val validationError: CreateHousingPostError? = null,
    /** Tăng mỗi lần gửi lỗi để màn hình cuộn lại banner dù mã lỗi không đổi. */
    @Transient val validationNonce: Int = 0,
) {
    /** Đã chấm pin thật trên bản đồ — hiện tóm tắt "đã chọn vị trí" thay vì chỉ ô địa chỉ tay. */
    val hasLocation: Boolean get() = latitude != 0.0 || longitude != 0.0

    val isEditing: Boolean get() = editingListingId != null
}

private const val MONEY_GROUP_SIZE = 3

internal fun formatGroupedMoney(digits: String): String = buildString {
    digits.forEachIndexed { index, char ->
        append(char)
        val remaining = digits.length - index - 1
        if (remaining > 0 && remaining % MONEY_GROUP_SIZE == 0) append('.')
    }
}

internal fun formatUtilityFeeForStorage(raw: String, suffix: String): String {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return ""
    return if (trimmed.all(Char::isDigit)) "${formatGroupedMoney(trimmed)}$suffix" else trimmed
}

internal fun parseUtilityFeeForInput(raw: String, defaultUnit: UtilityFeeUnit): Pair<String, UtilityFeeUnit> {
    val lower = raw.lowercase(Locale.ROOT)
    val unit = when {
        "người" in lower || "nguoi" in lower || "person" in lower -> UtilityFeeUnit.PER_PERSON
        "phòng" in lower || "phong" in lower || "room" in lower -> UtilityFeeUnit.PER_ROOM
        else -> defaultUnit
    }
    return raw.filter(Char::isDigit) to unit
}

internal fun parseElectricityForInput(raw: String): String = raw.filter(Char::isDigit)
