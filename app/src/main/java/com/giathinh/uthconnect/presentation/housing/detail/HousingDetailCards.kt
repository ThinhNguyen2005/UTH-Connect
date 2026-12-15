package com.giathinh.uthconnect.presentation.housing.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.component.UthCard
import com.giathinh.uthconnect.core.designsystem.component.UthPrimaryButton
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.core.designsystem.theme.UthTheme
import com.giathinh.uthconnect.domain.model.HousingListing
import com.giathinh.uthconnect.domain.model.RoomAmenity
import com.giathinh.uthconnect.presentation.housing.formatHousingAddress
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView

/** Thẻ sinh viên đăng tin: avatar chữ cái + tên + MSSV. */
@Composable
internal fun HostCard(listing: HousingListing, modifier: Modifier = Modifier) {
    UthCard(modifier = modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.housing_detail_host_title).uppercase(),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = UthTheme.extendedColors.textSecondary,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(modifier = Modifier.height(UthDimens.Spacing.Md))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .semantics(mergeDescendants = true) { },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Md),
        ) {
            Box(modifier = Modifier.size(UthDimens.Size.AvatarLarge)) {
                InitialsAvatar(
                    name = listing.hostName,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    modifier = Modifier
                        .size(UthDimens.Size.IconInline)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                        .align(Alignment.BottomEnd),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_utilities_campuses),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(UthDimens.Size.IconBadge),
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = listing.hostName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (listing.hostStudentId.isNotBlank()) {
                    Spacer(modifier = Modifier.height(UthDimens.Spacing.Xxs))
                    Text(
                        text = stringResource(R.string.housing_detail_host_id, listing.hostStudentId),
                        style = MaterialTheme.typography.bodySmall,
                        color = UthTheme.extendedColors.textSecondary,
                    )
                }
            }
        }
    }
}

