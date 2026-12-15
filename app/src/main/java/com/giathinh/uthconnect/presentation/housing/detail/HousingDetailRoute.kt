package com.giathinh.uthconnect.presentation.housing.detail

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.domain.model.ServerErrorCode
import com.giathinh.uthconnect.presentation.housing.HousingToastTone
import com.giathinh.uthconnect.presentation.housing.showHousingToast
import org.osmdroid.config.Configuration
import java.io.File
import java.text.NumberFormat
import java.util.Locale

@Composable
fun HousingDetailRoute(
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    onEditListing: (String) -> Unit = {},
    viewModel: HousingDetailViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbars = remember { SnackbarHostState() }

    remember(context) {
        Configuration.getInstance().apply {
            load(context, context.getSharedPreferences("osmdroid", Context.MODE_PRIVATE))
            userAgentValue = context.packageName
            osmdroidBasePath = File(context.cacheDir, "osmdroid")
            osmdroidTileCache = File(context.cacheDir, "osmdroid/tiles")
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.onAction(HousingDetailAction.Refresh) }

    LaunchedEffect(viewModel, context) {
        viewModel.events.collect { event ->
            when (event) {
                is HousingDetailEvent.CallPhone -> {
                    val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${event.phoneNumber}"))
                    openExternal(context, intent, snackbars)
                }

                is HousingDetailEvent.OpenZalo -> {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(event.url))
                    openExternal(context, intent, snackbars)
                }

                HousingDetailEvent.InvalidZaloLink -> {
                    snackbars.showHousingToast(
                        context.getString(R.string.housing_detail_zalo_invalid),
                        tone = HousingToastTone.ERROR,
                    )
                }

                is HousingDetailEvent.OpenMap -> {
                    // Có tọa độ thật thì dẫn đường theo tọa độ; tin chưa gắn vị trí (0,0)
                    // thì tìm theo địa chỉ — không mở bản đồ ở điểm placeholder ngoài khơi.
                    val destination = if (event.latitude != 0.0 || event.longitude != 0.0) {
                        "${event.latitude},${event.longitude}"
                    } else {
                        event.addressLabel
                    }
                    val url = "https://www.google.com/maps/dir/?api=1&destination=" +
                        Uri.encode(destination)
                    openExternal(context, Intent(Intent.ACTION_VIEW, Uri.parse(url)), snackbars)
                }

                is HousingDetailEvent.ShareListing -> {
                    val formattedRent = NumberFormat
                        .getIntegerInstance(Locale.forLanguageTag("vi-VN"))
                        .format(event.monthlyRentVnd)
                    val shareText = context.getString(
                        R.string.housing_detail_share_body,
                        event.title,
                        formattedRent,
                        event.addressLabel,
                    )
                    val sendIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, shareText)
                    }
                    val chooser = Intent.createChooser(sendIntent, context.getString(R.string.housing_detail_share))
                    openExternal(context, chooser, snackbars)
                }

                is HousingDetailEvent.CopyAddress -> {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    clipboard?.setPrimaryClip(ClipData.newPlainText("address", event.addressLabel))
                    snackbars.showHousingToast(
                        context.getString(R.string.housing_detail_address_copied),
                        tone = HousingToastTone.SUCCESS,
                    )
                }

                HousingDetailEvent.MarkFulfilledSuccess -> {
                    snackbars.showHousingToast(
                        context.getString(R.string.housing_detail_fulfilled_success),
                        tone = HousingToastTone.SUCCESS,
                    )
                }

                HousingDetailEvent.Deleted -> onNavigateBack()

                HousingDetailEvent.ActionFailed -> {
                    snackbars.showHousingToast(
                        context.getString(R.string.housing_load_error_title),
                        tone = HousingToastTone.ERROR,
                    )
                }

                HousingDetailEvent.ReportAccepted -> {
                    snackbars.showHousingToast(
                        context.getString(R.string.housing_report_accepted),
                        tone = HousingToastTone.SUCCESS,
                    )
                }

                is HousingDetailEvent.ReportRejected -> {
                    val messageRes = when (event.errorCode) {
                        ServerErrorCode.HousingReportSelf -> R.string.common_error_housing_report_self
                        ServerErrorCode.StudentNotVerified -> R.string.common_error_student_not_verified
                        ServerErrorCode.AuthRequired -> R.string.common_error_auth_required
                        ServerErrorCode.Network -> R.string.common_error_network
                        else -> R.string.housing_report_rejected
                    }
                    snackbars.showHousingToast(context.getString(messageRes), tone = HousingToastTone.ERROR)
                }
            }
        }
    }

    HousingDetailScreen(
        uiState = uiState,
        onAction = viewModel::onAction,
        onNavigateBack = onNavigateBack,
        onEditListing = { uiState.listing?.id?.let(onEditListing) },
        snackbarHostState = snackbars,
        modifier = modifier,
    )
}

/** Máy không có app xử lý intent thì báo snackbar thay vì để ngoại lệ làm sập màn hình. */
private suspend fun openExternal(context: Context, intent: Intent, snackbars: SnackbarHostState) {
    try {
        context.startActivity(intent)
    } catch (ignored: ActivityNotFoundException) {
        snackbars.showHousingToast(
            context.getString(R.string.housing_no_app_to_open),
            tone = HousingToastTone.ERROR,
        )
    }
}
