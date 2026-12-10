package com.giathinh.uthconnect.presentation.lostfound

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import com.giathinh.uthconnect.BuildConfig
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.component.BadgeTone
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.domain.model.ItemCategory
import com.giathinh.uthconnect.domain.model.ListingKind
import com.giathinh.uthconnect.domain.model.LostFoundListing
import java.net.URL

private val WHITESPACE_REGEX = Regex("\\s+")

@StringRes
internal fun ItemCategory.labelRes(): Int = when (this) {
    ItemCategory.ALL -> R.string.lostfound_filter_all
    ItemCategory.STUDENT_CARD -> R.string.lostfound_filter_student_card
    ItemCategory.ELECTRONICS -> R.string.lostfound_filter_electronics
    ItemCategory.WALLET_PAPERS -> R.string.lostfound_filter_wallet_papers
    ItemCategory.PERSONAL_ITEMS -> R.string.lostfound_filter_personal_items
    ItemCategory.OTHER -> R.string.lostfound_filter_other
}

@Immutable
internal data class ListingBadgeSpec(
    @StringRes val labelRes: Int,
    @StringRes val resolvedLabelRes: Int,
    val tone: BadgeTone,
    val icon: ImageVector,
)

internal fun ListingKind.statusBadgeSpec(): ListingBadgeSpec = when (this) {
    ListingKind.LOST -> ListingBadgeSpec(
        labelRes = R.string.lostfound_badge_lost,
        resolvedLabelRes = R.string.lostfound_status_resolved_lost,
        tone = BadgeTone.Danger,
        icon = Icons.Filled.Warning,
    )

    ListingKind.FOUND -> ListingBadgeSpec(
        labelRes = R.string.lostfound_badge_found,
        resolvedLabelRes = R.string.lostfound_status_resolved_found,
        tone = BadgeTone.Info,
        icon = Icons.Filled.Info,
    )
}

internal fun String?.isTrustedLostFoundImageUrl(): Boolean {
    if (this.isNullOrBlank()) return false
    val supabasePrefix = "${BuildConfig.SUPABASE_URL}/storage/v1/object/public/lost-found/"
    return startsWith(supabasePrefix) || runCatching { URL(this) }.getOrNull()?.let {
        it.protocol == "https" && it.host == "images.unsplash.com"
    } == true
}

internal fun lostFoundInitialsOf(name: String): String {
    val parts = name.trim().split(WHITESPACE_REGEX).filter { it.isNotEmpty() }
    return when {
        parts.isEmpty() -> "?"
        parts.size == 1 -> parts.first().takeCodePoints(2).uppercase()
        else -> (parts.first().takeCodePoints(1) + parts.last().takeCodePoints(1)).uppercase()
    }
}

private fun String.takeCodePoints(count: Int): String {
    var index = 0
    var taken = 0
    while (index < length && taken < count) {
        index += Character.charCount(Character.codePointAt(this, index))
        taken++
    }
    return substring(0, index)
}

internal fun copyTextToClipboard(context: Context, label: String, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
}

@Composable
internal fun DeleteLostFoundDialog(
    listing: LostFoundListing,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = modifier,
        title = {
            Text(
                text = stringResource(R.string.lostfound_delete_dialog_title),
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs)) {
                Text(
                    text = listing.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = stringResource(R.string.lostfound_delete_dialog_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                colors = ButtonDefaults.textButtonColors(
                    contentColor = MaterialTheme.colorScheme.error,
                ),
            ) {
                Text(stringResource(R.string.lostfound_action_delete))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.lostfound_btn_cancel))
            }
        },
    )
}
