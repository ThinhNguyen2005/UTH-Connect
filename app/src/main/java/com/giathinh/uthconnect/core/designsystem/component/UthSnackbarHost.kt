package com.giathinh.uthconnect.core.designsystem.component

import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp

const val UTH_SNACKBAR_HOST_TAG = "uth_snackbar_host"

/**
 * SnackbarHost chuẩn cho các màn hình edge-to-edge dùng `contentWindowInsets = WindowInsets(0)`.
 * Tự chừa vùng thanh điều hướng hệ thống (cả cử chỉ và 3 nút) và bàn phím IME mà không cộng inset hai lần.
 */
@Composable
fun UthSnackbarHost(
    hostState: SnackbarHostState,
    modifier: Modifier = Modifier,
    extraBottomPadding: Dp? = null,
) {
    val safeModifier = modifier
        .navigationBarsPadding()
        .imePadding()
        .then(
            if (extraBottomPadding != null) {
                Modifier.padding(bottom = extraBottomPadding)
            } else {
                Modifier
            },
        )
        .testTag(UTH_SNACKBAR_HOST_TAG)

    SnackbarHost(
        hostState = hostState,
        modifier = safeModifier,
    )
}
