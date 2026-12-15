package com.giathinh.uthconnect.presentation.incidents

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.progressSemantics
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.giathinh.uthconnect.core.designsystem.component.UthCard
import com.giathinh.uthconnect.core.designsystem.component.UthSkeletonBlock
import com.giathinh.uthconnect.core.designsystem.component.UthSkeletonText
import com.giathinh.uthconnect.core.designsystem.component.rememberUthSkeletonProgress
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens

@Composable
internal fun IncidentListSkeleton(tab: IncidentTab) {
    val progress = rememberUthSkeletonProgress()
    val typography = MaterialTheme.typography
    Column(
        modifier = Modifier.fillMaxWidth().progressSemantics().padding(UthDimens.Spacing.Lg),
        verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Md),
    ) {
        repeat(UthDimens.Layout.HomeSkeletonRowCount) {
            UthCard(modifier = Modifier.fillMaxWidth()) {
                UthSkeletonText(progress, typography.labelLarge, Modifier.fillMaxWidth(0.8f))
                Spacer(Modifier.height(UthDimens.Spacing.Xs))
                UthSkeletonText(progress, typography.titleMedium, Modifier.fillMaxWidth(), lines = 2)
                Spacer(Modifier.height(UthDimens.Spacing.Xxs))
                UthSkeletonText(progress, typography.bodySmall, Modifier.fillMaxWidth(0.6f))
                if (tab == IncidentTab.CAMPUS_FEED) {
                    Spacer(Modifier.height(UthDimens.Spacing.Xs))
                    UthSkeletonBlock(
                        progress,
                        Modifier.align(Alignment.End).fillMaxWidth(0.35f).height(UthDimens.Size.ButtonHeight),
                    )
                }
            }
        }
    }
}
