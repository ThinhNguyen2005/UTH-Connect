package com.giathinh.uthconnect.presentation.lostfound

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.giathinh.uthconnect.core.designsystem.theme.UthPreview
import com.giathinh.uthconnect.domain.model.ItemCategory
import com.giathinh.uthconnect.domain.model.ListingKind
import com.giathinh.uthconnect.domain.model.LostFoundListing
import kotlinx.collections.immutable.persistentListOf

private val PreviewListings = persistentListOf(
    LostFoundListing(
        id = "1",
        title = "Thẻ sinh viên UTH kèm thẻ gửi xe",
        description = "Rơi gần khu vực thư viện CS1 vào buổi sáng, có bọc nhựa trong suốt.",
        kind = ListingKind.LOST,
        category = ItemCategory.STUDENT_CARD,
        location = "Thư viện CS1",
        date = "10/12/2026",
        contactName = "Nguyễn Văn A",
        contactPhone = "0912345678",
        userId = "owner-1",
    ),
    LostFoundListing(
        id = "2",
        title = "Ví da đen có thẻ ngân hàng và giấy tờ",
        description = "Đã tìm lại được tại phòng công tác sinh viên cơ sở Bình Thạnh.",
        kind = ListingKind.LOST,
        category = ItemCategory.WALLET_PAPERS,
        location = "Phòng CTSV CS1",
        date = "09/12/2026",
        contactName = "Trần Minh Tú",
        contactPhone = "0912345678",
        isResolved = true,
        userId = "other-user",
    ),
    LostFoundListing(
        id = "3",
        title = "Sạc MacBook Type-C 67W màu trắng",
        description = "Bỏ quên ở hàng ghế cuối giảng đường B204 sau ca chiều.",
        kind = ListingKind.LOST,
        category = ItemCategory.ELECTRONICS,
        location = "Phòng B204 CS1",
        date = "10/12/2026",
        contactName = "Lê Hoàng Nam",
        contactPhone = "0987654321",
        userId = "other-user",
    ),
    LostFoundListing(
        id = "4",
        title = "Bình giữ nhiệt Lock&Lock màu xanh navy",
        description = "Để quên gần khu vực căn tin tầng trệt CS2.",
        kind = ListingKind.LOST,
        category = ItemCategory.PERSONAL_ITEMS,
        location = "Căn tin CS2",
        date = "08/12/2026",
        contactName = "Phạm Quỳnh Anh",
        contactPhone = "0909111222",
        userId = "other-user",
    ),
    LostFoundListing(
        id = "5",
        title = "Tai nghe AirPods Pro hộp màu xanh",
        description = "Nhặt được tại giảng đường A102 sau tiết 3.",
        kind = ListingKind.FOUND,
        category = ItemCategory.ELECTRONICS,
        location = "Phòng A102 CS1",
        date = "10/12/2026",
        contactName = "Trần Thị B",
        contactPhone = "0987654321",
        userId = "other-user",
    ),
)

@Suppress("UnusedPrivateMember")
@Preview(name = "Grid Light", showBackground = true)
@Composable
private fun LostFoundScreenLightPreview() {
    UthPreview(darkTheme = false) {
        LostFoundScreen(
            uiState = LostFoundUiState(
                currentUserId = "owner-1",
                listings = PreviewListings,
            ),
            onAction = {},
            onNavigateBack = {},
            onListingClick = {},
        )
    }
}

@Suppress("UnusedPrivateMember")
@Preview(name = "Grid Dark", showBackground = true)
@Composable
private fun LostFoundScreenDarkPreview() {
    UthPreview(darkTheme = true) {
        LostFoundScreen(
            uiState = LostFoundUiState(
                currentUserId = "owner-1",
                listings = PreviewListings,
            ),
            onAction = {},
            onNavigateBack = {},
            onListingClick = {},
        )
    }
}

@Suppress("UnusedPrivateMember")
@Preview(name = "Loading Light", showBackground = true)
@Composable
private fun LostFoundScreenLoadingPreview() {
    UthPreview(darkTheme = false) {
        LostFoundScreen(
            uiState = LostFoundUiState(isLoading = true),
            onAction = {},
            onNavigateBack = {},
            onListingClick = {},
        )
    }
}

@Suppress("UnusedPrivateMember")
@Preview(name = "Empty Filtered", showBackground = true)
@Composable
private fun LostFoundScreenEmptyPreview() {
    UthPreview(darkTheme = false) {
        LostFoundScreen(
            uiState = LostFoundUiState(
                searchQuery = "MacBook",
                listings = persistentListOf(),
            ),
            onAction = {},
            onNavigateBack = {},
            onListingClick = {},
        )
    }
}

@Suppress("UnusedPrivateMember")
@Preview(name = "Error Light", showBackground = true)
@Composable
private fun LostFoundScreenErrorPreview() {
    UthPreview(darkTheme = false) {
        LostFoundScreen(
            uiState = LostFoundUiState(isError = true),
            onAction = {},
            onNavigateBack = {},
            onListingClick = {},
        )
    }
}

@Suppress("UnusedPrivateMember")
@Preview(name = "FontScale 200%", showBackground = true, fontScale = 2.0f)
@Composable
private fun LostFoundScreenLargeFontPreview() {
    UthPreview(darkTheme = false) {
        LostFoundScreen(
            uiState = LostFoundUiState(
                currentUserId = "owner-1",
                listings = PreviewListings,
            ),
            onAction = {},
            onNavigateBack = {},
            onListingClick = {},
        )
    }
}
