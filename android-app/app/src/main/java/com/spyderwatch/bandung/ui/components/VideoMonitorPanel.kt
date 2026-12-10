package com.spyderwatch.bandung.ui.components

import android.graphics.Paint
import android.graphics.Typeface
import android.view.TextureView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.spyderwatch.bandung.data.model.CameraAvailability
import com.spyderwatch.bandung.data.model.CongestionStatus
import com.spyderwatch.bandung.data.model.RecordMode
import com.spyderwatch.bandung.data.model.VehicleClass
import com.spyderwatch.bandung.player.CctvPlayerManager
import com.spyderwatch.bandung.ui.SpyderWatchUiState
import com.spyderwatch.bandung.ui.SpyderWatchViewModel
import com.spyderwatch.bandung.ui.theme.SpiderColors
import kotlinx.coroutines.delay

@Composable
fun VideoMonitorPanel(
    state: SpyderWatchUiState,
    viewModel: SpyderWatchViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var textureViewRef by remember { mutableStateOf<TextureView?>(null) }
    var showLineSlider by remember { mutableStateOf(false) }

    val playerManager = remember {
        CctvPlayerManager(
            context = context,
            onBufferingChanged = { viewModel.onBufferingChanged(it) },
            onStreamPlaying = { cam, _ -> viewModel.onStreamPlaying(cam) },
            onStreamUnavailable = { cam, reason -> viewModel.onStreamUnavailable(cam, reason) }
        )
    }

    DisposableEffect(Unit) {
        onDispose {
            playerManager.release()
        }
    }

    LaunchedEffect(state.activeCamera?.uuid) {
        val cam = state.activeCamera ?: return@LaunchedEffect
        playerManager.playCamera(cam)
    }

    LaunchedEffect(state.isMuted) {
        playerManager.setMuted(state.isMuted)
    }

    // 0-Delay Local Frame Sampler: grabs frames from TextureView for ONNX AI + MP4 Recorder
    LaunchedEffect(state.activeCamera?.uuid, state.isAiEnabled, state.isRecording, state.streamError) {
        while (true) {
            val intervalMs = if (state.isRecording) 66L else 110L
            delay(intervalMs)
            val tv = textureViewRef ?: continue
            if ((state.isAiEnabled || state.isRecording) &&
                state.streamError == null &&
                !state.isBuffering &&
                tv.isAvailable &&
                tv.width > 0 &&
                tv.height > 0
            ) {
                val bmp = runCatching { tv.getBitmap(640, 360) }.getOrNull()
                if (bmp != null) {
                    viewModel.onVideoFrameCaptured(bmp)
                }
            }
        }
    }

    val cam = state.activeCamera
    val isFav = cam != null && cam.uuid in state.favoriteUuids

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(SpiderColors.SurfaceNavy)
            .border(2.dp, SpiderColors.InkBlack, RoundedCornerShape(10.dp))
    ) {
        // Header bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(SpiderColors.CardNavy)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .background(SpiderColors.SpiderCrimson, RoundedCornerShape(4.dp))
                        .border(1.5.dp, SpiderColors.InkBlack, RoundedCornerShape(4.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "#${(cam?.id ?: 0).toString().padStart(3, '0')}",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = cam?.name ?: "MEMUAT KAMERA...",
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(Modifier.width(6.dp))

            val statusBg = when (cam?.status) {
                CameraAvailability.ONLINE -> SpiderColors.EmeraldGreen
                CameraAvailability.UNAVAILABLE -> SpiderColors.SpiderCrimson
                else -> SpiderColors.ElectricBlue
            }
            Box(
                modifier = Modifier
                    .background(statusBg, RoundedCornerShape(4.dp))
                    .border(1.dp, SpiderColors.InkBlack, RoundedCornerShape(4.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = cam?.status?.label ?: "SIAP",
                    color = if (cam?.status == CameraAvailability.UNAVAILABLE) Color.White else SpiderColors.BgDeep,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }

        // 16:9 Live Video Viewport + 0-Delay Canvas Overlay
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .background(Color.Black)
        ) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    TextureView(ctx).also { tv ->
                        textureViewRef = tv
                        playerManager.player.setVideoTextureView(tv)
                    }
                },
                update = { tv ->
                    textureViewRef = tv
                    playerManager.player.setVideoTextureView(tv)
                }
            )

            // 0-Delay Local Canvas Overlay (Boxes + Virtual Counting Line)
            if (state.showBoundingBoxes && state.streamError == null) {
                DetectionOverlayCanvas(
                    state = state,
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Top-right Congestion & FPS Badge
            val analysis = state.analysis
            val badgeBg = when (analysis.status) {
                CongestionStatus.KOSONG -> SpiderColors.EmeraldGreen
                CongestionStatus.NORMAL -> SpiderColors.ComicAmber
                CongestionStatus.MACET -> SpiderColors.SpiderCrimson
            }
            Column(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp),
                horizontalAlignment = Alignment.End
            ) {
                Box(
                    modifier = Modifier
                        .background(badgeBg, RoundedCornerShape(6.dp))
                        .border(1.5.dp, SpiderColors.InkBlack, RoundedCornerShape(6.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "${analysis.status.label.uppercase()} (${analysis.totalVehicles})",
                        color = if (analysis.status == CongestionStatus.MACET) Color.White else SpiderColors.BgDeep,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
                if (state.isAiEnabled && analysis.inferenceMs > 0) {
                    Spacer(Modifier.height(4.dp))
                    Box(
                        modifier = Modifier
                            .background(Color(0xCC060913), RoundedCornerShape(4.dp))
                            .border(1.dp, SpiderColors.BorderSlate, RoundedCornerShape(4.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "ON-DEVICE ${analysis.inferenceMs}ms · %.1f FPS".format(analysis.fps),
                            color = SpiderColors.ElectricBlue,
                            fontSize = 9.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // Active Recording Indicator (Top-Left)
            if (state.isRecording) {
                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                        .background(Color(0xDD881337), RoundedCornerShape(6.dp))
                        .border(1.5.dp, SpiderColors.SpiderCrimson, RoundedCornerShape(6.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(Color.Red)
                    )
                    Spacer(Modifier.width(6.dp))
                    val m = (state.recordingDurationSec / 60).toString().padStart(2, '0')
                    val s = (state.recordingDurationSec % 60).toString().padStart(2, '0')
                    Text(
                        text = "REC ${state.recordMode.label.uppercase()} $m:$s",
                        color = Color.White,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Directional Flow HUD (Bottom-Left)
            if (state.isCountingLineEnabled && state.showBoundingBoxes && state.streamError == null) {
                val lineStats = state.analysis.countingLine
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(8.dp)
                        .background(Color(0xDD060913), RoundedCornerShape(6.dp))
                        .border(1.dp, SpiderColors.ComicAmber, RoundedCornerShape(6.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "ARUS: ${lineStats.totalCrossed}",
                        color = Color.White,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "A:${lineStats.dirACount}",
                        color = SpiderColors.EmeraldGreen,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "B:${lineStats.dirBCount}",
                        color = SpiderColors.ElectricBlue,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Buffering Overlay
            if (state.isBuffering && state.streamError == null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xB8060913)),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(
                            color = SpiderColors.ElectricBlue,
                            strokeWidth = 3.dp,
                            modifier = Modifier.size(32.dp)
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "Menghubungkan langsung ke Pelindung Bandung...",
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // Genuine Stream Unavailable Overlay (ONLY when live connection actually fails)
            if (state.streamError != null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xEA060913))
                        .padding(16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Filled.VideocamOff,
                            contentDescription = "Tidak Tersedia",
                            tint = SpiderColors.SpiderCrimson,
                            modifier = Modifier.size(34.dp)
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "LAYANAN STREAM TIDAK TERSEDIA",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = state.streamError,
                            color = SpiderColors.TextSecondary,
                            fontSize = 10.sp,
                            maxLines = 2
                        )
                        Spacer(Modifier.height(10.dp))
                        Button(
                            onClick = { playerManager.retry() },
                            colors = ButtonDefaults.buttonColors(containerColor = SpiderColors.ComicAmber),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = null, tint = SpiderColors.BgDeep, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Coba Hubungkan Ulang", color = SpiderColors.BgDeep, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Line Position Interactive Slider (expandable)
        if (showLineSlider) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SpiderColors.CardNavy)
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Garis ${(state.countingLineY * 100).toInt()}%",
                    color = SpiderColors.ComicAmber,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
                Slider(
                    value = state.countingLineY,
                    onValueChange = { viewModel.updateCountingLineY(it) },
                    valueRange = 0.25f..0.80f,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 8.dp),
                    colors = SliderDefaults.colors(
                        thumbColor = SpiderColors.ComicAmber,
                        activeTrackColor = SpiderColors.ComicAmber
                    )
                )
                IconButton(onClick = { viewModel.resetCountingLine() }, modifier = Modifier.size(32.dp)) {
                    Icon(
                        imageVector = Icons.Filled.RestartAlt,
                        contentDescription = "Reset Hitungan",
                        tint = SpiderColors.SpiderCrimson
                    )
                }
            }
        }

        // Tactical Action Control Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(SpiderColors.SurfaceNavy)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                ControlPill(
                    label = "AI",
                    active = state.isAiEnabled,
                    activeBg = SpiderColors.EmeraldGreen,
                    onClick = { viewModel.toggleAiEnabled() }
                ) {
                    Icon(Icons.Filled.Memory, contentDescription = "Toggle AI", modifier = Modifier.size(14.dp))
                }

                ControlPill(
                    label = "Box",
                    active = state.showBoundingBoxes,
                    activeBg = SpiderColors.ElectricBlue,
                    onClick = { viewModel.toggleBoundingBoxes() }
                ) {
                    Icon(
                        if (state.showBoundingBoxes) Icons.Filled.Visibility else Icons.Filled.VisibilityOff,
                        contentDescription = "Kotak AI",
                        modifier = Modifier.size(14.dp)
                    )
                }

                ControlPill(
                    label = "Garis",
                    active = state.isCountingLineEnabled,
                    activeBg = SpiderColors.ComicAmber,
                    onClick = {
                        if (!state.isCountingLineEnabled) {
                            viewModel.toggleCountingLine()
                            showLineSlider = true
                        } else {
                            showLineSlider = !showLineSlider
                        }
                    }
                ) {
                    Icon(Icons.Filled.Tune, contentDescription = "Garis Hitung", modifier = Modifier.size(14.dp))
                }

                // Record MP4 button
                ControlPill(
                    label = if (state.isRecording) "Stop" else "Rec",
                    active = state.isRecording,
                    activeBg = SpiderColors.SpiderCrimson,
                    activeTextColor = Color.White,
                    onClick = {
                        if (state.isRecording) viewModel.stopRecording() else viewModel.startRecording()
                    }
                ) {
                    Icon(
                        if (state.isRecording) Icons.Filled.Stop else Icons.Filled.FiberManualRecord,
                        contentDescription = "Rekam MP4",
                        modifier = Modifier.size(14.dp)
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                // Toggle Record Mode (Murni / AI HUD)
                Text(
                    text = state.recordMode.label,
                    color = SpiderColors.TextSecondary,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(SpiderColors.CardNavy)
                        .clickable {
                            viewModel.setRecordMode(
                                if (state.recordMode == RecordMode.AI_HUD) RecordMode.CLEAN else RecordMode.AI_HUD
                            )
                        }
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                )

                IconButton(onClick = { viewModel.toggleMuted() }, modifier = Modifier.size(32.dp)) {
                    Icon(
                        if (state.isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = "Audio",
                        tint = SpiderColors.TextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }

                if (cam != null) {
                    IconButton(onClick = { viewModel.toggleFavorite(cam) }, modifier = Modifier.size(32.dp)) {
                        Icon(
                            if (isFav) Icons.Filled.Star else Icons.Outlined.StarBorder,
                            contentDescription = "Favorit",
                            tint = if (isFav) SpiderColors.ComicAmber else SpiderColors.TextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                IconButton(onClick = { playerManager.retry() }, modifier = Modifier.size(32.dp)) {
                    Icon(
                        Icons.Filled.Refresh,
                        contentDescription = "Muat Ulang",
                        tint = SpiderColors.ElectricBlue,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        // Compact 4-Class Breakdown Bar
        val bd = state.analysis.breakdown
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(SpiderColors.BgDeep)
                .padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            VehicleStatMini("Mobil", bd[VehicleClass.CAR] ?: 0, SpiderColors.ElectricBlue)
            VehicleStatMini("Motor", bd[VehicleClass.MOTORCYCLE] ?: 0, SpiderColors.ComicAmber)
            VehicleStatMini("Bus", bd[VehicleClass.BUS] ?: 0, SpiderColors.EmeraldGreen)
            VehicleStatMini("Truk", bd[VehicleClass.TRUCK] ?: 0, SpiderColors.SpiderCrimson)
            Text(
                text = state.aiProviderLabel,
                color = SpiderColors.TextSecondary,
                fontSize = 9.sp,
                fontFamily = FontFamily.Monospace
            )
        }
    }
}

@Composable
private fun ControlPill(
    label: String,
    active: Boolean,
    activeBg: Color,
    activeTextColor: Color = SpiderColors.BgDeep,
    onClick: () -> Unit,
    icon: @Composable () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (active) activeBg else SpiderColors.CardNavy)
            .border(1.dp, if (active) SpiderColors.InkBlack else SpiderColors.BorderSlate, RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        val contentColor = if (active) activeTextColor else SpiderColors.TextSecondary
        androidx.compose.runtime.CompositionLocalProvider(
            androidx.compose.material3.LocalContentColor provides contentColor
        ) {
            icon()
            Text(
                text = label,
                color = contentColor,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun VehicleStatMini(label: String, count: Int, accent: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(accent)
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = "$label: $count",
            color = SpiderColors.TextPrimary,
            fontSize = 10.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun DetectionOverlayCanvas(
    state: SpyderWatchUiState,
    modifier: Modifier = Modifier
) {
    val labelTextPaint = remember {
        Paint().apply {
            color = android.graphics.Color.BLACK
            textSize = 26f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            isAntiAlias = true
        }
    }
    val lineTextPaint = remember {
        Paint().apply {
            color = android.graphics.Color.rgb(251, 191, 36)
            textSize = 24f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            isAntiAlias = true
        }
    }

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        // 1. Virtual Counting Line
        if (state.isCountingLineEnabled) {
            val ly = state.countingLineY * h
            drawLine(
                color = SpiderColors.ComicAmber,
                start = Offset(0f, ly),
                end = Offset(w, ly),
                strokeWidth = 4f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(16f, 10f), 0f)
            )
            drawContext.canvas.nativeCanvas.drawText("▲ ARAH B (KELUAR)", 14f, (ly - 10f).coerceAtLeast(24f), lineTextPaint)
            drawContext.canvas.nativeCanvas.drawText("▼ ARAH A (MASUK)", 14f, (ly + 26f).coerceAtMost(h - 10f), lineTextPaint)
        }

        // 2. Tracked Bounding Boxes (0-Delay direct canvas draw)
        for (det in state.analysis.detections) {
            val left = det.x1 * w
            val top = det.y1 * h
            val boxW = (det.x2 - det.x1) * w
            val boxH = (det.y2 - det.y1) * h

            val color = when {
                det.isCrossed -> SpiderColors.EmeraldGreen
                det.vehicleClass == VehicleClass.MOTORCYCLE -> SpiderColors.ComicAmber
                det.vehicleClass == VehicleClass.CAR -> SpiderColors.ElectricBlue
                det.vehicleClass == VehicleClass.BUS -> Color(0xFF34D399)
                else -> SpiderColors.SpiderCrimson
            }

            drawRect(
                color = color.copy(alpha = 0.16f),
                topLeft = Offset(left, top),
                size = Size(boxW, boxH)
            )
            drawRect(
                color = color,
                topLeft = Offset(left, top),
                size = Size(boxW, boxH),
                style = Stroke(width = 4f)
            )

            // Centroid marker
            drawCircle(
                color = Color.Red,
                radius = 5f,
                center = Offset(det.centerX * w, det.centerY * h)
            )

            val label = buildString {
                append(det.vehicleClass.labelId)
                append(" ")
                append("%.2f".format(det.confidence))
                det.trackId?.let { append(" #$it") }
                if (det.isCrossed) append(" ✓")
            }
            val textW = labelTextPaint.measureText(label)
            val pillTop = (top - 30f).coerceAtLeast(0f)
            drawRect(
                color = color,
                topLeft = Offset(left, pillTop),
                size = Size(textW + 14f, 30f)
            )
            drawContext.canvas.nativeCanvas.drawText(label, left + 7f, pillTop + 22f, labelTextPaint)
        }
    }
}
