package com.giathinh.uthconnect.presentation.auth.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.component.UthBrandMark
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.core.designsystem.theme.UthTheme
import com.giathinh.uthconnect.core.designsystem.theme.wordmark
import com.giathinh.uthconnect.presentation.auth.contract.LANGUAGE_CODE_ENGLISH
import com.giathinh.uthconnect.presentation.auth.contract.LANGUAGE_CODE_VIETNAMESE
import com.giathinh.uthconnect.presentation.auth.ui.authEntrance

/** Brand and language selector, stacked only when horizontal space is limited. */
@Composable
internal fun AuthTopBar(
    selectedLanguage: String,
    onSelectLanguage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val largeText = LocalDensity.current.fontScale >= UthDimens.Layout.LargeTextScale
    BoxWithConstraints(modifier = modifier.testTag("auth_brand_header")) {
        if (largeText || maxWidth < UthDimens.Layout.AuthCompactHeaderWidth) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.Start,
                verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
            ) {
                AuthBrandHeader()
                AuthLanguageSelector(selectedLanguage, onSelectLanguage)
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Md),
            ) {
                AuthBrandHeader(modifier = Modifier.weight(1f))
                AuthLanguageSelector(selectedLanguage, onSelectLanguage)
            }
        }
    }
}

@Composable
private fun AuthBrandHeader(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.authEntrance(0, 20f),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
    ) {
        UthBrandMark()
        Text(
            text = stringResource(R.string.auth_brand),
            style = MaterialTheme.typography.titleMedium.wordmark(),
            color = MaterialTheme.colorScheme.onBackground,
        )
    }
}

@Composable
private fun AuthLanguageSelector(
    selectedLanguage: String,
    onSelectLanguage: (String) -> Unit,
) {
    val extended = UthTheme.extendedColors
    Box(
        modifier = Modifier.testTag("auth_language_pill"),
        contentAlignment = Alignment.Center,
    ) {
        // Keep the visual control compact without reducing either touch target.
        Surface(
            modifier = Modifier
                .matchParentSize()
                .padding(
                    horizontal = UthDimens.Spacing.Xs,
                    vertical = UthDimens.Spacing.Sm,
                ),
            shape = MaterialTheme.shapes.small,
            color = extended.surfaceSubtle,
            border = BorderStroke(
                UthDimens.Size.Stroke,
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = UthDimens.Opacity.SubtleDivider),
            ),
        ) {}
        Row(modifier = Modifier.selectableGroup()) {
            LanguageOption(
                text = stringResource(R.string.auth_lang_vi),
                isSelected = selectedLanguage == LANGUAGE_CODE_VIETNAMESE,
                onClick = { onSelectLanguage(LANGUAGE_CODE_VIETNAMESE) },
            )
            LanguageOption(
                text = stringResource(R.string.auth_lang_en),
                isSelected = selectedLanguage == LANGUAGE_CODE_ENGLISH,
                onClick = { onSelectLanguage(LANGUAGE_CODE_ENGLISH) },
            )
        }
    }
}

@Composable
internal fun LanguageOption(
    text: String,
    isSelected: Boolean,
    onClick: () -> Unit,
) {
    val extended = UthTheme.extendedColors
    Box(
        modifier = Modifier
            .widthIn(min = UthDimens.Size.MinTouchTarget)
            .heightIn(min = UthDimens.Size.MinTouchTarget)
            .clip(MaterialTheme.shapes.small)
            .selectable(selected = isSelected, role = Role.RadioButton, onClick = onClick)
            .padding(
                horizontal = UthDimens.Spacing.Xs,
                vertical = UthDimens.Spacing.Sm,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .widthIn(min = UthDimens.Size.MinTouchTarget - UthDimens.Spacing.Xs * 2)
                .heightIn(min = UthDimens.Size.AuthLanguageVisualHeight)
                .clip(MaterialTheme.shapes.small)
                .background(if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent)
                .padding(horizontal = UthDimens.Spacing.Xs, vertical = UthDimens.Spacing.Xxs),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                color = if (isSelected) MaterialTheme.colorScheme.onPrimary else extended.textSecondary,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
            )
        }
    }
}