/** Avatar chữ cái đầu tên chủ tin. */
@Composable
internal fun InitialsAvatar(name: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.size(UthDimens.Size.AvatarLarge),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = initialsOf(name),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

/**
 * Lưới tiện ích phòng trọ (2 cột theo mockup) sử dụng đồng bộ toàn bộ icon vector `ic_amenity_*`.
 */
@Composable
internal fun AmenitiesCard(amenities: List<RoomAmenity>, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = UthDimens.Spacing.Lg, vertical = UthDimens.Spacing.Lg),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.housing_detail_amenities_heading),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .weight(1f)
                    .semantics { heading() },
            )
            Text(
                text = stringResource(R.string.housing_detail_amenities_sub, amenities.size),
                style = MaterialTheme.typography.labelSmall,
                color = UthTheme.extendedColors.textSecondary,
            )
        }
        Spacer(modifier = Modifier.height(UthDimens.Spacing.Md))
        Column(verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm)) {
            amenities.chunked(2).forEach { rowAmenities ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
                ) {
                    rowAmenities.forEach { amenity ->
                        AmenityTile(amenity = amenity, modifier = Modifier.weight(1f))
                    }
                    if (rowAmenities.size == 1) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
internal fun AmenityTile(amenity: RoomAmenity, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.semantics(mergeDescendants = true) { },
        shape = MaterialTheme.shapes.medium,
        color = UthTheme.extendedColors.surfaceSubtle,
    ) {
        Row(
            modifier = Modifier.padding(UthDimens.Spacing.Md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Sm),
        ) {
            Icon(
                painter = painterResource(amenity.iconRes()),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(UthDimens.Size.Icon),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(amenity.labelRes()),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
internal fun HousingSectionCard(
    title: String,
    body: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = UthDimens.Spacing.Lg, vertical = UthDimens.Spacing.Lg),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(modifier = Modifier.height(UthDimens.Spacing.Sm))
        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            lineHeight = MaterialTheme.typography.bodyMedium.lineHeight,
        )
    }
}

/** Khung vị trí tương quan: mini-map OpenStreetMap khi có tọa độ thật và nút chỉ đường. */
@Composable
internal fun MapCard(listing: HousingListing, onOpenMap: () -> Unit, modifier: Modifier = Modifier) {
    val mapPreviewDescription = stringResource(R.string.housing_detail_map_preview)
    val hasRealLocation = listing.latitude != 0.0 || listing.longitude != 0.0
    val showLiveMap = hasRealLocation && !LocalInspectionMode.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = UthDimens.Spacing.Lg, vertical = UthDimens.Spacing.Lg),
    ) {
        Text(
            text = stringResource(R.string.housing_detail_map_heading),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(modifier = Modifier.height(UthDimens.Spacing.Md))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(UthDimens.Size.MapPreviewHeight)
                .clip(MaterialTheme.shapes.medium)
                .background(
                    Brush.linearGradient(
                        listOf(
                            UthTheme.extendedColors.surfaceSubtle,
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = MAP_CONTAINER_ALPHA),
                        ),
                    ),
                )
                .semantics { contentDescription = mapPreviewDescription },
        ) {
            if (showLiveMap) {
                EmbeddedListingMiniMap(
                    latitude = listing.latitude,
                    longitude = listing.longitude,
                    addressLabel = formatHousingAddress(listing.addressLabel),
                    onOpenMap = onOpenMap,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Column(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(UthDimens.Spacing.Lg),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(UthDimens.Spacing.Xs),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Place,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(UthDimens.Size.Icon),
                    )
                    Text(
                        text = formatHousingAddress(listing.addressLabel),
                        style = MaterialTheme.typography.bodySmall,
                        color = UthTheme.extendedColors.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            UthPrimaryButton(
                // Đích chỉ đường là phòng trọ đang xem (tọa độ/địa chỉ của tin), không phải cơ sở.
                text = stringResource(R.string.housing_detail_directions),
                onClick = onOpenMap,
                leadingIcon = Icons.Filled.Place,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(UthDimens.Spacing.Sm),
            )
        }
    }
}

@Suppress("ClickableViewAccessibility")
@Composable
internal fun EmbeddedListingMiniMap(
    latitude: Double,
    longitude: Double,
    addressLabel: String,
    onOpenMap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    var mapView by remember { mutableStateOf<MapView?>(null) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapView?.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView?.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Box(modifier = modifier) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                MapView(ctx).apply {
                    setTileSource(TileSourceFactory.MAPNIK)
                    setMultiTouchControls(false)
                    zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
                    setOnTouchListener { _, _ -> true }
                    controller.setZoom(DETAIL_MAP_ZOOM)
                    controller.setCenter(GeoPoint(latitude, longitude))
                    mapView = this
                }
            },
            update = { view ->
                view.controller.setCenter(GeoPoint(latitude, longitude))
            },
            onRelease = { view ->
                if (mapView === view) mapView = null
                view.onDetach()
            },
        )
        val mapActionLabel = stringResource(R.string.housing_detail_map_preview)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .semantics { contentDescription = mapActionLabel }
                .clickable(
                    role = Role.Button,
                    onClickLabel = mapActionLabel,
                    onClick = onOpenMap,
                ),
        )
        if (addressLabel.isNotBlank()) {
            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.surface.copy(alpha = GALLERY_COUNTER_ALPHA),
                shadowElevation = UthDimens.Elevation.Card,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(UthDimens.Spacing.Sm),
            ) {
                Text(
                    text = addressLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(
                        horizontal = UthDimens.Spacing.Sm,
                        vertical = UthDimens.Spacing.Xxs,
                    ),
                )
            }
        }
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            shadowElevation = UthDimens.Elevation.Card,
            modifier = Modifier
                .align(Alignment.Center)
                .size(UthDimens.Size.Avatar),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Filled.Place,
                    contentDescription = null,
                    modifier = Modifier.size(UthDimens.Size.Icon),
                )
            }
        }
    }
}
