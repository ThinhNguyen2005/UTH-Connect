package com.giathinh.uthconnect.presentation.utilities

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.component.UthContentSkeleton
import com.giathinh.uthconnect.core.designsystem.component.UthEmptyState
import com.giathinh.uthconnect.core.designsystem.component.UthSectionHeader
import com.giathinh.uthconnect.core.designsystem.component.UthSegmentedListItem
import com.giathinh.uthconnect.core.designsystem.theme.LocalUthBottomBarPadding
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.core.designsystem.theme.UthPreview
import com.giathinh.uthconnect.domain.model.DeliveryPhase
import com.giathinh.uthconnect.domain.model.UtilityModule
import com.giathinh.uthconnect.domain.model.UtilityModuleId

@Composable
fun UtilitiesScreen(
    uiState: UtilitiesUiState,
    onAction: (UtilitiesAction) -> Unit,
    onNavigateToCampuses: () -> Unit = {},
    onNavigateToSettings: () -> Unit = {},
    onNavigateToTickets: () -> Unit = {},
    onNavigateToSchedule: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = UthDimens.Spacing.Xl),
    ) {
        Spacer(Modifier.height(UthDimens.Spacing.Lg))
        Text(
            text = stringResource(R.string.utilities_title),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.semantics { heading() },
        )

        fun moduleTile(module: UtilityModule) = UtilityTile(module.id.iconRes(), module.id.titleRes()) {
            onAction(UtilitiesAction.OpenModule(module.id))
        }

        val enabled = uiState.modules.filter { it.enabled && it.id != UtilityModuleId.TIMETABLE }
        val events = enabled.filter { it.id == UtilityModuleId.EVENTS }
        val announcements = enabled.filter { it.id == UtilityModuleId.PUBLISH_ANNOUNCEMENT }
        val support = enabled - events - announcements

        UtilitySection(
            title = R.string.utilities_section_events,
            tiles = events.map(::moduleTile) + listOf(
                UtilityTile(R.drawable.ic_profile_tickets, R.string.tab_tickets, onNavigateToTickets),
                UtilityTile(R.drawable.ic_utilities_timetable, R.string.timetable_title, onNavigateToSchedule),
            ),
        )
        UtilitySection(
            title = R.string.utilities_section_support,
            tiles = support.map(::moduleTile) +
                UtilityTile(R.drawable.ic_utilities_campuses, R.string.utilities_grid_campuses, onNavigateToCampuses),
        )
        UtilitySection(
            title = R.string.utilities_section_system,
            tiles = announcements.map(::moduleTile) +
                UtilityTile(R.drawable.ic_utilities_settings, R.string.utilities_grid_settings, onNavigateToSettings),
        )

        when {
            uiState.isLoading && uiState.modules.isEmpty() -> {
                Spacer(Modifier.height(UthDimens.Spacing.Lg))
                UthContentSkeleton()
            }

            uiState.failure != null -> {
                Spacer(Modifier.height(UthDimens.Spacing.Lg))
                UthEmptyState(
                    title = stringResource(R.string.utilities_error_title),
                    body = stringResource(R.string.utilities_error_body),
                    icon = Icons.Filled.Warning,
                    actionLabel = stringResource(R.string.common_retry),
                    onAction = { onAction(UtilitiesAction.Retry) },
                )
            }

            uiState.isEmpty -> {
                Spacer(Modifier.height(UthDimens.Spacing.Lg))
                UthEmptyState(
                    title = stringResource(R.string.utilities_empty_title),
                    body = stringResource(R.string.utilities_empty_body),
                )
            }
        }

        Spacer(Modifier.height(UthDimens.Spacing.Xl + LocalUthBottomBarPadding.current))
    }
}

@Immutable
private data class UtilityTile(
    @param:DrawableRes val icon: Int,
    @param:StringRes val title: Int,
    val onClick: () -> Unit,
)

@Composable
private fun UtilitySection(@StringRes title: Int, tiles: List<UtilityTile>) {
    UthSectionHeader(title = stringResource(title))
    Column(verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xxs)) {
        tiles.forEachIndexed { index, tile ->
            UthSegmentedListItem(
                index = index,
                count = tiles.size,
                headlineContent = { Text(stringResource(tile.title)) },
                leadingContent = {
                    Icon(
                        painter = painterResource(tile.icon),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(UthDimens.Size.Icon),
                    )
                },
                trailingContent = {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        modifier = Modifier.size(UthDimens.Size.IconInline),
                    )
                },
                onClick = tile.onClick,
            )
        }
    }
}

