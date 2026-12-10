package com.spyderwatch.bandung.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.spyderwatch.bandung.ui.SpyderWatchViewModel
import com.spyderwatch.bandung.ui.components.VideoMonitorPanel
import com.spyderwatch.bandung.ui.theme.SpiderColors

@Composable
fun MainScreen(viewModel: SpyderWatchViewModel) {
    val state by viewModel.uiState.collectAsState()
    var activeNavTab by remember { mutableIntStateOf(0) }
    val clipboard = LocalClipboardManager.current

    Scaffold(
        containerColor = SpiderColors.BgDeep,
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SpiderColors.SurfaceNavy)
                    .displayCutoutPadding()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .background(SpiderColors.SpiderCrimson, RoundedCornerShape(6.dp))
                            .border(1.5.dp, SpiderColors.InkBlack, RoundedCornerShape(6.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Filled.Radar, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "SPY-DER-WATCH BANDUNG",
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "STANDALONE ON-DEVICE AI · ${state.cameras.size} CCTV",
                            color = SpiderColors.ElectricBlue,
                            fontSize = 9.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .background(SpiderColors.CardNavy, RoundedCornerShape(6.dp))
                        .border(1.dp, SpiderColors.ComicAmber, RoundedCornerShape(6.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "YOLOv8 INT8",
                        color = SpiderColors.ComicAmber,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.ExtraBold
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
                val navItems = listOf(
                    Triple("Monitor", Icons.Filled.Videocam, 0),
                    Triple("Peta 436", Icons.Filled.Map, 1),
                    Triple("Daftar", Icons.AutoMirrored.Filled.FormatListBulleted, 2),
                    Triple("Keamanan", Icons.Filled.Shield, 3)
                )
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
                    // Split Monitor: Live 16:9 Player + Quick Camera Selector List
                    Column(modifier = Modifier.fillMaxSize()) {
                        VideoMonitorPanel(
                            state = state,
                            viewModel = viewModel,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                        CctvListSection(
                            state = state,
                            viewModel = viewModel,
                            onCameraSelected = { viewModel.selectCamera(it) },
                            modifier = Modifier.weight(1f)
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
                2 -> {
                    CctvListSection(
                        state = state,
                        viewModel = viewModel,
                        onCameraSelected = { cam ->
                            viewModel.selectCamera(cam)
                            activeNavTab = 0
                        }
                    )
                }
                else -> {
                    SecurityScreen(
                        state = state,
                        viewModel = viewModel
                    )
                }
            }
        }
    }

    // Recording Completed + SHA-256 Integrity Modal
    state.lastRecording?.let { rec ->
        AlertDialog(
            onDismissRequest = { viewModel.dismissRecordingDialog() },
            containerColor = SpiderColors.SurfaceNavy,
            titleContentColor = Color.White,
            textContentColor = SpiderColors.TextPrimary,
            title = {
                Text("Rekaman MP4 Tersimpan ke Galeri", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("File: ${rec.filename}", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text("Mode: ${rec.mode.label} · Durasi: ${rec.durationSec}s · ${rec.sizeBytes / 1024} KB", fontSize = 11.sp, color = SpiderColors.ElectricBlue)
                    Spacer(Modifier.height(4.dp))
                    Text("SHA-256 Integrity Hash (NIST MP-4):", fontSize = 10.sp, color = SpiderColors.ComicAmber, fontWeight = FontWeight.Bold)
                    Text(
                        text = rec.sha256Hash,
                        fontSize = 10.sp,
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
