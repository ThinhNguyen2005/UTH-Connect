package com.giathinh.uthconnect.presentation.scanner

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.domain.model.UserRole
import com.giathinh.uthconnect.presentation.common.messageText
import kotlinx.serialization.Serializable

@Serializable data object ScannerDestination

fun NavGraphBuilder.scannerGraph(navController: NavHostController) {
    composable<ScannerDestination> { ScannerRoute(onBack = { navController.popBackStack() }) }
}

@Composable
fun ScannerRoute(
    onBack: () -> Unit,
    viewModel: ScannerViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    val resultMessage = if (state.checkInSucceeded) {
        val title = state.successEventTitle
        if (!title.isNullOrBlank()) {
            stringResource(
                R.string.event_self_checkin_success,
                title,
                state.successCheckedInAt.orEmpty(),
            )
        } else {
            stringResource(R.string.event_checkin_success)
        }
    } else {
        null
    }

    val alreadyCheckedInMessage = state.alreadyCheckedInAt?.let { checkedAt ->
        val title = state.alreadyCheckedInEventTitle
        if (!title.isNullOrBlank()) {
            stringResource(R.string.event_self_checkin_already_at, title, checkedAt)
        } else {
            stringResource(R.string.event_checkin_already_at, checkedAt)
        }
    }

    val errorMessage = state.errorCode?.messageText(state.errorDetail) ?: state.errorDetail
    val isParticipantOnly = !state.role.canCheckInTickets
    val accountRoleLabel = stringResource(
        when (state.role) {
            UserRole.ADMIN -> R.string.scanner_role_admin
            UserRole.ORGANIZER -> R.string.scanner_role_organizer
            UserRole.STUDENT -> R.string.scanner_role_student
        },
    )

    QrScannerContent(
        busy = state.checkingIn,
        resultMessage = resultMessage,
        alreadyCheckedInMessage = alreadyCheckedInMessage,
        errorMessage = errorMessage,
        checkedInCount = state.checkedInCount,
        onDismiss = {
            if (!state.checkingIn) viewModel.clearResult()
            onBack()
        },
        onContinue = viewModel::clearResult,
        onToken = viewModel::onToken,
        modifier = Modifier.fillMaxSize(),
        hintOverride = stringResource(
            if (isParticipantOnly) R.string.scanner_hint_student else R.string.scanner_hint_two_way,
        ),
        countTextOverride = if (isParticipantOnly) {
            stringResource(R.string.scanner_count_student, state.checkedInCount)
        } else {
            null
        },
        accountRoleLabel = accountRoleLabel,
    )
}
