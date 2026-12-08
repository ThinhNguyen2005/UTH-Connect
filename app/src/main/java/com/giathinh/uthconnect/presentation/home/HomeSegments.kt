package com.giathinh.uthconnect.presentation.home

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.component.UthPillTab
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.presentation.reels.ReelsRoute

@Composable
internal fun HomeSegments(
    uiState: HomeUiState,
    onAction: (HomeAction) -> Unit,
    modifier: Modifier = Modifier,
    unreadNotificationCount: Int = 0,
) {
    var segment by rememberSaveable { mutableIntStateOf(0) }
    val holder = rememberSaveableStateHolder()
    val labels = listOf(R.string.reels_segment_news, R.string.reels_segment_community, R.string.reels_segment_reels)
    Column(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = UthDimens.Spacing.Xl, vertical = UthDimens.Spacing.Sm),
            horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
        ) {
            labels.forEachIndexed { index, label ->
                UthPillTab(
                    label = stringResource(label),
                    selected = segment == index,
                    onClick = { segment = index },
                )
            }
        }
        holder.SaveableStateProvider(segment) {
            when (segment) {
                0 -> HomeScreen(uiState, onAction, unreadNotificationCount = unreadNotificationCount)
                1 -> HomeCommunitySections(uiState, onAction, Modifier.verticalScroll(rememberScrollState()))
                else -> ReelsRoute()
            }
        }
    }
}
