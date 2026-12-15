package com.giathinh.uthconnect.core.designsystem.component

import android.animation.ValueAnimator
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens

@Composable
internal fun UthInlineProgress(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    announce: Boolean = true,
) {
    val label = stringResource(R.string.common_loading)
    val indicator = modifier.size(UthDimens.Size.ProgressInline).clearAndSetSemantics {
        if (announce) contentDescription = label
    }
    if (ValueAnimator.areAnimatorsEnabled()) {
        CircularProgressIndicator(
            modifier = indicator,
            color = color,
            strokeWidth = UthDimens.Size.ProgressInlineStroke,
        )
    } else {
        Box(indicator, contentAlignment = Alignment.Center) {
            Text("…", color = color, style = MaterialTheme.typography.labelSmall)
        }
    }
}
