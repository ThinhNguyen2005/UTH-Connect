package com.giathinh.uthconnect.presentation.utilities.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.component.UthMinimalTopBar
import com.giathinh.uthconnect.core.designsystem.component.UthPillTab
import com.giathinh.uthconnect.core.designsystem.component.UthSectionHeader
import com.giathinh.uthconnect.core.designsystem.component.UthSegmentedListItem
import com.giathinh.uthconnect.core.designsystem.theme.LocalUthBottomBarPadding
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.core.designsystem.theme.UthPreview
import com.giathinh.uthconnect.core.designsystem.theme.tabular
import com.giathinh.uthconnect.domain.model.LANGUAGE_TAG_ENGLISH
import com.giathinh.uthconnect.domain.model.LANGUAGE_TAG_VIETNAMESE
import com.giathinh.uthconnect.domain.model.ThemeMode

private const val SECTION_TWO_ITEMS = 2

@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    uiState: SettingsUiState = SettingsUiState(),
    onToggleTuitionReminder: (Boolean) -> Unit = {},
    onToggleTrainingPointNotif: (Boolean) -> Unit = {},
    onSelectLanguage: (String) -> Unit = {},
    onSelectThemeMode: (ThemeMode) -> Unit = {},
) {
    Scaffold(
        contentWindowInsets = WindowInsets(0),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            UthMinimalTopBar(
                title = stringResource(R.string.settings_title),
                onNavigateBack = onBack,
            )
        },
        modifier = modifier.fillMaxSize(),
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = UthDimens.Spacing.Xl),
        ) {
            UthSectionHeader(title = stringResource(R.string.settings_notification_header))
            SettingsNotificationsGroup(
                tuitionReminderEnabled = uiState.tuitionReminderEnabled,
                trainingPointNotifEnabled = uiState.trainingPointNotifEnabled,
                onToggleTuitionReminder = onToggleTuitionReminder,
                onToggleTrainingPointNotif = onToggleTrainingPointNotif,
            )

            UthSectionHeader(title = stringResource(R.string.settings_appearance_header))
            SettingsAppearanceGroup(
                languageTag = uiState.languageTag,
                themeMode = uiState.themeMode,
                onSelectLanguage = onSelectLanguage,
                onSelectThemeMode = onSelectThemeMode,
            )

            UthSectionHeader(title = stringResource(R.string.settings_app_info_header))
            SettingsAppInfoGroup(uiState = uiState)

            val bottomBarPadding = LocalUthBottomBarPadding.current
            Spacer(Modifier.height(UthDimens.Spacing.Xl + bottomBarPadding))
            if (bottomBarPadding <= UthDimens.Elevation.None) {
                Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
            }
        }
    }
}

