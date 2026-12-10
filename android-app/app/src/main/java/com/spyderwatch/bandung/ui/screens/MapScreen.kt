package com.spyderwatch.bandung.ui.screens

import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.drawable.BitmapDrawable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.spyderwatch.bandung.data.model.CameraAvailability
import com.spyderwatch.bandung.data.model.CctvCamera
import com.spyderwatch.bandung.data.network.UrlNormalizer
import com.spyderwatch.bandung.ui.SpyderWatchUiState
import com.spyderwatch.bandung.ui.SpyderWatchViewModel
import com.spyderwatch.bandung.ui.theme.SpiderColors
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker

@Composable
fun MapScreen(
    state: SpyderWatchUiState,
    viewModel: SpyderWatchViewModel,
    onOpenMonitor: (CctvCamera) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var selectedPin by remember { mutableStateOf(state.activeCamera) }
    var mapViewRef by remember { mutableStateOf<MapView?>(null) }

    val pinDrawables = remember(context) {
        mapOf(
            "fav" to createCircularPinDrawable(context, AndroidColor.rgb(245, 158, 11)),
            "online" to createCircularPinDrawable(context, AndroidColor.rgb(16, 185, 129)),
            "ready" to createCircularPinDrawable(context, AndroidColor.rgb(56, 189, 248)),
            "unavailable" to createCircularPinDrawable(context, AndroidColor.rgb(225, 29, 72))
        )
    }

    DisposableEffect(Unit) {
        onDispose {
            mapViewRef?.onDetach()
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                MapView(ctx).apply {
                    setTileSource(TileSourceFactory.MAPNIK)
                    setMultiTouchControls(true)
                    controller.setZoom(13.2)
                    val startLat = state.activeCamera?.lat ?: UrlNormalizer.DEFAULT_BANDUNG_LAT
                    val startLng = state.activeCamera?.lng ?: UrlNormalizer.DEFAULT_BANDUNG_LNG
                    controller.setCenter(GeoPoint(startLat, startLng))
                    mapViewRef = this
                }
            },
            update = { mapView ->
                mapView.overlays.clear()
                for (cam in state.filteredCameras) {
                    val marker = Marker(mapView).apply {
                        position = GeoPoint(cam.lat, cam.lng)
                        title = cam.name
                        snippet = "${cam.vendor} · ${cam.dinas}"
                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                        icon = when {
                            cam.uuid in state.favoriteUuids -> pinDrawables["fav"]
                            cam.status == CameraAvailability.ONLINE -> pinDrawables["online"]
                            cam.status == CameraAvailability.UNAVAILABLE -> pinDrawables["unavailable"]
                            else -> pinDrawables["ready"]
                        }
                        setOnMarkerClickListener { _, _ ->
                            selectedPin = cam
                            mapView.controller.animateTo(GeoPoint(cam.lat, cam.lng))
                            true
                        }
                    }
                    mapView.overlays.add(marker)
                }
                mapView.invalidate()
            }
        )

        // Top-left Legend Pill
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(12.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xE6060913))
                .border(1.5.dp, SpiderColors.InkBlack, RoundedCornerShape(8.dp))
                .padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "PETA ${state.filteredCameras.size} CCTV BANDUNG",
                color = Color.White,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.ExtraBold
            )
        }

        // Recenter to Bandung FAB
        FloatingActionButton(
            onClick = {
                mapViewRef?.controller?.animateTo(
                    GeoPoint(UrlNormalizer.DEFAULT_BANDUNG_LAT, UrlNormalizer.DEFAULT_BANDUNG_LNG)
                )
                mapViewRef?.controller?.setZoom(13.0)
            },
            containerColor = SpiderColors.CardNavy,
            contentColor = SpiderColors.ElectricBlue,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(12.dp)
                .size(44.dp)
        ) {
            Icon(Icons.Filled.MyLocation, contentDescription = "Pusat Bandung")
        }

        // Selected Camera Bottom Card
        selectedPin?.let { cam ->
            val isFav = cam.uuid in state.favoriteUuids
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(12.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(SpiderColors.SurfaceNavy)
                    .border(2.dp, SpiderColors.InkBlack, RoundedCornerShape(12.dp))
                    .padding(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "#${cam.id.toString().padStart(3, '0')} · ${cam.vendor} · ${cam.dinas}",
                            color = SpiderColors.ElectricBlue,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = cam.name,
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "%.5f, %.5f".format(cam.lat, cam.lng),
                            color = SpiderColors.TextSecondary,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }

                    IconButton(onClick = { viewModel.toggleFavorite(cam) }) {
                        Icon(
                            if (isFav) Icons.Filled.Star else Icons.Outlined.StarBorder,
                            contentDescription = "Favorit",
                            tint = if (isFav) SpiderColors.ComicAmber else SpiderColors.TextSecondary
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))

                Button(
                    onClick = { onOpenMonitor(cam) },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = SpiderColors.SpiderCrimson),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = Color.White)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "TONTON LIVE & ANALISA AI ON-DEVICE",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
        }
    }
}

private fun createCircularPinDrawable(context: android.content.Context, fillColor: Int): BitmapDrawable {
    val size = 34
    val bmp = android.graphics.Bitmap.createBitmap(size, size, android.graphics.Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    val cx = size / 2f
    val cy = size / 2f

    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.BLACK
        style = Paint.Style.FILL
    }
    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = fillColor
        style = Paint.Style.FILL
    }
    val innerDot = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.WHITE
        style = Paint.Style.FILL
    }

    canvas.drawCircle(cx, cy, 14f, borderPaint)
    canvas.drawCircle(cx, cy, 11f, fillPaint)
    canvas.drawCircle(cx, cy, 4f, innerDot)
    return BitmapDrawable(context.resources, bmp)
}
