@file:Suppress("MatchingDeclarationName")

package com.giathinh.uthconnect.presentation.housing

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarVisuals
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.core.designsystem.theme.UthTheme

enum class HousingToastTone {
    SUCCESS,
    ERROR,
    INFO,
}

private data class HousingToastVisuals(
    override val message: String,
    val tone: HousingToastTone,
    override val actionLabel: String? = null,
    override val duration: SnackbarDuration = SnackbarDuration.Short,
    override val withDismissAction: Boolean = false,
) : SnackbarVisuals

/** Hiển thị toast nổi gọn theo Design System UTH; thay thế thông báo cũ nếu đang hiện. */
suspend fun SnackbarHostState.showHousingToast(
    message: String,
    tone: HousingToastTone = HousingToastTone.INFO,
    duration: SnackbarDuration = SnackbarDuration.Short,
) {
    currentSnackbarData?.dismiss()
    showSnackbar(HousingToastVisuals(message = message, tone = tone, duration = duration))
}

@Composable
fun HousingToastHost(
    hostState: SnackbarHostState,
    modifier: Modifier = Modifier,
) {
    SnackbarHost(
        hostState = hostState,
        modifier = modifier,
    ) { data ->
        if (data.visuals.actionLabel != null) {
            Snackbar(snackbarData = data)
        } else {
            val tone = (data.visuals as? HousingToastVisuals)?.tone ?: HousingToastTone.INFO
            HousingToastPill(message = data.visuals.message, tone = tone)
        }
    }
}

@Composable
private fun HousingToastPill(
    message: String,
    tone: HousingToastTone,
    modifier: Modifier = Modifier,
) {
    val extended = UthTheme.extendedColors
    val style = when (tone) {
        HousingToastTone.SUCCESS -> ToastStyle(
            container = extended.successContainer,
            content = extended.onSuccessContainer,
            accent = extended.success,
            icon = Icons.Filled.Check,
        )

        HousingToastTone.ERROR -> ToastStyle(
            container = extended.dangerContainer,
            content = extended.onDangerContainer,
            accent = extended.danger,
            icon = Icons.Filled.Warning,
        )

        HousingToastTone.INFO -> ToastStyle(
            container = extended.infoContainer,
            content = extended.onInfoContainer,
            accent = extended.info,
            icon = Icons.Filled.Info,
        )
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = UthDimens.Spacing.Lg, vertical = UthDimens.Spacing.Sm),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = UthDimens.Radius.LgShape,
            color = style.container,
            contentColor = style.content,
            shadowElevation = UthDimens.Elevation.QrFab,
            border = BorderStroke(
                UthDimens.Size.Stroke,
                style.accent.copy(alpha = UthDimens.Opacity.SubtleDivider),
            ),
        ) {
            Row(
                modifier = Modifier.padding(
                    horizontal = UthDimens.Spacing.Md,
                    vertical = UthDimens.Spacing.Sm,
                ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
            ) {
                Box(
                    modifier = Modifier
                        .size(UthDimens.Size.Badge)
                        .clip(CircleShape)
                        .background(style.accent),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = style.icon,
                        contentDescription = null,
                        tint = style.container,
                        modifier = Modifier.size(UthDimens.Size.IconBadge),
                    )
                }
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

private data class ToastStyle(
    val container: androidx.compose.ui.graphics.Color,
    val content: androidx.compose.ui.graphics.Color,
    val accent: androidx.compose.ui.graphics.Color,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
)
