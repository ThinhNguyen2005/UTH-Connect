package com.giathinh.uthconnect.presentation.home

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.giathinh.uthconnect.core.designsystem.theme.UthPreview
import com.giathinh.uthconnect.domain.model.Announcement
import com.giathinh.uthconnect.domain.model.AnnouncementCategory
import com.giathinh.uthconnect.domain.model.Event
import com.giathinh.uthconnect.domain.model.EventStatus
import com.giathinh.uthconnect.domain.model.HomeBanner
import java.time.LocalDateTime

internal val PreviewAnnouncements = listOf(
    Announcement(
        id = "preview-1",
        category = AnnouncementCategory.TRAINING,
        title = "Kế hoạch đăng ký học phần học kỳ mới",
        summary = "Cổng đăng ký mở từ 08:00 ngày 01/11 cho sinh viên khóa 2023 - 2025.",
        publisher = "Phòng Đào tạo",
        publishedAt = LocalDateTime.of(2026, 10, 29, 8, 30),
        isUnread = true,
    ),
    Announcement(
        id = "preview-2",
        category = AnnouncementCategory.STUDENT_AFFAIRS,
        title = "Chính sách hỗ trợ sinh viên có hoàn cảnh khó khăn",
        summary = "Hướng dẫn nộp hồ sơ xét trợ cấp xã hội đợt 1.",
        publisher = "Phòng CTSV",
        publishedAt = LocalDateTime.of(2026, 10, 27, 14, 0),
        source = "Cơ sở 1 & 2",
    ),
    Announcement(
        id = "preview-3",
        category = AnnouncementCategory.YOUTH_UNION,
        title = "Cập nhật hoạt động sinh viên sắp diễn ra",
        summary = "Ghi nhận điểm rèn luyện cho sinh viên tham gia Hội thao UTH.",
        publisher = "Đoàn Trường UTH",
        publishedAt = LocalDateTime.of(2026, 10, 24, 11, 0),
        source = "Cộng điểm ĐRL",
    ),
)

internal val PreviewBanners = listOf(
    HomeBanner(
        announcement = PreviewAnnouncements.first(),
        documentCode = "108/TB-ĐHGTVT",
        isMandatory = true,
    ),
    HomeBanner(
        announcement = PreviewAnnouncements[1],
        documentCode = "92/TB-CTSV",
    ),
    HomeBanner(announcement = PreviewAnnouncements[2]),
)

internal val PreviewEvents = listOf(
    Event(
        id = "e1",
        title = "Hội thảo Công nghệ và AI trong Giao thông Vận tải 2026",
        description = "Chia sẻ từ các chuyên gia đầu ngành.",
        orgId = "org1",
        orgName = "CLB Tin học UTH",
        location = "Hội trường A, Tầng 3",
        campus = "Cơ sở 1",
        startAt = System.currentTimeMillis() + 86_400_000L,
        endAt = System.currentTimeMillis() + 90_000_000L,
        capacity = 150,
        registeredCount = 45,
        status = EventStatus.PUBLISHED,
        points = 5,
    ),
    Event(
        id = "e2",
        title = "Giải Bóng đá Sinh viên UTH Mở rộng - Vòng Bảng",
        description = "Các trận đấu hấp dẫn giữa các khoa.",
        orgId = "org2",
        orgName = "Đoàn Thanh niên - Hội Sinh viên",
        location = "Sân bóng đá mini",
        campus = "Cơ sở 2",
        startAt = System.currentTimeMillis() + 172_800_000L,
        endAt = System.currentTimeMillis() + 180_000_000L,
        capacity = 300,
        registeredCount = 280,
        status = EventStatus.PUBLISHED,
        points = 8,
    ),
)

@Composable
internal fun HomeStatePreview(
    state: HomeUiState,
    darkTheme: Boolean = false,
) = UthPreview(darkTheme = darkTheme) {
    HomeScreen(uiState = state, onAction = {})
}

@Preview(name = "content light", showBackground = true)
@Composable
internal fun HomeContentPreview() = HomeStatePreview(
    HomeUiState(
        isLoading = false,
        banners = PreviewBanners,
        announcements = PreviewAnnouncements,
        events = PreviewEvents,
    ),
)

@Preview(name = "content dark", showBackground = true)
@Composable
internal fun HomeContentDarkPreview() = HomeStatePreview(
    HomeUiState(
        isLoading = false,
        banners = PreviewBanners,
        announcements = PreviewAnnouncements,
        events = PreviewEvents,
    ),
    darkTheme = true,
)

@Preview(name = "loading light", showBackground = true)
@Composable
internal fun HomeLoadingPreview() = HomeStatePreview(HomeUiState(isLoading = true))

@Preview(name = "loading dark", showBackground = true)
@Composable
internal fun HomeLoadingDarkPreview() = HomeStatePreview(HomeUiState(isLoading = true), darkTheme = true)

@Preview(name = "error light", showBackground = true)
@Composable
internal fun HomeErrorPreview() = HomeStatePreview(
    HomeUiState(isLoading = false, failure = HomeFailure.LoadFailed),
)

@Preview(name = "error dark", showBackground = true)
@Composable
internal fun HomeErrorDarkPreview() = HomeStatePreview(
    HomeUiState(isLoading = false, failure = HomeFailure.LoadFailed),
    darkTheme = true,
)

@Preview(name = "empty light", showBackground = true)
@Composable
internal fun HomeEmptyPreview() = HomeStatePreview(HomeUiState(isLoading = false))

@Preview(name = "empty dark", showBackground = true)
@Composable
internal fun HomeEmptyDarkPreview() = HomeStatePreview(HomeUiState(isLoading = false), darkTheme = true)

/** Font scale 130 % — kiểm tra layout không tràn/cắt chữ (`docs/Design-system.md` mục 8). */
@Preview(name = "content fontScale 130%", showBackground = true, fontScale = 1.3f)
@Composable
internal fun HomeContentFontScalePreview() = HomeStatePreview(
    HomeUiState(
        isLoading = false,
        banners = PreviewBanners,
        announcements = PreviewAnnouncements,
        events = PreviewEvents,
    ),
)
