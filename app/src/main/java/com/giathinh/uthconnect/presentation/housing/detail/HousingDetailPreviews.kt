package com.giathinh.uthconnect.presentation.housing.detail

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.giathinh.uthconnect.core.designsystem.theme.UthPreview
import com.giathinh.uthconnect.domain.model.GenderPreference
import com.giathinh.uthconnect.domain.model.HousingListing
import com.giathinh.uthconnect.domain.model.HousingListingType
import com.giathinh.uthconnect.domain.model.RoomAmenity
import com.giathinh.uthconnect.domain.model.UthCampus

internal val PreviewListing = HousingListing(
    id = "HS-001",
    type = HousingListingType.ROOM_FOR_RENT,
    campus = UthCampus.CS1_QUANG_TRUNG,
    title = "Phòng 20m² mặt tiền Võ Oanh, ở được ngay",
    description = "Phòng riêng trong nhà nguyên căn, cửa sổ hướng đông, gần cổng sau cơ sở 1 đi bộ 5 phút. " +
        "Khu sinh viên an ninh, yên tĩnh, hàng quán ăn uống sát bên cạnh.",
    hostName = "Trần Minh Thư",
    hostStudentId = "2251010042",
    contactPhone = "0908123456",
    contactZaloUrl = "https://zalo.me/0908123456",
    images = listOf("mock1", "mock2", "mock3"),
    monthlyRentVnd = 2_800_000,
    depositVnd = 2_000_000,
    utilitiesIncluded = false,
    availableSlots = 2,
    genderPreference = GenderPreference.ANY,
    scheduleNote = "Nhà giờ giấc tự do, có khóa thẻ ra vào ban đêm.",
    amenities = listOf(
        RoomAmenity.MACHINE_WASH,
        RoomAmenity.AIR_CONDITIONER,
        RoomAmenity.MEZZANINE,
        RoomAmenity.FREE_HOURS,
    ),
    addressLabel = "138 Võ Oanh, Bình Thạnh",
    latitude = 10.8025,
    longitude = 106.7150,
    distanceToCampusM = 320,
)

@Composable
internal fun DetailStatePreview(
    state: HousingDetailUiState,
    darkTheme: Boolean = false,
) = UthPreview(darkTheme = darkTheme) {
    HousingDetailScreen(uiState = state, onAction = {}, onNavigateBack = {})
}

@Preview(name = "detail content light", showBackground = true)
@Composable
internal fun DetailContentLightPreview() = DetailStatePreview(
    HousingDetailUiState(isLoading = false, listing = PreviewListing),
)

@Preview(name = "detail content dark", showBackground = true)
@Composable
internal fun DetailContentDarkPreview() = DetailStatePreview(
    HousingDetailUiState(isLoading = false, listing = PreviewListing),
    darkTheme = true,
)