@DrawableRes
private fun UtilityModuleId.iconRes(): Int = when (this) {
    UtilityModuleId.EVENTS -> R.drawable.ic_utilities_events
    UtilityModuleId.PUBLISH_ANNOUNCEMENT -> R.drawable.ic_notification
    UtilityModuleId.TIMETABLE -> R.drawable.ic_utilities_timetable
    UtilityModuleId.LOST_FOUND -> R.drawable.ic_utilities_lost_found
    UtilityModuleId.BOOKS -> R.drawable.ic_utilities_books
    UtilityModuleId.HOUSING -> R.drawable.ic_utilities_housing
    UtilityModuleId.INCIDENTS -> R.drawable.ic_utilities_incidents
    UtilityModuleId.RIDE_SHARE -> R.drawable.ic_utilities_rideshare
}

@StringRes
private fun UtilityModuleId.titleRes(): Int = when (this) {
    UtilityModuleId.EVENTS -> R.string.module_events_title
    UtilityModuleId.PUBLISH_ANNOUNCEMENT -> R.string.module_publish_announcement_title
    UtilityModuleId.TIMETABLE -> R.string.module_timetable_title
    UtilityModuleId.LOST_FOUND -> R.string.module_lost_found_title
    UtilityModuleId.BOOKS -> R.string.module_books_title
    UtilityModuleId.HOUSING -> R.string.module_housing_title
    UtilityModuleId.INCIDENTS -> R.string.module_incidents_title
    UtilityModuleId.RIDE_SHARE -> R.string.module_rideshare_title
}

private val PreviewModules = listOf(
    UtilityModule(UtilityModuleId.EVENTS, DeliveryPhase.MVP, enabled = true),
    UtilityModule(UtilityModuleId.TIMETABLE, DeliveryPhase.PHASE_2, enabled = false),
    UtilityModule(UtilityModuleId.LOST_FOUND, DeliveryPhase.PHASE_3, enabled = true),
    UtilityModule(UtilityModuleId.BOOKS, DeliveryPhase.BACKLOG, enabled = false),
    UtilityModule(UtilityModuleId.HOUSING, DeliveryPhase.BACKLOG, enabled = true),
    UtilityModule(UtilityModuleId.RIDE_SHARE, DeliveryPhase.BACKLOG, enabled = false),
)

@Composable
private fun UtilitiesStatePreview(state: UtilitiesUiState, darkTheme: Boolean = false) = UthPreview(darkTheme = darkTheme) {
    UtilitiesScreen(
        uiState = state,
        onAction = {},
    )
}

@Preview(name = "content light", showBackground = true)
@Composable
private fun UtilitiesContentPreview() = UtilitiesStatePreview(UtilitiesUiState(isLoading = false, modules = PreviewModules))

@Preview(name = "content dark", showBackground = true)
@Composable
private fun UtilitiesContentDarkPreview() = UtilitiesStatePreview(UtilitiesUiState(isLoading = false, modules = PreviewModules), darkTheme = true)

@Preview(name = "content large text", showBackground = true, fontScale = 1.5f)
@Composable
private fun UtilitiesContentLargeTextPreview() = UtilitiesStatePreview(UtilitiesUiState(isLoading = false, modules = PreviewModules))

@Preview(name = "content narrow", showBackground = true, widthDp = 320, heightDp = 640)
@Composable
private fun UtilitiesContentNarrowPreview() = UtilitiesStatePreview(UtilitiesUiState(isLoading = false, modules = PreviewModules))

@Preview(name = "content narrow large text", showBackground = true, widthDp = 320, heightDp = 640, fontScale = 1.5f)
@Composable
private fun UtilitiesContentNarrowLargeTextPreview() = UtilitiesStatePreview(UtilitiesUiState(isLoading = false, modules = PreviewModules))

@Preview(name = "loading light", showBackground = true)
@Composable
private fun UtilitiesLoadingPreview() = UtilitiesStatePreview(UtilitiesUiState(isLoading = true))

@Preview(name = "loading dark", showBackground = true)
@Composable
private fun UtilitiesLoadingDarkPreview() = UtilitiesStatePreview(UtilitiesUiState(isLoading = true), darkTheme = true)

@Preview(name = "empty light", showBackground = true)
@Composable
private fun UtilitiesEmptyPreview() = UtilitiesStatePreview(UtilitiesUiState(isLoading = false, modules = emptyList()))

@Preview(name = "empty dark", showBackground = true)
@Composable
private fun UtilitiesEmptyDarkPreview() = UtilitiesStatePreview(UtilitiesUiState(isLoading = false, modules = emptyList()), darkTheme = true)

@Preview(name = "error light", showBackground = true)
@Composable
private fun UtilitiesErrorPreview() = UtilitiesStatePreview(
    UtilitiesUiState(isLoading = false, failure = UtilitiesFailure.LoadFailed),
)

@Preview(name = "error dark", showBackground = true)
@Composable
private fun UtilitiesErrorDarkPreview() = UtilitiesStatePreview(
    UtilitiesUiState(isLoading = false, failure = UtilitiesFailure.LoadFailed),
    darkTheme = true,
)
