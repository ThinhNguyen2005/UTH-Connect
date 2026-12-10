package com.giathinh.uthconnect.presentation.lostfound.detail

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.presentation.lostfound.copyTextToClipboard
import com.giathinh.uthconnect.presentation.lostfound.dialPhoneNumberSafely
import kotlinx.coroutines.launch

/**
 * Route nối [LostFoundDetailViewModel] với [LostFoundDetailScreen] và xử lý các tác vụ hệ thống
 * (gọi điện, sao chép, chia sẻ, quay lại sau khi xóa).
 */
@Composable
fun LostFoundDetailRoute(
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: LostFoundDetailViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val latestOnNavigateBack by rememberUpdatedState(onNavigateBack)
    var hasResumedOnce by rememberSaveable { mutableStateOf(false) }
    var hasExited by rememberSaveable { mutableStateOf(false) }
    val navigateBackOnce: () -> Unit = {
        if (!hasExited) {
            hasExited = true
            latestOnNavigateBack()
        }
    }

    BackHandler(enabled = !hasExited) {
        navigateBackOnce()
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        if (hasResumedOnce) {
            viewModel.onAction(LostFoundDetailAction.Refresh)
        } else {
            hasResumedOnce = true
        }
    }

    LaunchedEffect(viewModel, context) {
        viewModel.events.collect { event ->
            when (event) {
                is LostFoundDetailEvent.CallPhone -> {
                    dialPhoneNumberSafely(
                        context = context,
                        phoneNumber = event.phoneNumber,
                        onDialerUnavailable = {
                            viewModel.onAction(LostFoundDetailAction.ShowDialerUnavailable)
                        },
                    )
                }

                is LostFoundDetailEvent.CopyPhone -> {
                    copyTextToClipboard(context, label = "phone", text = event.phoneNumber)
                    snackbarHostState.currentSnackbarData?.dismiss()
                    launch {
                        snackbarHostState.showSnackbar(context.getString(R.string.lostfound_phone_copied))
                    }
                }

                is LostFoundDetailEvent.CopyLocation -> {
                    copyTextToClipboard(context, label = "location", text = event.location)
                    snackbarHostState.currentSnackbarData?.dismiss()
                    launch {
                        snackbarHostState.showSnackbar(context.getString(R.string.lostfound_location_copied))
                    }
                }

                is LostFoundDetailEvent.ShareListing -> {
                    val shareParts = buildList {
                        add(context.getString(R.string.lostfound_detail_share_prefix, event.title))
                        if (event.location.isNotBlank()) {
                            add(context.getString(R.string.lostfound_detail_share_location, event.location))
                        }
                        if (event.contactPhone.isNotBlank()) {
                            add(context.getString(R.string.lostfound_detail_share_contact, event.contactPhone))
                        }
                    }
                    val shareText = shareParts.joinToString(separator = " · ")
                    val sendIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, shareText)
                    }
                    val chooser = Intent.createChooser(sendIntent, context.getString(R.string.lostfound_detail_share))
                    try {
                        context.startActivity(chooser)
                    } catch (_: ActivityNotFoundException) {
                        snackbarHostState.currentSnackbarData?.dismiss()
                        launch {
                            snackbarHostState.showSnackbar(
                                context.getString(R.string.lostfound_detail_share_unavailable),
                            )
                        }
                    } catch (_: SecurityException) {
                        snackbarHostState.currentSnackbarData?.dismiss()
                        launch {
                            snackbarHostState.showSnackbar(
                                context.getString(R.string.lostfound_detail_share_unavailable),
                            )
                        }
                    }
                }

                LostFoundDetailEvent.Deleted -> navigateBackOnce()
            }
        }
    }

    LostFoundDetailScreen(
        uiState = uiState,
        onAction = viewModel::onAction,
        onNavigateBack = navigateBackOnce,
        snackbarHostState = snackbarHostState,
        modifier = modifier,
    )
}
