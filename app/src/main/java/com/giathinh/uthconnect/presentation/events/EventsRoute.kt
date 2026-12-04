package com.giathinh.uthconnect.presentation.events

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.util.ImageCompressor
import com.giathinh.uthconnect.presentation.common.messageText
import com.giathinh.uthconnect.presentation.scanner.QrScannerDialog
import kotlinx.coroutines.launch

private data class PendingBanner(val uri: Uri, val bytes: ByteArray)

@Composable
fun EventsRoute(
    onOpenAttendance: (String) -> Unit,
    onOpenDetail: (String) -> Unit = {},
    onNavigateBack: () -> Unit = {},
    viewModel: EventsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var scannerOpen by remember { mutableStateOf(false) }
    var pendingBanner by remember { mutableStateOf<PendingBanner?>(null) }
    var bannerError by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val invalidBannerMessage = stringResource(R.string.events_editor_err_banner)

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        bannerError = null
        scope.launch {
            when (val compressed = ImageCompressor.compress(context.contentResolver, uri)) {
                is ImageCompressor.Result.Success -> pendingBanner = PendingBanner(uri, compressed.bytes)

                is ImageCompressor.Result.Failure -> {
                    pendingBanner = null
                    bannerError = invalidBannerMessage
                }
            }
        }
    }
    LaunchedEffect(state.message) {
        if (state.message == SAVE_SUCCESS_MESSAGE) {
            pendingBanner = null
            bannerError = null
        }
    }

    EventsScreen(
        state = state,
        checkInResultMessage = if (!scannerOpen) {
            state.checkInAlreadyAt?.let { stringResource(R.string.event_checkin_already_at, it) }
                ?: if (state.checkInSucceeded) stringResource(R.string.event_checkin_success) else null
        } else {
            null
        },
        checkInErrorMessage = if (!scannerOpen) {
            state.checkInErrorCode?.messageText(state.checkInError) ?: state.checkInError
        } else {
            null
        },
        onRefresh = viewModel::pullToRefresh,
        onSave = { eventId, draft -> viewModel.saveEvent(eventId, draft, pendingBanner?.bytes) },
        onSetStatus = viewModel::setStatus,
        onOpenAttendance = onOpenAttendance,
        onOpenEventQr = { event -> viewModel.onEventQrAction(EventQrAction.Open(event)) },
        onOpenDetail = onOpenDetail,
        onSelectCampus = viewModel::selectCampus,
        onNavigateBack = onNavigateBack,
        bannerPreviewUri = pendingBanner?.uri,
        bannerError = bannerError,
        onPickBanner = {
            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        },
        onScan = {
            viewModel.clearCheckInResult()
            scannerOpen = true
        },
    )
    state.activeEventQrEvent?.let { qrEvent ->
        EventCheckInQrDialog(
            eventTitle = state.eventQr?.eventTitle?.ifBlank { qrEvent.title } ?: qrEvent.title,
            qr = state.eventQr,
            loading = state.loadingEventQr,
            errorMessage = state.eventQrErrorCode?.messageText(state.eventQrError) ?: state.eventQrError,
            onRefresh = { viewModel.onEventQrAction(EventQrAction.Refresh) },
            onDismiss = { viewModel.onEventQrAction(EventQrAction.Close) },
        )
    }
    if (scannerOpen) {
        QrScannerDialog(
            busy = state.checkingIn,
            resultMessage = if (state.checkInSucceeded) stringResource(R.string.event_checkin_success) else null,
            alreadyCheckedInMessage = state.checkInAlreadyAt?.let {
                stringResource(R.string.event_checkin_already_at, it)
            },
            errorMessage = state.checkInErrorCode?.messageText(state.checkInError) ?: state.checkInError,
            checkedInCount = state.checkedInCount,
            onDismiss = {
                scannerOpen = false
                if (!state.checkingIn) viewModel.clearCheckInResult()
            },
            onContinue = viewModel::clearCheckInResult,
            onToken = viewModel::checkIn,
        )
    }
}

private const val SAVE_SUCCESS_MESSAGE = "Đã lưu sự kiện"
