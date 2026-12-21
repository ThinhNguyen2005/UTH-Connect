package com.giathinh.uthconnect.presentation.auth.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens

/** Shared auth layout: bottom anchor when content fits, normal scrolling when it does not. */
@Composable
internal fun AuthScaffold(
    header: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    backdrop: @Composable () -> Unit = {},
    footer: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val largeText = LocalDensity.current.fontScale >= UthDimens.Layout.LargeTextScale
    val scrollState = rememberScrollState()

    Box(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        backdrop()
        BoxWithConstraints(
            modifier = Modifier.fillMaxSize().safeDrawingPadding().imePadding(),
            contentAlignment = Alignment.TopCenter,
        ) {
            val horizontalPadding = if (largeText || maxWidth < UthDimens.Layout.AuthCompactScreenWidth) {
                UthDimens.Spacing.Md
            } else {
                UthDimens.Spacing.Xl
            }
            val formSpacing = if (largeText || maxHeight < UthDimens.Layout.AuthCompactViewportHeight) {
                UthDimens.Spacing.Lg
            } else {
                UthDimens.Spacing.Xxl
            }

            // The min height is captured before verticalScroll removes the height bound.
            // SpaceBetween uses only real remaining space; nothing is pinned over the form.
            Column(
                modifier = Modifier
                    .widthIn(max = UthDimens.Layout.AuthContentMaxWidth)
                    .fillMaxWidth()
                    .verticalScroll(scrollState)
                    .heightIn(min = maxHeight)
                    .padding(
                        start = horizontalPadding,
                        end = horizontalPadding,
                        top = UthDimens.Spacing.Lg,
                        bottom = if (largeText || maxHeight < UthDimens.Layout.AuthCompactViewportHeight) {
                            UthDimens.Spacing.Lg
                        } else {
                            UthDimens.Spacing.Xl
                        },
                    ),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = if (footer != null) Arrangement.SpaceBetween else Arrangement.Top,
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    header()
                    Spacer(Modifier.height(formSpacing))
                    content()
                }

                if (footer != null) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Spacer(Modifier.height(UthDimens.Spacing.Xxl))
                        footer()
                    }
                }
            }
        }
    }
}
