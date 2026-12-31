package com.giathinh.uthconnect.presentation.common.map

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.graphics.createBitmap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.giathinh.uthconnect.R
import com.giathinh.uthconnect.core.designsystem.theme.RidePrivacyCircleFill
import com.giathinh.uthconnect.core.designsystem.theme.RidePrivacyCircleStroke
import com.giathinh.uthconnect.core.designsystem.theme.RideRoute
import com.giathinh.uthconnect.core.designsystem.theme.UthDimens
import com.giathinh.uthconnect.core.designsystem.theme.UthTheme
import com.giathinh.uthconnect.domain.model.GeoPoint
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polygon
import org.osmdroid.views.overlay.Polyline
import kotlin.math.abs
import org.osmdroid.util.GeoPoint as OsmGeoPoint

private const val DEFAULT_MAP_ZOOM = 14.0
private const val PRIVACY_CIRCLE_RADIUS_METERS = 250.0
private const val CAMERA_COORD_EPSILON = 1e-6

private class RenderedMapState(
    var pins: ImmutableList<MapPin> = persistentListOf(),
    var route: ImmutableList<GeoPoint> = persistentListOf(),
    var privacyCircles: ImmutableList<GeoPoint> = persistentListOf(),
    var center: GeoPoint? = null,
    var zoom: Double? = null,
    val circleOverlays: MutableList<Polygon> = mutableListOf(),
    var routeOverlay: Polyline? = null,
    val markerOverlays: MutableList<Marker> = mutableListOf(),
)

@Composable
fun UthOsmMapCanvas(
    pins: ImmutableList<MapPin>,
    route: ImmutableList<GeoPoint>,
    privacyCircles: ImmutableList<GeoPoint>,
    center: GeoPoint,
    onPinClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    zoom: Double = DEFAULT_MAP_ZOOM,
) {
    if (LocalInspectionMode.current) {
        Box(modifier = modifier.background(UthTheme.extendedColors.surfaceSubtle))
        return
    }

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val density = LocalDensity.current
    val currentOnPinClick by rememberUpdatedState(onPinClick)

    remember(context) { UthOsmConfig.ensure(context) }

    val routeStrokePx = remember(density) { with(density) { UthDimens.RideShare.RouteStroke.toPx() } }
    val privacyStrokePx = remember(density) { with(density) { UthDimens.RideShare.PrivacyCircleStroke.toPx() } }
    val pinSizePx = remember(density) { with(density) { UthDimens.RideShare.PinSize.roundToPx() } }
    val pinSelectedSizePx = remember(density) { with(density) { UthDimens.RideShare.PinSelectedSize.roundToPx() } }
    val pinCampusSizePx = remember(density) { with(density) { UthDimens.RideShare.PinCampusSize.roundToPx() } }
    val pinMeSizePx = remember(density) { with(density) { UthDimens.RideShare.PinMeSize.roundToPx() } }

    var mapViewRef by remember { mutableStateOf<MapView?>(null) }

    DisposableEffect(lifecycleOwner, mapViewRef) {
        val mapView = mapViewRef ?: return@DisposableEffect onDispose {}
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            mapView.onResume()
        }
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val routeColor = RideRoute.toArgb()
    val privacyFillColor = RidePrivacyCircleFill.toArgb()
    val privacyStrokeColor = RidePrivacyCircleStroke.toArgb()

    AndroidView(
        modifier = modifier,
        factory = { viewContext ->
            UthOsmConfig.ensure(viewContext)
            MapView(viewContext).apply {
                setTileSource(TileSourceFactory.MAPNIK)
                setMultiTouchControls(true)
                tag = RenderedMapState()
                mapViewRef = this
            }
        },
        update = { mapView ->
            val state = (mapView.tag as? RenderedMapState) ?: RenderedMapState().also { mapView.tag = it }

            val circlesChanged = state.privacyCircles != privacyCircles
            val routeChanged = state.route != route
            val pinsChanged = state.pins != pins

            if (circlesChanged) {
                state.circleOverlays.clear()
                privacyCircles.forEach { circleCenter ->
                    state.circleOverlays.add(
                        buildPrivacyCircle(
                            center = circleCenter,
                            fillColor = privacyFillColor,
                            strokeColor = privacyStrokeColor,
                            strokeWidthPx = privacyStrokePx,
                        ),
                    )
                }
                state.privacyCircles = privacyCircles
            }

            if (routeChanged) {
                state.routeOverlay = if (route.size >= 2) {
                    buildRoutePolyline(route, routeColor, routeStrokePx)
                } else {
                    null
                }
                state.route = route
            }

            if (pinsChanged) {
                state.markerOverlays.clear()
                pins.forEach { pin ->
                    val sizePx = resolvePinSizePx(pin, pinSizePx, pinSelectedSizePx, pinCampusSizePx, pinMeSizePx)
                    state.markerOverlays.add(
                        buildPinMarker(
                            mapView = mapView,
                            pin = pin,
                            sizePx = sizePx,
                            onPinClick = { id -> currentOnPinClick(id) },
                        ),
                    )
                }
                state.pins = pins
            }

            if (circlesChanged || routeChanged || pinsChanged) {
                mapView.overlays.clear()
                mapView.overlays.addAll(state.circleOverlays)
                state.routeOverlay?.let(mapView.overlays::add)
                mapView.overlays.addAll(state.markerOverlays)
                mapView.invalidate()
            }

            if (state.zoom != zoom) {
                mapView.controller.setZoom(zoom)
                state.zoom = zoom
            }

            val lastCenter = state.center
            if (lastCenter == null || !isSamePoint(lastCenter, center)) {
                mapView.controller.setCenter(center.toOsm())
                state.center = center
            }
        },
        onRelease = { mapView ->
            mapView.onPause()
            mapView.onDetach()
            mapViewRef = null
        },
    )
}

