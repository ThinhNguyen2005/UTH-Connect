package com.giathinh.uthconnect.presentation.common

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.domain.model.EventCategory

@Composable
internal fun EventCategoryPicker(
    category: EventCategory?,
    onSelect: (EventCategory?) -> Unit,
    modifier: Modifier = Modifier,
    allowAll: Boolean = false,
    enabled: Boolean = true,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val options = if (allowAll) listOf(null) + EventCategory.entries else EventCategory.entries
    Box(modifier) {
        OutlinedButton(
            onClick = { expanded = true },
            enabled = enabled,
            modifier = Modifier.heightIn(min = UthDimens.Size.MinTouchTarget),
            shape = UthDimens.Radius.MdShape,
        ) {
            Text(stringResource(R.string.schedule_category_selection, stringResource(categoryLabel(category))))
            Icon(
                Icons.Filled.KeyboardArrowDown,
                contentDescription = null,
                modifier = Modifier.padding(start = UthDimens.Spacing.Sm),
            )
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { option ->
                val isSelected = option == category
                DropdownMenuItem(
                    text = { Text(stringResource(categoryLabel(option))) },
                    leadingIcon = { if (isSelected) Icon(Icons.Filled.Check, contentDescription = null) },
                    modifier = Modifier.semantics { selected = isSelected },
                    onClick = {
                        onSelect(option)
                        expanded = false
                    },
                )
            }
        }
    }
}

private fun categoryLabel(category: EventCategory?): Int = when (category) {
    null -> R.string.schedule_category_all_label
    EventCategory.WORKSHOP -> R.string.schedule_category_workshops
    EventCategory.CULTURE_SPORTS -> R.string.schedule_category_culture
    EventCategory.CAREER -> R.string.schedule_category_career
    EventCategory.OTHER -> R.string.schedule_category_other
}
