package com.giathinh.uthconnect.presentation.auth.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import com.giathinh.uthconnect.core.designsystem.component.uthInputFieldColors
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.core.designsystem.theme.UthTheme

internal val authInputShape = UthDimens.Radius.UtilityIconShape

@Composable
internal fun authInputColors() = with(MaterialTheme.colorScheme) {
    uthInputFieldColors().copy(
        focusedIndicatorColor = Color.Transparent,
        unfocusedIndicatorColor = Color.Transparent,
        disabledIndicatorColor = Color.Transparent,
        errorIndicatorColor = Color.Transparent,
        focusedContainerColor = primaryContainer,
        unfocusedContainerColor = surface,
        focusedLabelColor = primary,
        unfocusedLabelColor = onSurfaceVariant,
        focusedTrailingIconColor = primary,
        errorContainerColor = errorContainer,
    )
}

@Composable
internal fun Modifier.authInputShadow(): Modifier {
    val ink = UthTheme.extendedColors.brandInk
    return shadow(
        elevation = UthDimens.Elevation.Card,
        shape = authInputShape,
        clip = false,
        ambientColor = ink.copy(alpha = UthDimens.Opacity.CardShadowLight),
        spotColor = ink.copy(alpha = UthDimens.Opacity.CardShadowLight),
    )
}
