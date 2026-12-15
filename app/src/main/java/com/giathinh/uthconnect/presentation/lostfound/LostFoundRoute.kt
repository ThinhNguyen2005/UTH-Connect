package com.giathinh.uthconnect.presentation.lostfound

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/**
 * Entry-point route for Lost & Found feature, managing state subscription and navigation callbacks.
 */
@Composable
fun LostFoundRoute(
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    onListingClick: (String) -> Unit = {},
    viewModel: LostFoundViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var hasResumedOnce by rememberSaveable { mutableStateOf(false) }

    // Cập nhật lại feed khi quay về từ màn chi tiết (sau sửa / xóa / đổi trạng thái).
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        if (hasResumedOnce) {
            viewModel.onAction(LostFoundAction.SilentRefresh)
        } else {
            hasResumedOnce = true
        }
    }

    LostFoundScreen(
        uiState = uiState,
        onAction = viewModel::onAction,
        onNavigateBack = onNavigateBack,
        onListingClick = onListingClick,
        modifier = modifier,
    )
}

/**
 * Triggers a phone call intent with the given contact number, handling devices without a dialer.
 *
 * @param context Android context for launching the dialer intent.
 * @param phoneNumber Phone number string to dial.
 * @param onDialerUnavailable Callback invoked when no dialer application is present.
 */
fun dialPhoneNumberSafely(
    context: Context,
    phoneNumber: String,
    onDialerUnavailable: () -> Unit,
) {
    val sanitized = sanitizeDialablePhoneNumber(phoneNumber)
    if (sanitized.isNotEmpty()) {
        launchDialer(context, sanitized, onError = onDialerUnavailable)
    } else {
        onDialerUnavailable()
    }
}

internal fun sanitizeDialablePhoneNumber(raw: String): String {
    val trimmed = raw.trim()
    val body = if (trimmed.startsWith("+")) trimmed.drop(1) else trimmed
    val allowedOnly = body.all { it in '0'..'9' || it in " -.()" }
    val digits = if (allowedOnly) body.filter { it in '0'..'9' } else ""
    return when {
        digits.isEmpty() -> ""
        trimmed.startsWith("+") -> "+$digits"
        else -> digits
    }
}

internal fun launchDialer(
    context: Context,
    phone: String,
    intentFactory: (String) -> Intent = { Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", it, null)) },
    onError: () -> Unit,
) {
    try {
        val dialIntent = intentFactory(phone)
        context.startActivity(dialIntent)
    } catch (_: ActivityNotFoundException) {
        onError()
    } catch (_: SecurityException) {
        onError()
    }
}
