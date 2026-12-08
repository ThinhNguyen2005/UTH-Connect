package com.giathinh.uthconnect.core.designsystem.component

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens

@Composable
fun UthBrandMark(modifier: Modifier = Modifier, showBackground: Boolean = true) {
    val background = if (showBackground) colorResource(R.color.uth_brand_logo_background) else Color.Transparent
    Image(
        painter = painterResource(R.drawable.ic_uth_connect_logo),
        contentDescription = null,
        modifier = modifier
            .size(UthDimens.Size.Avatar)
            .background(background, MaterialTheme.shapes.small)
            .padding(UthDimens.Spacing.Sm),
    )
}
