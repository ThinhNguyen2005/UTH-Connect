package com.giathinh.uthconnect.presentation.rideshare.map

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.giathinh.uthconnect.core.designsystem.theme.UthPreview
import com.giathinh.uthconnect.domain.model.DetourEstimate
import com.giathinh.uthconnect.domain.model.GenderPreference
import com.giathinh.uthconnect.domain.model.GeoPoint
import com.giathinh.uthconnect.domain.model.RideAuthorSummary
import com.giathinh.uthconnect.domain.model.RideCandidate
import com.giathinh.uthconnect.domain.model.RideCost
import com.giathinh.uthconnect.domain.model.RideDirection
import com.giathinh.uthconnect.domain.model.RideMatchStatus
import com.giathinh.uthconnect.domain.model.RideMatchSummary
import com.giathinh.uthconnect.domain.model.RidePostSummary
import com.giathinh.uthconnect.domain.model.RideRole
import com.giathinh.uthconnect.domain.model.RideVehicle
import com.giathinh.uthconnect.domain.model.UthCampus
import kotlinx.collections.immutable.persistentListOf
import java.time.Instant

private const val PREVIEW_DRIVER_LAT = 10.8021
private const val PREVIEW_DRIVER_LNG = 106.7125
private const val PREVIEW_PASSENGER_LAT = 10.8105
private const val PREVIEW_PASSENGER_LNG = 106.7192

private fun sampleCandidates() = persistentListOf(
    RideCandidate(
        post = RidePostSummary(
            id = "preview-post-1",
            author = RideAuthorSummary(
                id = "author-1",
                displayName = "Minh Khôi",
                studentVerified = true,
            ),
            role = RideRole.DRIVER,
            direction = RideDirection.TO_CAMPUS,
            destinationCampus = UthCampus.CS1_QUANG_TRUNG,
            publicLocation = GeoPoint(PREVIEW_DRIVER_LAT, PREVIEW_DRIVER_LNG),
            areaLabel = "Ngã tư Hàng Xanh",
            departureAt = Instant.parse("2026-12-31T01:30:00Z"),
            seatsLeft = 1,
            seatsTotal = 1,
            cost = RideCost.FREE,
            vehicle = RideVehicle.MOTORBIKE,
            hasSpareHelmet = true,
            genderPreference = GenderPreference.ANY,
            note = "Đón tại trạm xăng đầu đường D2.",
        ),
        estimate = DetourEstimate(extraMeters = 600, extraMinutes = 3, isEstimateFallback = false),
    ),
    RideCandidate(
        post = RidePostSummary(
            id = "preview-post-2",
            author = RideAuthorSummary(
                id = "author-2",
                displayName = "Thảo Vy",
                studentVerified = true,
            ),
            role = RideRole.PASSENGER,
            direction = RideDirection.TO_CAMPUS,
            destinationCampus = UthCampus.CS1_QUANG_TRUNG,
            publicLocation = GeoPoint(PREVIEW_PASSENGER_LAT, PREVIEW_PASSENGER_LNG),
            areaLabel = "Cổng Giga Mall",
            departureAt = Instant.parse("2026-12-31T01:40:00Z"),
            seatsLeft = 1,
            seatsTotal = 1,
            cost = RideCost.SPLIT_FUEL,
            genderPreference = GenderPreference.FEMALE,
        ),
        estimate = DetourEstimate(extraMeters = 1200, extraMinutes = 5, isEstimateFallback = true),
    ),
)

private fun sampleActiveMatch() = RideMatchSummary(
    id = "preview-match-1",
    targetPostId = "preview-post-1",
    requesterId = "me",
    counterpartName = "Minh Khôi",
    areaLabel = "Ngã tư Hàng Xanh",
    status = RideMatchStatus.CONFIRMED,
)

@Preview(name = "RideShare Map Loading Light", showBackground = true)
@Composable
internal fun RideShareMapLoadingLightPreview() = UthPreview(darkTheme = false) {
    RideShareMapScreen(
        uiState = RideShareMapUiState(loadState = RideShareMapLoadState.Loading),
        onAction = {},
        onNavigateBack = {},
    )
}

@Preview(name = "RideShare Map Loading Dark", showBackground = true)
@Composable
internal fun RideShareMapLoadingDarkPreview() = UthPreview(darkTheme = true) {
    RideShareMapScreen(
        uiState = RideShareMapUiState(loadState = RideShareMapLoadState.Loading),
        onAction = {},
        onNavigateBack = {},
    )
}

@Preview(name = "RideShare Map Empty Light", showBackground = true)
@Composable
internal fun RideShareMapEmptyLightPreview() = UthPreview(darkTheme = false) {
    RideShareMapScreen(
        uiState = RideShareMapUiState(loadState = RideShareMapLoadState.Content),
        onAction = {},
        onNavigateBack = {},
    )
}

@Preview(name = "RideShare Map Empty Dark", showBackground = true)
@Composable
internal fun RideShareMapEmptyDarkPreview() = UthPreview(darkTheme = true) {
    RideShareMapScreen(
        uiState = RideShareMapUiState(loadState = RideShareMapLoadState.Content),
        onAction = {},
        onNavigateBack = {},
    )
}

@Preview(name = "RideShare Map Candidates Light", showBackground = true)
@Composable
internal fun RideShareMapCandidatesLightPreview() = UthPreview(darkTheme = false) {
    RideShareMapScreen(
        uiState = RideShareMapUiState(
            loadState = RideShareMapLoadState.Content,
            mode = RideShareMapMode.MATCHING,
            isVerified = true,
            candidates = sampleCandidates(),
            activeMatch = sampleActiveMatch(),
            activeMatchCount = 1,
            isListExpanded = true,
        ),
        onAction = {},
        onNavigateBack = {},
    )
}

@Preview(name = "RideShare Map Candidates Dark", showBackground = true)
@Composable
internal fun RideShareMapCandidatesDarkPreview() = UthPreview(darkTheme = true) {
    RideShareMapScreen(
        uiState = RideShareMapUiState(
            loadState = RideShareMapLoadState.Content,
            mode = RideShareMapMode.MATCHING,
            isVerified = true,
            candidates = sampleCandidates(),
            activeMatch = sampleActiveMatch(),
            activeMatchCount = 1,
            isListExpanded = true,
        ),
        onAction = {},
        onNavigateBack = {},
    )
}

@Preview(name = "RideShare Map Large Font", showBackground = true, fontScale = 1.5f)
@Composable
internal fun RideShareMapLargeFontPreview() = UthPreview(darkTheme = false) {
    RideShareMapScreen(
        uiState = RideShareMapUiState(
            loadState = RideShareMapLoadState.Content,
            mode = RideShareMapMode.BROWSE,
            isVerified = true,
            candidates = sampleCandidates(),
            activeMatchCount = 2,
            isListExpanded = true,
        ),
        onAction = {},
        onNavigateBack = {},
    )
}
