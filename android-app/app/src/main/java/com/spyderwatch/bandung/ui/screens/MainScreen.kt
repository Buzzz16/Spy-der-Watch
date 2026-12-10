package com.spyderwatch.bandung.ui.screens

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.spyderwatch.bandung.player.CctvPlayerManager
import com.spyderwatch.bandung.ui.SpyderWatchViewModel
import com.spyderwatch.bandung.ui.components.VideoMonitorPanel
import com.spyderwatch.bandung.ui.theme.SpiderColors

@Composable
fun MainScreen(viewModel: SpyderWatchViewModel) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsState()
    var activeNavTab by rememberSaveable { mutableIntStateOf(0) }
    var isVideoFullscreen by rememberSaveable { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    // Single persistent ExoPlayer instance across Normal <-> Fullscreen and Portrait <-> Landscape (zero re-buffering!)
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

    // Pressing Android Back while in Fullscreen returns smoothly to normal Monitor view
    BackHandler(enabled = isVideoFullscreen) {
        isVideoFullscreen = false
    }

    val navItems = listOf(
        Triple("Monitor", Icons.Filled.Videocam, 0),
        Triple("Peta", Icons.Filled.Map, 1),
        Triple("Daftar", Icons.AutoMirrored.Filled.FormatListBulleted, 2)
    )

    if (isVideoFullscreen) {
        // FULLSCREEN CCTV MODE: Bottom tabs / NavRail / Top Bar completely hidden; proportional feature dock stays at bottom!
        VideoMonitorPanel(
            state = state,
            viewModel = viewModel,
            playerManager = playerManager,
            isLandscape = isLandscape,
            isFullscreen = true,
            onToggleFullscreen = { isVideoFullscreen = false },
            modifier = Modifier.fillMaxSize()
        )
    } else if (isLandscape) {
        // LANDSCAPE COCKPIT LAYOUT: Compact Icon NavigationRail on Left + Full Height Split Content
        Row(
            modifier = Modifier
                .fillMaxSize()
                .background(SpiderColors.BgDeep)
                .displayCutoutPadding()
                .navigationBarsPadding()
        ) {
            NavigationRail(
                containerColor = SpiderColors.SurfaceNavy,
                header = {
                    Box(
                        modifier = Modifier
                            .padding(top = 8.dp, bottom = 4.dp)
                            .size(34.dp)
                            .background(SpiderColors.SpiderCrimson, RoundedCornerShape(8.dp))
                            .border(1.5.dp, SpiderColors.InkBlack, RoundedCornerShape(8.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Filled.Radar, contentDescription = "Spy-der-Watch", tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                }
            ) {
                Spacer(Modifier.weight(1f))
                for ((label, icon, index) in navItems) {
                    NavigationRailItem(
                        selected = activeNavTab == index,
                        onClick = { activeNavTab = index },
                        icon = { Icon(icon, contentDescription = label, modifier = Modifier.size(22.dp)) },
                        alwaysShowLabel = false,
                        colors = NavigationRailItemDefaults.colors(
                            selectedIconColor = SpiderColors.BgDeep,
                            indicatorColor = SpiderColors.ElectricBlue,
                            unselectedIconColor = SpiderColors.TextSecondary
                        )
                    )
                }
                Spacer(Modifier.weight(1f))
                UpdateIconButton(
                    hasUpdate = state.availableUpdate != null,
                    onClick = { viewModel.checkForAppUpdate(silent = false) }
                )
                Spacer(Modifier.height(6.dp))
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            ) {
                when (activeNavTab) {
                    0 -> {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(6.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(0.60f)
                                    .fillMaxHeight()
                                    .verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.Center
                            ) {
                                VideoMonitorPanel(
                                    state = state,
                                    viewModel = viewModel,
                                    playerManager = playerManager,
                                    isLandscape = true,
                                    isFullscreen = false,
                                    onToggleFullscreen = { isVideoFullscreen = true }
                                )
                            }

                            CctvListSection(
                                state = state,
                                viewModel = viewModel,
                                onCameraSelected = { viewModel.selectCamera(it) },
                                compact = true,
                                modifier = Modifier
                                    .weight(0.40f)
                                    .fillMaxHeight()
                            )
                        }
                    }
                    1 -> {
                        MapScreen(
                            state = state,
                            viewModel = viewModel,
                            onOpenMonitor = { cam ->
                                viewModel.selectCamera(cam)
                                activeNavTab = 0
                            }
                        )
                    }
                    else -> {
                        CctvListSection(
                            state = state,
                            viewModel = viewModel,
                            onCameraSelected = { cam ->
                                viewModel.selectCamera(cam)
                                activeNavTab = 0
                            }
                        )
                    }
                }
            }
        }
    } else {
        // PORTRAIT LAYOUT: Minimal Header + Unified Smooth Scroll + Clean 3-Icon Bottom Bar
        Scaffold(
            containerColor = SpiderColors.BgDeep,
            topBar = {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(SpiderColors.SurfaceNavy)
                        .displayCutoutPadding()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .background(SpiderColors.SpiderCrimson, RoundedCornerShape(6.dp))
                                .border(1.dp, SpiderColors.InkBlack, RoundedCornerShape(6.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Filled.Radar, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "SPY-DER-WATCH",
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "v${state.currentAppVersion}",
                            color = SpiderColors.TextSecondary,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace
                        )
                        Text(
                            text = "${state.cameras.size}",
                            color = SpiderColors.ElectricBlue,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold
                        )
                        UpdateIconButton(
                            hasUpdate = state.availableUpdate != null,
                            onClick = { viewModel.checkForAppUpdate(silent = false) }
                        )
                    }
                }
            },
            bottomBar = {
                NavigationBar(
                    containerColor = SpiderColors.SurfaceNavy,
                    tonalElevation = 0.dp,
                    modifier = Modifier.navigationBarsPadding()
                ) {
                    for ((label, icon, index) in navItems) {
                        NavigationBarItem(
                            selected = activeNavTab == index,
                            onClick = { activeNavTab = index },
                            icon = { Icon(icon, contentDescription = label) },
                            label = { Text(label, fontSize = 10.sp, fontWeight = FontWeight.Bold) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = SpiderColors.BgDeep,
                                selectedTextColor = SpiderColors.ElectricBlue,
                                indicatorColor = SpiderColors.ElectricBlue,
                                unselectedIconColor = SpiderColors.TextSecondary,
                                unselectedTextColor = SpiderColors.TextSecondary
                            )
                        )
                    }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                when (activeNavTab) {
                    0 -> {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(top = 6.dp, bottom = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            item(key = "video_monitor_panel") {
                                VideoMonitorPanel(
                                    state = state,
                                    viewModel = viewModel,
                                    playerManager = playerManager,
                                    isLandscape = false,
                                    isFullscreen = false,
                                    onToggleFullscreen = { isVideoFullscreen = true },
                                    modifier = Modifier.padding(horizontal = 10.dp)
                                )
                            }
                            item(key = "cctv_filter_header") {
                                CctvFilterHeader(
                                    state = state,
                                    viewModel = viewModel,
                                    compact = true
                                )
                            }
                            cctvCameraItems(
                                state = state,
                                viewModel = viewModel,
                                onCameraSelected = { viewModel.selectCamera(it) }
                            )
                        }
                    }
                    1 -> {
                        MapScreen(
                            state = state,
                            viewModel = viewModel,
                            onOpenMonitor = { cam ->
                                viewModel.selectCamera(cam)
                                activeNavTab = 0
                            }
                        )
                    }
                    else -> {
                        CctvListSection(
                            state = state,
                            viewModel = viewModel,
                            onCameraSelected = { cam ->
                                viewModel.selectCamera(cam)
                                activeNavTab = 0
                            }
                        )
                    }
                }
            }
        }
    }

    // In-App GitHub Releases Update Dialog
    if (state.showUpdateDialog) {
        val upd = state.availableUpdate
        AlertDialog(
            onDismissRequest = { viewModel.dismissUpdateDialog() },
            containerColor = SpiderColors.SurfaceNavy,
            titleContentColor = Color.White,
            textContentColor = SpiderColors.TextPrimary,
            title = {
                Text(
                    text = if (upd != null) "Update Tersedia (v${upd.latestVersion})" else "Cek Pembaruan Aplikasi",
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 15.sp
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Versi terpasang: v${state.currentAppVersion}",
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        color = SpiderColors.TextSecondary
                    )
                    if (upd != null) {
                        val sizeMb = upd.apkSizeBytes / (1024f * 1024f)
                        Text(
                            text = "Versi baru: v${upd.latestVersion} (%.1f MB)".format(sizeMb),
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            color = SpiderColors.EmeraldGreen,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = upd.releaseNotes.take(280),
                            fontSize = 11.sp,
                            color = SpiderColors.TextPrimary
                        )
                    }
                    if (state.isCheckingUpdate || state.isDownloadingUpdate) {
                        Spacer(Modifier.height(4.dp))
                        if (state.isDownloadingUpdate) {
                            LinearProgressIndicator(
                                progress = { state.updateDownloadProgress },
                                modifier = Modifier.fillMaxWidth(),
                                color = SpiderColors.ElectricBlue,
                                trackColor = SpiderColors.BorderSlate
                            )
                            Text(
                                text = "${(state.updateDownloadProgress * 100).toInt()}%",
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                                color = SpiderColors.ElectricBlue
                            )
                        } else {
                            LinearProgressIndicator(
                                modifier = Modifier.fillMaxWidth(),
                                color = SpiderColors.ElectricBlue,
                                trackColor = SpiderColors.BorderSlate
                            )
                        }
                    }
                    state.updateStatusMessage?.let { msg ->
                        Text(
                            text = msg,
                            fontSize = 11.sp,
                            color = SpiderColors.ComicAmber
                        )
                    }
                }
            },
            confirmButton = {
                if (upd != null && !state.isDownloadingUpdate) {
                    TextButton(onClick = { viewModel.downloadAndInstallUpdate() }) {
                        Text(
                            text = if (state.downloadedApkFile != null) "Pasang Update" else "Update Sekarang",
                            color = SpiderColors.EmeraldGreen,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            },
            dismissButton = {
                if (!state.isDownloadingUpdate) {
                    TextButton(onClick = { viewModel.dismissUpdateDialog() }) {
                        Text("Tutup", color = SpiderColors.TextSecondary)
                    }
                }
            }
        )
    }

    // Recording Completed Dialog (compact)
    state.lastRecording?.let { rec ->
        AlertDialog(
            onDismissRequest = { viewModel.dismissRecordingDialog() },
            containerColor = SpiderColors.SurfaceNavy,
            titleContentColor = Color.White,
            textContentColor = SpiderColors.TextPrimary,
            title = {
                Text("Rekaman MP4 Tersimpan", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(rec.filename, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Text("${rec.durationSec}s · ${rec.sizeBytes / 1024} KB", fontSize = 11.sp, color = SpiderColors.ElectricBlue)
                    Spacer(Modifier.height(4.dp))
                    Text("SHA-256:", fontSize = 10.sp, color = SpiderColors.ComicAmber, fontWeight = FontWeight.Bold)
                    Text(
                        text = rec.sha256Hash,
                        fontSize = 9.sp,
                        fontFamily = FontFamily.Monospace,
                        color = SpiderColors.EmeraldGreen
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    clipboard.setText(AnnotatedString(rec.sha256Hash))
                    viewModel.dismissRecordingDialog()
                }) {
                    Text("Salin SHA-256", color = SpiderColors.ElectricBlue, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissRecordingDialog() }) {
                    Text("Tutup", color = SpiderColors.TextSecondary)
                }
            }
        )
    }
}

@Composable
private fun UpdateIconButton(
    hasUpdate: Boolean,
    onClick: () -> Unit
) {
    Box(contentAlignment = Alignment.TopEnd) {
        IconButton(onClick = onClick, modifier = Modifier.size(30.dp)) {
            Icon(
                imageVector = Icons.Filled.SystemUpdate,
                contentDescription = "Cek Update",
                tint = if (hasUpdate) SpiderColors.EmeraldGreen else SpiderColors.TextSecondary,
                modifier = Modifier.size(18.dp)
            )
        }
        if (hasUpdate) {
            Box(
                modifier = Modifier
                    .padding(top = 4.dp, end = 4.dp)
                    .size(7.dp)
                    .background(SpiderColors.ComicAmber, CircleShape)
            )
        }
    }
}
