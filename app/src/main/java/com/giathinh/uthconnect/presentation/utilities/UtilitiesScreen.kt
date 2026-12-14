package com.giathinh.uthconnect.presentation.utilities

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.component.BadgeTone
import com.giathinh.uthconnect.core.designsystem.component.UthCard
import com.giathinh.uthconnect.core.designsystem.component.UthContentSkeleton
import com.giathinh.uthconnect.core.designsystem.component.UthEmptyState
import com.giathinh.uthconnect.core.designsystem.component.UthSectionHeader
import com.giathinh.uthconnect.core.designsystem.component.UthSegmentedListItem
import com.giathinh.uthconnect.core.designsystem.component.UthStatusBadge
import com.giathinh.uthconnect.core.designsystem.theme.LocalUthBottomBarPadding
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.core.designsystem.theme.UthPreview
import com.giathinh.uthconnect.domain.model.DeliveryPhase
import com.giathinh.uthconnect.domain.model.UtilityModule
import com.giathinh.uthconnect.domain.model.UtilityModuleId

/**
 * Màn hình Trung tâm Tiện ích (`docs/Design-system.md` mục 4.12):
 * render đủ 4 trạng thái (Loading, Error, Empty, Content) và chia 2 nhóm chức năng chính
 * (**Học tập & Hành chính**, **Đời sống & Hỗ trợ**) kèm danh sách dịch vụ sắp ra mắt.
 */
