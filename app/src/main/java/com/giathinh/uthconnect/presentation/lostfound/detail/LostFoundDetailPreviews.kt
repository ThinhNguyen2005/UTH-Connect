package com.giathinh.uthconnect.presentation.lostfound.detail

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.giathinh.uthconnect.core.designsystem.theme.UthPreview
import com.giathinh.uthconnect.domain.model.ItemCategory
import com.giathinh.uthconnect.domain.model.ListingKind
import com.giathinh.uthconnect.domain.model.LostFoundListing

private val PreviewDetailItem = LostFoundListing(
    id = "detail-1",
    title = "Thẻ sinh viên UTH kèm thẻ gửi xe",
    description = "Rơi gần khu vực thư viện CS1 vào buổi sáng, có bọc nhựa trong suốt và móc khóa màu xanh navy.",
    kind = ListingKind.LOST,
    category = ItemCategory.STUDENT_CARD,
    location = "Thư viện CS1 · Cơ sở Bình Thạnh",
    date = "10/12/2026",
    contactName = "Nguyễn Minh Thắng",
    contactPhone = "0912345678",
    userId = "owner-1",
)

@Suppress("UnusedPrivateMember")
@Preview(name = "Detail Guest - Light", showBackground = true)
@Composable
private fun LostFoundDetailGuestLightPreview() {
    UthPreview(darkTheme = false) {
        LostFoundDetailScreen(
            uiState = LostFoundDetailUiState(
                isLoading = false,
                listing = PreviewDetailItem,
                isOwner = false,
            ),
            onAction = {},
            onNavigateBack = {},
        )
    }
}

@Suppress("UnusedPrivateMember")
@Preview(name = "Detail Guest - Dark", showBackground = true)
@Composable
private fun LostFoundDetailGuestDarkPreview() {
    UthPreview(darkTheme = true) {
        LostFoundDetailScreen(
            uiState = LostFoundDetailUiState(
                isLoading = false,
                listing = PreviewDetailItem,
                isOwner = false,
            ),
            onAction = {},
            onNavigateBack = {},
        )
    }
}

@Suppress("UnusedPrivateMember")
@Preview(name = "Detail Owner - Light", showBackground = true)
@Composable
private fun LostFoundDetailOwnerLightPreview() {
    UthPreview(darkTheme = false) {
        LostFoundDetailScreen(
            uiState = LostFoundDetailUiState(
                isLoading = false,
                listing = PreviewDetailItem,
                isOwner = true,
            ),
            onAction = {},
            onNavigateBack = {},
        )
    }
}

@Suppress("UnusedPrivateMember")
@Preview(name = "Detail Loading", showBackground = true)
@Composable
private fun LostFoundDetailLoadingPreview() {
    UthPreview(darkTheme = false) {
        LostFoundDetailScreen(
            uiState = LostFoundDetailUiState(isLoading = true),
            onAction = {},
            onNavigateBack = {},
        )
    }
}

@Suppress("UnusedPrivateMember")
@Preview(name = "Detail NotFound - Light", showBackground = true)
@Composable
private fun LostFoundDetailNotFoundLightPreview() {
    UthPreview(darkTheme = false) {
        LostFoundDetailScreen(
            uiState = LostFoundDetailUiState(
                isLoading = false,
                failure = LostFoundDetailFailure.NotFound,
            ),
            onAction = {},
            onNavigateBack = {},
        )
    }
}

@Suppress("UnusedPrivateMember")
@Preview(name = "Detail Error - Dark", showBackground = true)
@Composable
private fun LostFoundDetailErrorDarkPreview() {
    UthPreview(darkTheme = true) {
        LostFoundDetailScreen(
            uiState = LostFoundDetailUiState(
                isLoading = false,
                failure = LostFoundDetailFailure.LoadFailed,
            ),
            onAction = {},
            onNavigateBack = {},
        )
    }
}

@Suppress("UnusedPrivateMember")
@Preview(name = "Detail FontScale 200%", showBackground = true, fontScale = 2.0f)
@Composable
private fun LostFoundDetailLargeFontPreview() {
    UthPreview(darkTheme = false) {
        LostFoundDetailScreen(
            uiState = LostFoundDetailUiState(
                isLoading = false,
                listing = PreviewDetailItem,
                isOwner = true,
            ),
            onAction = {},
            onNavigateBack = {},
        )
    }
}
