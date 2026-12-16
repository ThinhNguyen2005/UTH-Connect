package com.giathinh.uthconnect.presentation.tickets

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import androidx.navigation.toRoute
import com.giathinh.uthconnect.presentation.common.messageText
import com.giathinh.uthconnect.presentation.eventdetail.EventDetailDestination
import com.giathinh.uthconnect.presentation.scanner.ScannerDestination

/** Nối state holder với màn danh sách và điều hướng đến vé đã chọn. */
@Composable
fun TicketsRoute(
    navController: NavHostController,
    viewModel: TicketsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                TicketsEvent.OpenScanner -> navController.navigate(ScannerDestination)
                is TicketsEvent.OpenQr -> navController.navigate(TicketQrDestination(event.ticketId))
                is TicketsEvent.OpenEventDetail -> navController.navigate(EventDetailDestination(event.eventId))
            }
        }
    }
    TicketsScreen(
        uiState = state,
        onAction = viewModel::onAction,
        onBack = { navController.popBackStack() },
    )
}

/** Màn QR dùng state holder của graph cha để tránh tải lại danh sách khi mở vé. */
@Composable
fun TicketQrRoute(
    entry: NavBackStackEntry,
    navController: NavHostController,
) {
    val parentEntry = remember(entry) { navController.getBackStackEntry(TicketsDestination) }
    val viewModel: TicketsViewModel = hiltViewModel(parentEntry)
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val ticketId = entry.toRoute<TicketQrDestination>().ticketId
    val closeAndBack = {
        viewModel.onAction(TicketsAction.CloseTicket)
        navController.popBackStack()
        Unit
    }
    BackHandler(onBack = closeAndBack)
    TicketQrScreen(
        ticket = state.selectedTicket?.takeIf { it.id == ticketId },
        studentName = state.studentName,
        qrToken = state.qrToken,
        qrError = state.qrErrorCode?.messageText(state.qrError) ?: state.qrError,
        onOpenEventDetail = { eventId -> navController.navigate(EventDetailDestination(eventId)) },
        onBack = closeAndBack,
    )
}