@Composable
fun UtilitiesScreen(
    uiState: UtilitiesUiState,
    onAction: (UtilitiesAction) -> Unit,
    onNavigateToTuition: () -> Unit = {},
    onNavigateToTrainingPoint: () -> Unit = {},
    onNavigateToCampuses: () -> Unit = {},
    onNavigateToSettings: () -> Unit = {},
    onNavigateToTickets: () -> Unit = {},
    onNavigateToSchedule: () -> Unit = {},
    studentAssistantEnabled: Boolean = false,
    onNavigateToStudentAssistant: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    fun onTileTarget(target: UtilityTileTarget) {
        when (target) {
            UtilityTileTarget.Tuition -> onNavigateToTuition()
            UtilityTileTarget.TrainingPoint -> onNavigateToTrainingPoint()
            UtilityTileTarget.Campuses -> onNavigateToCampuses()
            UtilityTileTarget.Settings -> onNavigateToSettings()
            UtilityTileTarget.Tickets -> onNavigateToTickets()
            UtilityTileTarget.Schedule -> onNavigateToSchedule()
            UtilityTileTarget.StudentAssistant -> onNavigateToStudentAssistant()
            is UtilityTileTarget.Module -> onAction(UtilitiesAction.OpenModule(target.moduleId))
        }
    }

    val columns = if (LocalDensity.current.fontScale >= UthDimens.Layout.LargeTextScale) {
        1
    } else {
        UthDimens.Layout.FeatureGridColumns
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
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
        Spacer(Modifier.height(UthDimens.Spacing.Xs))
        Text(
            text = stringResource(R.string.utilities_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        UtilitiesContentSections(
            modules = uiState.modules,
            columns = columns,
            studentAssistantEnabled = studentAssistantEnabled,
            onTileClick = ::onTileTarget,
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

@Composable
private fun UtilitiesContentSections(
    modules: List<UtilityModule>,
    columns: Int,
    studentAssistantEnabled: Boolean = false,
    onTileClick: (UtilityTileTarget) -> Unit,
) {
    val enabledModules = modules.filter { it.enabled }
    val upcomingModules = modules.filterNot { it.enabled }

    val academicTiles = buildList {
        add(
            UtilityTile(
                icon = R.drawable.ic_utilities_tuition,
                title = stringResource(R.string.utilities_grid_tuition),
                subtitle = stringResource(R.string.utilities_grid_tuition_desc),
                target = UtilityTileTarget.Tuition,
            ),
        )
        add(
            UtilityTile(
                icon = R.drawable.ic_utilities_training_point,
                title = stringResource(R.string.utilities_grid_training_point),
                subtitle = stringResource(R.string.utilities_grid_training_point_desc),
                target = UtilityTileTarget.TrainingPoint,
            ),
        )
        add(
            UtilityTile(
                icon = R.drawable.ic_profile_tickets,
                title = stringResource(R.string.tab_tickets),
                subtitle = stringResource(R.string.utilities_grid_tickets_desc),
                target = UtilityTileTarget.Tickets,
            ),
        )
        add(
            UtilityTile(
                icon = R.drawable.ic_utilities_timetable,
                title = stringResource(R.string.timetable_title),
                subtitle = stringResource(R.string.utilities_grid_schedule_desc),
                target = UtilityTileTarget.Schedule,
            ),
        )
        enabledModules
            .filter { it.id.isAcademicSection() }
            .forEach { add(it.toTile()) }
    }

    val campusLifeTiles = buildList {
        enabledModules
            .filterNot { it.id.isAcademicSection() }
            .forEach { add(it.toTile()) }
        add(
            UtilityTile(
                icon = R.drawable.ic_utilities_campuses,
                title = stringResource(R.string.utilities_grid_campuses),
                subtitle = stringResource(R.string.utilities_grid_campuses_desc),
                target = UtilityTileTarget.Campuses,
            ),
        )
        add(
            UtilityTile(
                icon = R.drawable.ic_utilities_settings,
                title = stringResource(R.string.utilities_grid_settings),
                subtitle = stringResource(R.string.utilities_grid_settings_desc),
                target = UtilityTileTarget.Settings,
            ),
        )
        if (studentAssistantEnabled) {
            add(
                UtilityTile(
                    icon = R.drawable.ic_utilities_events,
                    title = stringResource(R.string.student_assistant_title),
                    subtitle = stringResource(R.string.student_assistant_utility_subtitle),
                    target = UtilityTileTarget.StudentAssistant,
                ),
            )
        }
    }

    UthSectionHeader(title = stringResource(R.string.utilities_section_academic))
    UtilityTileGrid(tiles = academicTiles, columns = columns, onTileClick = onTileClick)

    UthSectionHeader(title = stringResource(R.string.utilities_section_campus_life))
    UtilityTileGrid(tiles = campusLifeTiles, columns = columns, onTileClick = onTileClick)

    if (upcomingModules.isNotEmpty()) {
        UthSectionHeader(title = stringResource(R.string.utilities_section_upcoming))
        UpcomingModulesList(modules = upcomingModules)
    }
}

@Composable
private fun UtilityTileGrid(
    tiles: List<UtilityTile>,
    columns: Int,
    onTileClick: (UtilityTileTarget) -> Unit,
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Md),
        modifier = Modifier.fillMaxWidth(),
    ) {
        tiles.chunked(columns).forEach { rowTiles ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Md),
            ) {
                rowTiles.forEach { tile ->
                    UtilityGridCard(
                        tile = tile,
                        onClick = { onTileClick(tile.target) },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .then(
                                if (tile.target == UtilityTileTarget.StudentAssistant) {
                                    Modifier.testTag("utilities_student_assistant")
                                } else {
                                    Modifier
                                },
                            ),
                    )
                }
                if (rowTiles.size < columns) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun UtilityGridCard(
    tile: UtilityTile,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    UthCard(
        modifier = modifier.heightIn(min = UthDimens.Size.MinTouchTarget),
        onClick = onClick,
        contentPadding = true,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top,
        ) {
            UtilityIconFrame(
                iconRes = tile.icon,
                container = UthDimens.Size.UtilityIconContainer,
                icon = UthDimens.Size.Icon,
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(UthDimens.Size.IconInline),
            )
        }

        Spacer(Modifier.height(UthDimens.Spacing.Md))

        Text(
            text = tile.title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (tile.subtitle.isNotBlank()) {
            Spacer(Modifier.height(UthDimens.Spacing.Xs))
            Text(
                text = tile.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun UpcomingModulesList(modules: List<UtilityModule>) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xxs),
    ) {
        modules.forEachIndexed { index, module ->
            UthSegmentedListItem(
                index = index,
                count = modules.size,
                headlineContent = {
                    Text(
                        text = stringResource(module.id.titleRes()),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                supportingContent = {
                    Text(
                        text = stringResource(module.id.descRes()),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                leadingContent = {
                    UtilityIconFrame(
                        iconRes = module.id.iconRes(),
                        container = UthDimens.Size.UtilityServiceIconContainer,
                        icon = UthDimens.Size.Icon,
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
                trailingContent = {
                    UthStatusBadge(
                        text = stringResource(module.phase.labelRes()),
                        tone = BadgeTone.Neutral,
                    )
                },
            )
        }
    }
}

@Composable
private fun UtilityIconFrame(
    @DrawableRes iconRes: Int,
    container: Dp,
    icon: Dp,
    containerColor: Color,
    contentColor: Color,
) {
    Box(
        modifier = Modifier
            .size(container)
            .background(
                color = containerColor,
                shape = UthDimens.Radius.UtilityIconShape,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(icon),
        )
    }
}

@Composable
private fun UtilityModule.toTile(): UtilityTile = UtilityTile(
    icon = id.iconRes(),
    title = stringResource(id.titleRes()),
    subtitle = stringResource(id.descRes()),
    target = UtilityTileTarget.Module(id),
)

private fun UtilityModuleId.isAcademicSection(): Boolean = this == UtilityModuleId.PUBLISH_ANNOUNCEMENT ||
    this == UtilityModuleId.TIMETABLE

@Immutable
private data class UtilityTile(
    @param:DrawableRes val icon: Int,
    val title: String,
    val subtitle: String,
    val target: UtilityTileTarget,
)

@Immutable
private sealed interface UtilityTileTarget {
    data object Tuition : UtilityTileTarget
    data object TrainingPoint : UtilityTileTarget
    data object Campuses : UtilityTileTarget
    data object Settings : UtilityTileTarget
    data object Tickets : UtilityTileTarget
    data object Schedule : UtilityTileTarget
    data object StudentAssistant : UtilityTileTarget
    data class Module(val moduleId: UtilityModuleId) : UtilityTileTarget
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

@StringRes
private fun UtilityModuleId.descRes(): Int = when (this) {
    UtilityModuleId.EVENTS -> R.string.module_events_desc
    UtilityModuleId.PUBLISH_ANNOUNCEMENT -> R.string.module_publish_announcement_desc
    UtilityModuleId.TIMETABLE -> R.string.module_timetable_desc
    UtilityModuleId.LOST_FOUND -> R.string.module_lost_found_desc
    UtilityModuleId.BOOKS -> R.string.module_books_desc
    UtilityModuleId.HOUSING -> R.string.module_housing_desc
    UtilityModuleId.INCIDENTS -> R.string.module_incidents_desc
    UtilityModuleId.RIDE_SHARE -> R.string.module_rideshare_desc
}

@StringRes
private fun DeliveryPhase.labelRes(): Int = when (this) {
    DeliveryPhase.MVP -> R.string.phase_mvp
    DeliveryPhase.PHASE_2 -> R.string.phase_2
    DeliveryPhase.PHASE_3 -> R.string.phase_3
    DeliveryPhase.BACKLOG -> R.string.phase_backlog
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
