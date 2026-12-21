package com.giathinh.uthconnect.presentation.utilities.tuition

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.component.BadgeTone
import com.giathinh.uthconnect.core.designsystem.component.UthCard
import com.giathinh.uthconnect.core.designsystem.component.UthEmptyState
import com.giathinh.uthconnect.core.designsystem.component.UthMinimalTopBar
import com.giathinh.uthconnect.core.designsystem.component.UthSectionHeader
import com.giathinh.uthconnect.core.designsystem.component.UthSegmentedListItem
import com.giathinh.uthconnect.core.designsystem.component.UthStatusBadge
import com.giathinh.uthconnect.core.designsystem.component.uthTonalButtonColors
import com.giathinh.uthconnect.core.designsystem.theme.LocalUthBottomBarPadding
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.core.designsystem.theme.UthPreview
import com.giathinh.uthconnect.core.designsystem.theme.UthTheme
import com.giathinh.uthconnect.core.designsystem.theme.tabular

@Composable
fun TuitionScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    uiState: TuitionUiState = TuitionUiState(),
) {
    val context = LocalContext.current
    val accountNumber = stringResource(R.string.tuition_account_number_value)
    val copyLabel = stringResource(R.string.tuition_copy_account)
    val copyDoneMessage = stringResource(R.string.tuition_copy_account_done)

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        containerColor = Color.Transparent,
        topBar = {
            UthMinimalTopBar(
                title = stringResource(R.string.tuition_title),
                subtitle = uiState.semester,
                onNavigateBack = onBack,
            )
        },
        modifier = modifier.fillMaxSize(),
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = UthDimens.Spacing.Xl),
        ) {
            Spacer(Modifier.height(UthDimens.Spacing.Md))

            TuitionSummaryCard(uiState = uiState)

            UthSectionHeader(title = stringResource(R.string.tuition_courses_header))

            if (uiState.courses.isEmpty()) {
                UthEmptyState(
                    title = stringResource(R.string.tuition_empty_title),
                    body = stringResource(R.string.tuition_empty_body),
                )
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xxs),
                ) {
                    uiState.courses.forEachIndexed { index, course ->
                        UthSegmentedListItem(
                            index = index,
                            count = uiState.courses.size,
                            headlineContent = {
                                Text(
                                    text = course.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            },
                            supportingContent = {
                                Text(
                                    text = stringResource(R.string.tuition_course_meta, course.code, course.credits),
                                    style = MaterialTheme.typography.bodySmall.tabular(),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            },
                            trailingContent = {
                                Text(
                                    text = course.fee,
                                    style = MaterialTheme.typography.bodyMedium.tabular(),
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            },
                        )
                    }
                }
            }

            UthSectionHeader(title = stringResource(R.string.tuition_payment_guide_header))

            UthCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = stringResource(R.string.tuition_bank_account_name),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                )
                Spacer(Modifier.height(UthDimens.Spacing.Xs))
                Text(
                    text = stringResource(R.string.tuition_bank_account_number),
                    style = MaterialTheme.typography.bodyMedium.tabular(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(UthDimens.Spacing.Xs))
                Text(
                    text = stringResource(R.string.tuition_payment_syntax),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.height(UthDimens.Spacing.Md))
                FilledTonalButton(
                    onClick = {
                        copyAccountNumber(
                            context = context,
                            label = copyLabel,
                            accountNumber = accountNumber,
                            confirmationMessage = copyDoneMessage,
                        )
                    },
                    colors = uthTonalButtonColors(),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.heightIn(min = UthDimens.Size.MinTouchTarget),
                ) {
                    Text(
                        text = stringResource(R.string.tuition_copy_account),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }

            Spacer(Modifier.height(UthDimens.Spacing.Xl + LocalUthBottomBarPadding.current))
        }
    }
}

@Composable
private fun TuitionSummaryCard(uiState: TuitionUiState) {
    UthCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.tuition_total_amount),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            UthStatusBadge(
                text = if (uiState.isPaid) {
                    stringResource(R.string.tuition_status_paid)
                } else {
                    stringResource(R.string.tuition_status_unpaid)
                },
                tone = if (uiState.isPaid) BadgeTone.Success else BadgeTone.Warning,
            )
        }

        Spacer(Modifier.height(UthDimens.Spacing.Xs))
        Text(
            text = uiState.totalAmount,
            style = MaterialTheme.typography.headlineMedium.tabular(),
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
        )

        Spacer(Modifier.height(UthDimens.Spacing.Md))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Spacer(Modifier.height(UthDimens.Spacing.Md))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Text(
                    text = stringResource(R.string.tuition_paid_amount),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(UthDimens.Spacing.Xs))
                Text(
                    text = uiState.paidAmount,
                    style = MaterialTheme.typography.titleSmall.tabular(),
                    fontWeight = FontWeight.SemiBold,
                )
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = stringResource(R.string.tuition_remaining_amount),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(UthDimens.Spacing.Xs))
                Text(
                    text = uiState.remainingAmount,
                    style = MaterialTheme.typography.titleSmall.tabular(),
                    fontWeight = FontWeight.SemiBold,
                    color = if (uiState.isPaid) {
                        UthTheme.extendedColors.onSuccessContainer
                    } else {
                        UthTheme.extendedColors.onDangerContainer
                    },
                )
            }
        }

        Spacer(Modifier.height(UthDimens.Spacing.Sm))
        Text(
            text = stringResource(R.string.tuition_credits_count, uiState.creditsCount),
            style = MaterialTheme.typography.bodySmall.tabular(),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = stringResource(R.string.tuition_due_date, uiState.dueDate),
            style = MaterialTheme.typography.bodySmall.tabular(),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private fun copyAccountNumber(
    context: Context,
    label: String,
    accountNumber: String,
    confirmationMessage: String,
) {
    val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText(label, accountNumber))
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        Toast.makeText(context, confirmationMessage, Toast.LENGTH_SHORT).show()
    }
}

@Preview(name = "TuitionScreen Light", showBackground = true)
@Composable
private fun TuitionScreenPreview() {
    UthPreview {
        TuitionScreen(onBack = {})
    }
}

@Preview(name = "TuitionScreen Dark", showBackground = true)
@Composable
private fun TuitionScreenDarkPreview() {
    UthPreview(darkTheme = true) {
        TuitionScreen(onBack = {})
    }
}