private fun buildPrivacyCircle(
    center: GeoPoint,
    fillColor: Int,
    strokeColor: Int,
    strokeWidthPx: Float,
): Polygon = Polygon().apply {
    points = Polygon.pointsAsCircle(center.toOsm(), PRIVACY_CIRCLE_RADIUS_METERS)
    fillPaint.color = fillColor
    outlinePaint.color = strokeColor
    outlinePaint.strokeWidth = strokeWidthPx
    infoWindow = null
    setOnClickListener { _, _, _ -> false }
}

private fun buildRoutePolyline(
    route: ImmutableList<GeoPoint>,
    routeColor: Int,
    strokeWidthPx: Float,
): Polyline = Polyline().apply {
    setPoints(route.map(GeoPoint::toOsm))
    outlinePaint.color = routeColor
    outlinePaint.strokeWidth = strokeWidthPx
    infoWindow = null
    setOnClickListener { _, _, _ -> false }
}

private fun buildPinMarker(
    mapView: MapView,
    pin: MapPin,
    sizePx: Int,
    onPinClick: (String) -> Unit,
): Marker = Marker(mapView).apply {
    id = pin.id
    position = pin.point.toOsm()
    icon = scaledPinDrawable(mapView.context, pinDrawableRes(pin.kind), sizePx)
    if (pin.kind == MapPinKind.ME) {
        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
    } else {
        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
    }
    infoWindow = null
    setOnMarkerClickListener { _, _ ->
        onPinClick(pin.id)
        true
    }
}

private fun pinDrawableRes(kind: MapPinKind): Int = when (kind) {
    MapPinKind.DRIVER -> R.drawable.ic_ride_pin_driver
    MapPinKind.PASSENGER -> R.drawable.ic_ride_pin_passenger
    MapPinKind.CAMPUS -> R.drawable.ic_ride_pin_campus
    MapPinKind.ME -> R.drawable.ic_ride_pin_me
}

private fun resolvePinSizePx(
    pin: MapPin,
    defaultSizePx: Int,
    selectedSizePx: Int,
    campusSizePx: Int,
    meSizePx: Int,
): Int = when {
    pin.selected -> selectedSizePx
    pin.kind == MapPinKind.CAMPUS -> campusSizePx
    pin.kind == MapPinKind.ME -> meSizePx
    else -> defaultSizePx
}

private fun scaledPinDrawable(
    context: Context,
    drawableRes: Int,
    sizePx: Int,
): Drawable? {
    val drawable = ContextCompat.getDrawable(context, drawableRes)?.mutate() ?: return null
    val aspect = if (drawable.intrinsicWidth > 0 && drawable.intrinsicHeight > 0) {
        drawable.intrinsicHeight.toFloat() / drawable.intrinsicWidth.toFloat()
    } else {
        1f
    }
    val widthPx = sizePx.coerceAtLeast(1)
    val heightPx = (widthPx * aspect).toInt().coerceAtLeast(1)
    val bitmap = createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    drawable.setBounds(0, 0, widthPx, heightPx)
    drawable.draw(canvas)
    return BitmapDrawable(context.resources, bitmap)
}

private fun GeoPoint.toOsm(): OsmGeoPoint = OsmGeoPoint(latitude, longitude)

private fun isSamePoint(a: GeoPoint, b: GeoPoint): Boolean = abs(a.latitude - b.latitude) < CAMERA_COORD_EPSILON &&
    abs(a.longitude - b.longitude) < CAMERA_COORD_EPSILON
