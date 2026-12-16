package com.giathinh.uthconnect.presentation.housing

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens

/**
 * Điểm nối duy nhất của module với Hilt (docs/CODING_STANDARDS.md mục 3.2):
 * thu UiState, hứng event một lần thành snackbar và gọi [HousingScreen] stateless.
 */
@Composable
fun HousingRoute(
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    onListingClick: (String) -> Unit = {},
    onCreatePost: () -> Unit = {},
    onMyListings: () -> Unit = {},
    viewModel: HousingViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbars = remember { SnackbarHostState() }
    // Đăng tin / đánh dấu hết phòng ở màn con xong quay về phải thấy feed mới.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.onAction(HousingAction.Refresh) }
    LaunchedEffect(viewModel, context) {
        viewModel.events.collectHousingEvents(
            onCall = { phoneNumber ->
                val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phoneNumber"))
                context.startActivity(intent)
            },
        ) { event ->
            when (event) {
                is HousingEvent.CallPhone -> Unit

                HousingEvent.ReportAccepted ->
                    snackbars.showHousingToast(
                        context.getString(R.string.housing_report_accepted),
                        tone = HousingToastTone.SUCCESS,
                    )

                HousingEvent.ReportRejected ->
                    snackbars.showHousingToast(
                        context.getString(R.string.housing_report_rejected),
                        tone = HousingToastTone.ERROR,
                    )

                HousingEvent.RefreshSucceeded ->
                    snackbars.showHousingToast(
                        context.getString(R.string.common_refresh_updated),
                        tone = HousingToastTone.SUCCESS,
                    )

                HousingEvent.RefreshFailed -> {
                    val result = snackbars.showSnackbar(
                        message = context.getString(R.string.housing_refresh_error),
                        actionLabel = context.getString(R.string.common_retry),
                        duration = SnackbarDuration.Long,
                    )
                    if (result == SnackbarResult.ActionPerformed) viewModel.onAction(HousingAction.PullToRefresh)
                }
            }
        }
    }
    Box(modifier = modifier.fillMaxSize()) {
        HousingScreen(
            uiState = uiState,
            onAction = viewModel::onAction,
            onNavigateBack = onNavigateBack,
            onListingClick = onListingClick,
            onCreatePost = onCreatePost,
            onMyListings = onMyListings,
            modifier = Modifier.fillMaxSize(),
        )
        HousingToastHost(
            hostState = snackbars,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = UthDimens.Size.ButtonHeight + UthDimens.Spacing.Xl),
        )
    }
}
