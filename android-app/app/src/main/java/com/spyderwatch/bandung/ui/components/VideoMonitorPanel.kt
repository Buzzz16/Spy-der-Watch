package com.spyderwatch.bandung.ui.components

import android.graphics.Paint
import android.graphics.Typeface
import android.view.TextureView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.LayersClear
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.TwoWheeler
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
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
    playerManager: CctvPlayerManager,
    isLandscape: Boolean = false,
    isFullscreen: Boolean = false,
    onToggleFullscreen: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var textureViewRef by remember { mutableStateOf<TextureView?>(null) }
    var showLineSlider by remember { mutableStateOf(false) }

    // 0-Delay Local Frame Sampler: grabs frames from TextureView for ONNX AI + MP4 Recorder
    LaunchedEffect(state.activeCamera?.uuid, state.isAiEnabled, state.isRecording, state.streamError, isFullscreen) {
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

    if (isFullscreen) {
        // FULLSCREEN CCTV MODE: Edge-to-edge pure black canvas + slim proportional bottom feature dock (no bottom tabs!)
        Column(
            modifier = modifier
                .fillMaxSize()
                .background(Color.Black)
                .displayCutoutPadding()
                .navigationBarsPadding()
        ) {
            // Maximum 16:9 Live Video Viewport (never stretched, pixel-accurate AI boxes)
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(Color.Black),
                contentAlignment = Alignment.Center
            ) {
                val aspectFitModifier = if (maxHeight > 0.dp && (maxWidth / maxHeight) > (16f / 9f)) {
                    Modifier
                        .fillMaxHeight()
                        .aspectRatio(16f / 9f)
                } else {
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                }

                VideoViewportBox(
                    state = state,
                    playerManager = playerManager,
                    isFullscreen = true,
                    onTextureReady = { textureViewRef = it },
                    onToggleFullscreen = onToggleFullscreen,
                    modifier = aspectFitModifier
                )

                // Slim subtle camera name pill at top-left of fullscreen canvas (only when not recording so zero clash)
                if (!state.isRecording && cam != null) {
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(8.dp)
                            .background(Color(0xAA060913), RoundedCornerShape(6.dp))
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val dotColor = when (cam.status) {
                            CameraAvailability.ONLINE -> SpiderColors.EmeraldGreen
                            CameraAvailability.UNAVAILABLE -> SpiderColors.SpiderCrimson
                            else -> SpiderColors.ElectricBlue
                        }
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(dotColor)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = cam.name,
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Expandable Compact Counting Line Slider above fullscreen dock
            if (showLineSlider) {
                CountingLineSliderBar(
                    lineY = state.countingLineY,
                    onValueChange = { viewModel.updateCountingLineY(it) },
                    onReset = { viewModel.resetCountingLine() }
                )
            }

            // Compact Proportional Bottom Feature Dock (replaces Bottom Navigation Bar!)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xEB0B1120))
                    .border(1.dp, SpiderColors.BorderSlate)
            ) {
                // Proportional Small Icon Controls + Vehicle Counts (single slim strip in landscape, 2 ultra-slim strips in portrait)
                if (isLandscape) {
                    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .horizontalScroll(rememberScrollState())
                                .widthIn(min = maxWidth)
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            VehicleCountsRow(state = state, iconSize = 13.dp, fontSizeSp = 10f)
                            Spacer(Modifier.width(12.dp))
                            FeatureIconControlsRow(
                                state = state,
                                viewModel = viewModel,
                                playerManager = playerManager,
                                isFav = isFav,
                                isFullscreen = true,
                                chipSize = 28.dp,
                                iconSize = 15.dp,
                                onToggleLineSlider = {
                                    if (!state.isCountingLineEnabled) {
                                        viewModel.toggleCountingLine()
                                        showLineSlider = true
                                    } else {
                                        showLineSlider = !showLineSlider
                                    }
                                },
                                onToggleFullscreen = onToggleFullscreen
                            )
                        }
                    }
                } else {
                    // Portrait Fullscreen: slim 4-class icon counts + proportional small feature icons
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(SpiderColors.BgDeep)
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        VehicleCountsRow(state = state, iconSize = 14.dp, fontSizeSp = 10f)
                    }
                    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .horizontalScroll(rememberScrollState())
                                .widthIn(min = maxWidth)
                                .padding(horizontal = 8.dp, vertical = 5.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FeatureIconControlsRow(
                                state = state,
                                viewModel = viewModel,
                                playerManager = playerManager,
                                isFav = isFav,
                                isFullscreen = true,
                                chipSize = 30.dp,
                                iconSize = 16.dp,
                                onToggleLineSlider = {
                                    if (!state.isCountingLineEnabled) {
                                        viewModel.toggleCountingLine()
                                        showLineSlider = true
                                    } else {
                                        showLineSlider = !showLineSlider
                                    }
                                },
                                onToggleFullscreen = onToggleFullscreen
                            )
                        }
                    }
                }
            }
        }
        return
    }

    // NORMAL CARD VIEWPORT (Portrait Monitor / Landscape Split Left Pane)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(SpiderColors.SurfaceNavy)
            .border(1.5.dp, SpiderColors.BorderSlate, RoundedCornerShape(10.dp))
    ) {
        // Minimal Camera Title Bar (Status dot + Name + Star)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(SpiderColors.CardNavy)
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                val statusDot = when (cam?.status) {
                    CameraAvailability.ONLINE -> SpiderColors.EmeraldGreen
                    CameraAvailability.UNAVAILABLE -> SpiderColors.SpiderCrimson
                    else -> SpiderColors.ElectricBlue
                }
                Box(
                    modifier = Modifier
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(statusDot)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = cam?.name ?: "Memuat...",
                    color = Color.White,
                    fontSize = if (isLandscape) 12.sp else 13.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (cam != null) {
                IconButton(onClick = { viewModel.toggleFavorite(cam) }, modifier = Modifier.size(28.dp)) {
                    Icon(
                        if (isFav) Icons.Filled.Star else Icons.Outlined.StarBorder,
                        contentDescription = "Favorit",
                        tint = if (isFav) SpiderColors.ComicAmber else SpiderColors.TextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        // 16:9 Live Video Viewport
        VideoViewportBox(
            state = state,
            playerManager = playerManager,
            isFullscreen = false,
            onTextureReady = { textureViewRef = it },
            onToggleFullscreen = onToggleFullscreen,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
        )

        // Expandable Counting Line Slider
        if (showLineSlider) {
            CountingLineSliderBar(
                lineY = state.countingLineY,
                onValueChange = { viewModel.updateCountingLineY(it) },
                onReset = { viewModel.resetCountingLine() }
            )
        }

        // Clean Spread-Out Icon-Only Action Bar
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .background(SpiderColors.SurfaceNavy)
        ) {
            Row(
                modifier = Modifier
                    .horizontalScroll(rememberScrollState())
                    .widthIn(min = maxWidth)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                FeatureIconControlsRow(
                    state = state,
                    viewModel = viewModel,
                    playerManager = playerManager,
                    isFav = isFav,
                    isFullscreen = false,
                    chipSize = 32.dp,
                    iconSize = 17.dp,
                    onToggleLineSlider = {
                        if (!state.isCountingLineEnabled) {
                            viewModel.toggleCountingLine()
                            showLineSlider = true
                        } else {
                            showLineSlider = !showLineSlider
                        }
                    },
                    onToggleFullscreen = onToggleFullscreen
                )
            }
        }

        // Spread-Out Icon-Only 4-Class Vehicle Count Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(SpiderColors.BgDeep)
                .padding(horizontal = 10.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            VehicleCountsRow(state = state, iconSize = 15.dp, fontSizeSp = 11f)
        }
    }
}

@Composable
private fun VideoViewportBox(
    state: SpyderWatchUiState,
    playerManager: CctvPlayerManager,
    isFullscreen: Boolean,
    onTextureReady: (TextureView) -> Unit,
    onToggleFullscreen: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.background(Color.Black)
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                TextureView(ctx).also { tv ->
                    onTextureReady(tv)
                    playerManager.player.setVideoTextureView(tv)
                }
            },
            update = { tv ->
                onTextureReady(tv)
                playerManager.player.setVideoTextureView(tv)
            }
        )

        // 0-Delay Local Canvas Overlay
        if (state.showBoundingBoxes && state.streamError == null) {
            DetectionOverlayCanvas(
                state = state,
                modifier = Modifier.fillMaxSize()
            )
        }

        // Corner 1 (Top-Left): Recording dot + timer ONLY when recording
        if (state.isRecording) {
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp)
                    .background(Color(0xCC881337), RoundedCornerShape(6.dp))
                    .padding(horizontal = 7.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(Color.Red)
                )
                Spacer(Modifier.width(5.dp))
                val m = (state.recordingDurationSec / 60).toString().padStart(2, '0')
                val s = (state.recordingDurationSec % 60).toString().padStart(2, '0')
                Text(
                    text = "$m:$s",
                    color = Color.White,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // Corner 2 (Top-Right): Single compact congestion status pill
        val analysis = state.analysis
        val badgeBg = when (analysis.status) {
            CongestionStatus.KOSONG -> SpiderColors.EmeraldGreen
            CongestionStatus.NORMAL -> SpiderColors.ComicAmber
            CongestionStatus.MACET -> SpiderColors.SpiderCrimson
        }
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(8.dp)
                .background(badgeBg, RoundedCornerShape(6.dp))
                .border(1.dp, SpiderColors.InkBlack, RoundedCornerShape(6.dp))
                .padding(horizontal = 7.dp, vertical = 3.dp)
        ) {
            Text(
                text = "${analysis.status.label} · ${analysis.totalVehicles}",
                color = if (analysis.status == CongestionStatus.MACET) Color.White else SpiderColors.BgDeep,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.ExtraBold
            )
        }

        // Corner 3 (Bottom-Left): Compact icon-only directional flow pill (↓ A  ↑ B)
        if (state.isCountingLineEnabled && state.showBoundingBoxes && state.streamError == null) {
            val lineStats = state.analysis.countingLine
            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(8.dp)
                    .background(Color(0xCC060913), RoundedCornerShape(6.dp))
                    .border(1.dp, SpiderColors.ComicAmber.copy(alpha = 0.7f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 7.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.ArrowDownward, contentDescription = "Arah A", tint = SpiderColors.EmeraldGreen, modifier = Modifier.size(12.dp))
                    Text("${lineStats.dirACount}", color = SpiderColors.EmeraldGreen, fontSize = 10.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.ArrowUpward, contentDescription = "Arah B", tint = SpiderColors.ElectricBlue, modifier = Modifier.size(12.dp))
                    Text("${lineStats.dirBCount}", color = SpiderColors.ElectricBlue, fontSize = 10.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                }
            }
        }

        // Corner 4 (Bottom-Right): Quick Fullscreen Toggle Icon (like YouTube)
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(8.dp)
                .size(28.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(Color(0xBB060913))
                .border(1.dp, SpiderColors.BorderSlate, RoundedCornerShape(6.dp))
                .clickable(onClick = onToggleFullscreen),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isFullscreen) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
                contentDescription = if (isFullscreen) "Keluar Fullscreen" else "Layar Penuh",
                tint = Color.White,
                modifier = Modifier.size(18.dp)
            )
        }

        // Buffering Indicator
        if (state.isBuffering && state.streamError == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0x99060913)),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(
                    color = SpiderColors.ElectricBlue,
                    strokeWidth = 3.dp,
                    modifier = Modifier.size(28.dp)
                )
            }
        }

        // Minimal Unavailable Overlay
        if (state.streamError != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xE0060913)),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Filled.VideocamOff, contentDescription = "Tidak Tersedia", tint = SpiderColors.SpiderCrimson, modifier = Modifier.size(30.dp))
                    Spacer(Modifier.height(6.dp))
                    Text("Stream tidak tersedia", color = SpiderColors.TextSecondary, fontSize = 11.sp)
                    Spacer(Modifier.height(8.dp))
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(SpiderColors.ComicAmber)
                            .clickable { playerManager.retry() }
                            .padding(8.dp)
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Coba Lagi", tint = SpiderColors.BgDeep, modifier = Modifier.size(20.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun CountingLineSliderBar(
    lineY: Float,
    onValueChange: (Float) -> Unit,
    onReset: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(SpiderColors.CardNavy)
            .padding(horizontal = 10.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "${(lineY * 100).toInt()}%",
            color = SpiderColors.ComicAmber,
            fontSize = 10.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold
        )
        Slider(
            value = lineY,
            onValueChange = onValueChange,
            valueRange = 0.25f..0.80f,
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 6.dp),
            colors = SliderDefaults.colors(
                thumbColor = SpiderColors.ComicAmber,
                activeTrackColor = SpiderColors.ComicAmber
            )
        )
        IconButton(onClick = onReset, modifier = Modifier.size(28.dp)) {
            Icon(
                imageVector = Icons.Filled.RestartAlt,
                contentDescription = "Reset Hitungan",
                tint = SpiderColors.SpiderCrimson,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun FeatureIconControlsRow(
    state: SpyderWatchUiState,
    viewModel: SpyderWatchViewModel,
    playerManager: CctvPlayerManager,
    isFav: Boolean,
    isFullscreen: Boolean,
    chipSize: Dp,
    iconSize: Dp,
    onToggleLineSlider: () -> Unit,
    onToggleFullscreen: () -> Unit
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ActionIconChip(
            icon = Icons.Filled.Memory,
            contentDesc = "Toggle AI",
            active = state.isAiEnabled,
            activeBg = SpiderColors.EmeraldGreen,
            chipSize = chipSize,
            iconSize = iconSize,
            onClick = { viewModel.toggleAiEnabled() }
        )

        ActionIconChip(
            icon = if (state.showBoundingBoxes) Icons.Filled.Visibility else Icons.Filled.VisibilityOff,
            contentDesc = "Kotak AI",
            active = state.showBoundingBoxes,
            activeBg = SpiderColors.ElectricBlue,
            chipSize = chipSize,
            iconSize = iconSize,
            onClick = { viewModel.toggleBoundingBoxes() }
        )

        ActionIconChip(
            icon = Icons.Filled.Tune,
            contentDesc = "Garis Hitung",
            active = state.isCountingLineEnabled,
            activeBg = SpiderColors.ComicAmber,
            chipSize = chipSize,
            iconSize = iconSize,
            onClick = onToggleLineSlider
        )

        ActionIconChip(
            icon = if (state.isRecording) Icons.Filled.Stop else Icons.Filled.FiberManualRecord,
            contentDesc = "Rekam MP4",
            active = state.isRecording,
            activeBg = SpiderColors.SpiderCrimson,
            activeIconColor = Color.White,
            chipSize = chipSize,
            iconSize = iconSize,
            onClick = {
                if (state.isRecording) viewModel.stopRecording() else viewModel.startRecording()
            }
        )

        ActionIconChip(
            icon = if (state.recordMode == RecordMode.AI_HUD) Icons.Filled.Layers else Icons.Filled.LayersClear,
            contentDesc = "Mode Rekaman HUD / Murni",
            active = state.recordMode == RecordMode.AI_HUD,
            activeBg = SpiderColors.CardNavy,
            activeIconColor = SpiderColors.ComicAmber,
            chipSize = chipSize,
            iconSize = iconSize,
            onClick = {
                viewModel.setRecordMode(
                    if (state.recordMode == RecordMode.AI_HUD) RecordMode.CLEAN else RecordMode.AI_HUD
                )
            }
        )

        ActionIconChip(
            icon = if (state.isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
            contentDesc = "Audio",
            active = !state.isMuted,
            activeBg = SpiderColors.ElectricBlue,
            chipSize = chipSize,
            iconSize = iconSize,
            onClick = { viewModel.toggleMuted() }
        )

        if (isFullscreen && state.activeCamera != null) {
            ActionIconChip(
                icon = if (isFav) Icons.Filled.Star else Icons.Outlined.StarBorder,
                contentDesc = "Favorit",
                active = isFav,
                activeBg = SpiderColors.ComicAmber,
                chipSize = chipSize,
                iconSize = iconSize,
                onClick = { viewModel.toggleFavorite(state.activeCamera) }
            )
        }

        ActionIconChip(
            icon = Icons.Filled.Refresh,
            contentDesc = "Muat Ulang",
            active = false,
            activeBg = SpiderColors.ElectricBlue,
            chipSize = chipSize,
            iconSize = iconSize,
            onClick = { playerManager.retry() }
        )

        ActionIconChip(
            icon = if (isFullscreen) Icons.Filled.FullscreenExit else Icons.Filled.Fullscreen,
            contentDesc = if (isFullscreen) "Keluar Layar Penuh" else "Layar Penuh",
            active = isFullscreen,
            activeBg = SpiderColors.ComicAmber,
            chipSize = chipSize,
            iconSize = iconSize,
            onClick = onToggleFullscreen
        )
    }
}

@Composable
private fun VehicleCountsRow(
    state: SpyderWatchUiState,
    iconSize: Dp,
    fontSizeSp: Float
) {
    val bd = state.analysis.breakdown
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        VehicleIconStat(Icons.Filled.DirectionsCar, bd[VehicleClass.CAR] ?: 0, SpiderColors.ElectricBlue, "Mobil", iconSize, fontSizeSp)
        VehicleIconStat(Icons.Filled.TwoWheeler, bd[VehicleClass.MOTORCYCLE] ?: 0, SpiderColors.ComicAmber, "Motor", iconSize, fontSizeSp)
        VehicleIconStat(Icons.Filled.DirectionsBus, bd[VehicleClass.BUS] ?: 0, SpiderColors.EmeraldGreen, "Bus", iconSize, fontSizeSp)
        VehicleIconStat(Icons.Filled.LocalShipping, bd[VehicleClass.TRUCK] ?: 0, SpiderColors.SpiderCrimson, "Truk", iconSize, fontSizeSp)
    }
}

@Composable
private fun ActionIconChip(
    icon: ImageVector,
    contentDesc: String,
    active: Boolean,
    activeBg: Color,
    activeIconColor: Color = SpiderColors.BgDeep,
    chipSize: Dp = 32.dp,
    iconSize: Dp = 17.dp,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(chipSize)
            .clip(RoundedCornerShape(7.dp))
            .background(if (active) activeBg else SpiderColors.CardNavy)
            .border(1.dp, if (active) SpiderColors.InkBlack else SpiderColors.BorderSlate, RoundedCornerShape(7.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDesc,
            tint = if (active) activeIconColor else SpiderColors.TextSecondary,
            modifier = Modifier.size(iconSize)
        )
    }
}

@Composable
private fun VehicleIconStat(
    icon: ImageVector,
    count: Int,
    accent: Color,
    desc: String,
    iconSize: Dp,
    fontSizeSp: Float
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = desc,
            tint = accent,
            modifier = Modifier.size(iconSize)
        )
        Text(
            text = "$count",
            color = SpiderColors.TextPrimary,
            fontSize = fontSizeSp.sp,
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
            textSize = 22f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            isAntiAlias = true
        }
    }
    val lineTextPaint = remember {
        Paint().apply {
            color = android.graphics.Color.rgb(251, 191, 36)
            textSize = 20f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            isAntiAlias = true
        }
    }

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        if (state.isCountingLineEnabled) {
            val ly = state.countingLineY * h
            drawLine(
                color = SpiderColors.ComicAmber,
                start = Offset(0f, ly),
                end = Offset(w, ly),
                strokeWidth = 3f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f), 0f)
            )
            drawContext.canvas.nativeCanvas.drawText("▲ B", 10f, (ly - 8f).coerceAtLeast(22f), lineTextPaint)
            drawContext.canvas.nativeCanvas.drawText("▼ A", 10f, (ly + 22f).coerceAtMost(h - 8f), lineTextPaint)
        }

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
                color = color.copy(alpha = 0.14f),
                topLeft = Offset(left, top),
                size = Size(boxW, boxH)
            )
            drawRect(
                color = color,
                topLeft = Offset(left, top),
                size = Size(boxW, boxH),
                style = Stroke(width = 3f)
            )

            drawCircle(
                color = Color.Red,
                radius = 4f,
                center = Offset(det.centerX * w, det.centerY * h)
            )

            val label = buildString {
                append(det.vehicleClass.labelId)
                det.trackId?.let { append(" #$it") }
                if (det.isCrossed) append(" ✓")
            }
            val textW = labelTextPaint.measureText(label)
            val pillTop = (top - 24f).coerceAtLeast(0f)
            drawRect(
                color = color,
                topLeft = Offset(left, pillTop),
                size = Size(textW + 10f, 24f)
            )
            drawContext.canvas.nativeCanvas.drawText(label, left + 5f, pillTop + 18f, labelTextPaint)
        }
    }
}
