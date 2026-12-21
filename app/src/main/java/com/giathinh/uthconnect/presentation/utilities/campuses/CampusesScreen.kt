package com.giathinh.uthconnect.presentation.utilities.campuses

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.component.UthCard
import com.giathinh.uthconnect.core.designsystem.component.UthMinimalTopBar
import com.giathinh.uthconnect.core.designsystem.component.UthSectionHeader
import com.giathinh.uthconnect.core.designsystem.component.UthSegmentedListItem
import com.giathinh.uthconnect.core.designsystem.component.uthTonalButtonColors
import com.giathinh.uthconnect.core.designsystem.theme.LocalUthBottomBarPadding
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.core.designsystem.theme.UthPreview
import com.giathinh.uthconnect.core.designsystem.theme.tabular

internal fun openDirections(context: Context, address: String, onUnavailable: (() -> Unit)? = null) {
    val intent = Intent(Intent.ACTION_VIEW).apply {
        data = Uri.parse("geo:0,0?q=${Uri.encode(address)}")
    }
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        if (onUnavailable != null) {
            onUnavailable()
        } else {
            Toast.makeText(
                context,
                context.getString(R.string.campuses_maps_unavailable),
                Toast.LENGTH_SHORT,
            ).show()
        }
    }
}

internal fun dialPhoneNumber(context: Context, phoneNumber: String, onUnavailable: (() -> Unit)? = null) {
    val cleanNumber = phoneNumber.replace(" ", "")
    val intent = Intent(Intent.ACTION_DIAL).apply {
        data = Uri.parse("tel:$cleanNumber")
    }
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        if (onUnavailable != null) {
            onUnavailable()
        } else {
            Toast.makeText(
                context,
                context.getString(R.string.campuses_call_unavailable),
                Toast.LENGTH_SHORT,
            ).show()
        }
    }
}

@Composable
fun CampusesScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    uiState: CampusesUiState = CampusesUiState(),
) {
    val context = LocalContext.current

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        containerColor = Color.Transparent,
        topBar = {
            UthMinimalTopBar(
                title = stringResource(R.string.campuses_title),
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
            Text(
                text = stringResource(R.string.campuses_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            UthSectionHeader(title = stringResource(R.string.campuses_list_header))

            uiState.campuses.forEach { campus ->
                CampusCard(
                    campus = campus,
                    onCall = { dialPhoneNumber(context, campus.hotline) },
                    onDirections = { openDirections(context, campus.address) },
                )
            }

            UthSectionHeader(title = stringResource(R.string.campuses_departments_header))

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xxs),
            ) {
                uiState.departments.forEachIndexed { index, dept ->
                    UthSegmentedListItem(
                        index = index,
                        count = uiState.departments.size,
                        headlineContent = {
                            Text(
                                text = dept.name,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                        },
                        supportingContent = {
                            Column(verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xxs)) {
                                Text(
                                    text = stringResource(R.string.campuses_location_format, dept.location),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = stringResource(R.string.campuses_hotline_format, dept.hotline),
                                    style = MaterialTheme.typography.bodySmall.tabular(),
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        },
                        trailingContent = {
                            OutlinedButton(
                                onClick = { dialPhoneNumber(context, dept.hotline) },
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier.heightIn(min = UthDimens.Size.MinTouchTarget),
                            ) {
                                Text(stringResource(R.string.campuses_call_action))
                            }
                        },
                    )
                }
            }

            Spacer(Modifier.height(UthDimens.Spacing.Xl + LocalUthBottomBarPadding.current))
        }
    }
}

@Composable
private fun CampusCard(
    campus: CampusInfo,
    onCall: () -> Unit,
    onDirections: () -> Unit,
) {
    UthCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = UthDimens.Spacing.Md),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Filled.Place,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(UthDimens.Size.Icon),
            )
            Spacer(Modifier.width(UthDimens.Spacing.Sm))
            Text(
                text = campus.name,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
        }

        Spacer(Modifier.height(UthDimens.Spacing.Sm))
        Text(
            text = campus.address,
            style = MaterialTheme.typography.bodyMedium,
        )

        Spacer(Modifier.height(UthDimens.Spacing.Xs))
        Text(
            text = campus.note,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Spacer(Modifier.height(UthDimens.Spacing.Md))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
        ) {
            FilledTonalButton(
                onClick = onCall,
                shape = MaterialTheme.shapes.small,
                colors = uthTonalButtonColors(),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = UthDimens.Size.MinTouchTarget),
                contentPadding = ButtonDefaults.ButtonWithIconContentPadding,
            ) {
                Icon(
                    imageVector = Icons.Filled.Phone,
                    contentDescription = null,
                    modifier = Modifier.size(UthDimens.Size.IconCompact),
                )
                Spacer(Modifier.width(UthDimens.Spacing.Xs))
                Text(
                    text = campus.hotline,
                    style = MaterialTheme.typography.labelLarge.tabular(),
                )
            }

            OutlinedButton(
                onClick = onDirections,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = UthDimens.Size.MinTouchTarget)
                    .testTag("campus_directions_button"),
                contentPadding = ButtonDefaults.ButtonWithIconContentPadding,
            ) {
                Icon(
                    imageVector = Icons.Filled.Place,
                    contentDescription = null,
                    modifier = Modifier.size(UthDimens.Size.IconCompact),
                )
                Spacer(Modifier.width(UthDimens.Spacing.Xs))
                Text(
                    text = stringResource(R.string.campuses_directions_action),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

@Preview(name = "CampusesScreen Light", showBackground = true)
@Composable
private fun CampusesScreenPreview() {
    UthPreview {
        CampusesScreen(onBack = {})
    }
}

@Preview(name = "CampusesScreen Dark", showBackground = true)
@Composable
private fun CampusesScreenDarkPreview() {
    UthPreview(darkTheme = true) {
        CampusesScreen(onBack = {})
    }
}
