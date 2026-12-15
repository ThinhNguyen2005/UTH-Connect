package com.giathinh.uthconnect.presentation.notification

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.component.UthSnackbarHost
import kotlinx.coroutines.flow.onSubscription
import kotlinx.coroutines.launch

/**
 * Tầng kết nối Composable Route cho màn hình Thông Báo:
 * Lấy ViewModel từ Hilt và hứng các sự kiện chuyển màn hình (Navigation Events).
 */
@Composable
fun NotificationRoute(
    onBack: () -> Unit,
    notificationId: String? = null,
    onOpenSource: (String, String) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier,
    viewModel: NotificationViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var incidentPushOpened by rememberSaveable(notificationId) { mutableStateOf(false) }
    val context = LocalContext.current
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.onInboxResumed() }

    LaunchedEffect(Unit) {
        if (
            Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    LaunchedEffect(notificationId) {
        viewModel.events
            .onSubscription {
                if (notificationId != null && !incidentPushOpened) {
                    viewModel.onAction(NotificationAction.LoadDetail(notificationId, fromPush = true))
                }
            }
            .collect { event ->
                when (event) {
                    is NotificationNavigationEvent.Back -> onBack()

                    is NotificationNavigationEvent.OpenSource -> {
                        if (event.fromPush) incidentPushOpened = true
                        onOpenSource(event.type, event.id)
                    }

                    is NotificationNavigationEvent.OpenDetail -> {
                        if (viewModel.uiState.value.detailId == event.notificationId) {
                            viewModel.onAction(NotificationAction.CollapseNotification)
                        } else {
                            viewModel.onAction(NotificationAction.LoadDetail(event.notificationId, markRead = false))
                        }
                    }
                }
            }
    }

    val snackbars = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    LaunchedEffect(uiState.inboxRefreshSucceeded) {
        if (uiState.inboxRefreshSucceeded) {
            viewModel.consumeInboxRefreshSuccess()
            scope.launch { snackbars.showSnackbar(context.getString(R.string.common_refresh_updated)) }
        }
    }
    Box(modifier = modifier.fillMaxSize()) {
        NotificationScreen(
            uiState = uiState,
            onAction = viewModel::onAction,
            onOpenSource = onOpenSource,
            focusedNotificationId = notificationId,
        )
        UthSnackbarHost(snackbars, modifier = Modifier.align(Alignment.BottomCenter))
    }
}
