package com.giathinh.uthconnect.presentation.books

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import com.giathinh.uthconnect.core.designsystem.component.UthCard
import com.giathinh.uthconnect.core.designsystem.component.UthSkeletonBlock
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens

internal const val BOOK_CARD_TAG = "books_grid_card"
internal const val BOOKS_TITLE_LINES = 2
private const val BOOKS_SKELETON_PRICE_FRACTION = 0.65f

@Composable
internal fun BookSkeletonCard(progress: androidx.compose.runtime.State<Float>?) {
    val priceHeight = with(LocalDensity.current) { MaterialTheme.typography.titleSmall.lineHeight.toDp() }
    val titleHeight = with(LocalDensity.current) {
        MaterialTheme.typography.bodySmall.lineHeight.toDp() * BOOKS_TITLE_LINES
    }
    BookCardFrame(
        media = { UthSkeletonBlock(progress, Modifier.fillMaxSize()) },
        price = {
            UthSkeletonBlock(progress, Modifier.fillMaxWidth(BOOKS_SKELETON_PRICE_FRACTION).height(priceHeight))
        },
        title = { UthSkeletonBlock(progress, Modifier.fillMaxWidth().height(titleHeight)) },
    ) {
        UthSkeletonBlock(progress, Modifier.fillMaxWidth(BOOKS_SKELETON_PRICE_FRACTION).height(priceHeight))
    }
}

@Composable
internal fun BookCardFrame(
    media: @Composable () -> Unit,
    price: @Composable () -> Unit,
    title: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    onOpen: (() -> Unit)? = null,
    details: @Composable () -> Unit,
) {
    UthCard(onClick = onOpen, modifier = modifier.fillMaxWidth().testTag(BOOK_CARD_TAG), contentPadding = false) {
        Box(Modifier.fillMaxWidth().aspectRatio(UthDimens.Layout.HousingGalleryAspectRatio)) { media() }
        Column(
            modifier = Modifier.padding(UthDimens.Spacing.Sm),
            verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs),
        ) {
            price()
            title()
            details()
        }
    }
}
