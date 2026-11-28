package com.giathinh.uthconnect.presentation.notificationshub

import androidx.compose.runtime.Composable
import com.giathinh.uthconnect.presentation.notification.NotificationRoute

/** Compatibility route that now opens the same inbox used by home and push navigation. */
@Composable
fun UserNotificationsRoute(
    onBack: () -> Unit,
    onOpenDetail: (String) -> Unit,
    onOpenSource: (String, String) -> Unit,
) {
    NotificationRoute(
        onBack = onBack,
        onOpenDetail = onOpenDetail,
        onOpenSource = onOpenSource,
    )
}