@Composable
private fun SettingsNotificationsGroup(
    tuitionReminderEnabled: Boolean,
    trainingPointNotifEnabled: Boolean,
    onToggleTuitionReminder: (Boolean) -> Unit,
    onToggleTrainingPointNotif: (Boolean) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xxs),
    ) {
        UthSegmentedListItem(
            index = 0,
            count = SECTION_TWO_ITEMS,
            modifier = Modifier.toggleable(
                value = tuitionReminderEnabled,
                role = Role.Switch,
                onValueChange = onToggleTuitionReminder,
            ),
            headlineContent = {
                Text(
                    text = stringResource(R.string.settings_notif_tuition),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
            },
            supportingContent = {
                Text(
                    text = stringResource(R.string.settings_notif_tuition_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            trailingContent = {
                Switch(
                    checked = tuitionReminderEnabled,
                    onCheckedChange = null,
                )
            },
        )

        UthSegmentedListItem(
            index = 1,
            count = SECTION_TWO_ITEMS,
            modifier = Modifier.toggleable(
                value = trainingPointNotifEnabled,
                role = Role.Switch,
                onValueChange = onToggleTrainingPointNotif,
            ),
            headlineContent = {
                Text(
                    text = stringResource(R.string.settings_notif_training),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
            },
            supportingContent = {
                Text(
                    text = stringResource(R.string.settings_notif_training_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            trailingContent = {
                Switch(
                    checked = trainingPointNotifEnabled,
                    onCheckedChange = null,
                )
            },
        )
    }
}

@Composable
private fun SettingsAppearanceGroup(
    languageTag: String,
    themeMode: ThemeMode,
    onSelectLanguage: (String) -> Unit,
    onSelectThemeMode: (ThemeMode) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xxs),
    ) {
        UthSegmentedListItem(
            index = 0,
            count = SECTION_TWO_ITEMS,
            headlineContent = {
                Text(
                    text = stringResource(R.string.settings_language_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
            },
            supportingContent = {
                SettingsPillChoices(
                    description = stringResource(R.string.settings_language_desc),
                    options = listOf(
                        stringResource(R.string.settings_language_vi),
                        stringResource(R.string.settings_language_en),
                    ),
                    selectedIndex = selectedLanguageIndex(languageTag),
                    onSelectOption = { index -> onSelectLanguage(languageTagAt(index)) },
                )
            },
        )

        UthSegmentedListItem(
            index = 1,
            count = SECTION_TWO_ITEMS,
            headlineContent = {
                Text(
                    text = stringResource(R.string.settings_theme_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
            },
            supportingContent = {
                SettingsPillChoices(
                    description = stringResource(R.string.settings_theme_desc),
                    options = listOf(
                        stringResource(R.string.settings_theme_system),
                        stringResource(R.string.settings_theme_light),
                        stringResource(R.string.settings_theme_dark),
                    ),
                    selectedIndex = themeMode.ordinal,
                    onSelectOption = { index -> onSelectThemeMode(ThemeMode.entries[index]) },
                )
            },
        )
    }
}

@Composable
private fun SettingsAppInfoGroup(uiState: SettingsUiState) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xxs),
    ) {
        UthSegmentedListItem(
            index = 0,
            count = SECTION_TWO_ITEMS,
            headlineContent = {
                Text(
                    text = stringResource(R.string.settings_version_label),
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            trailingContent = {
                Text(
                    text = "${uiState.appVersion} (${uiState.buildNumber})",
                    style = MaterialTheme.typography.bodyMedium.tabular(),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
            },
        )

        UthSegmentedListItem(
            index = 1,
            count = SECTION_TWO_ITEMS,
            headlineContent = {
                Text(
                    text = stringResource(R.string.settings_team_label),
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            trailingContent = {
                Text(
                    text = uiState.developer.ifBlank { stringResource(R.string.settings_team_value) },
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SettingsPillChoices(
    description: String,
    options: List<String>,
    selectedIndex: Int,
    onSelectOption: (Int) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = description,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(UthDimens.Spacing.Sm))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
            verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs),
        ) {
            options.forEachIndexed { index, label ->
                UthPillTab(
                    label = label,
                    selected = index == selectedIndex,
                    onClick = { onSelectOption(index) },
                )
            }
        }
    }
}

private const val INDEX_VIETNAMESE = 0
private const val INDEX_ENGLISH = 1

private fun languageTagAt(index: Int): String = when (index) {
    INDEX_ENGLISH -> LANGUAGE_TAG_ENGLISH
    else -> LANGUAGE_TAG_VIETNAMESE
}

private fun selectedLanguageIndex(languageTag: String): Int = when (languageTag) {
    LANGUAGE_TAG_ENGLISH -> INDEX_ENGLISH
    else -> INDEX_VIETNAMESE
}

@Preview(name = "SettingsScreen Light", showBackground = true)
@Composable
private fun SettingsScreenPreview() {
    UthPreview {
        SettingsScreen(onBack = {})
    }
}

@Preview(name = "SettingsScreen Dark", showBackground = true)
@Composable
private fun SettingsScreenDarkPreview() {
    UthPreview(darkTheme = true) {
        SettingsScreen(onBack = {})
    }
}
