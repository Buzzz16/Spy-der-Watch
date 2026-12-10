package com.spyderwatch.bandung.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.spyderwatch.bandung.data.model.CameraAvailability
import com.spyderwatch.bandung.data.model.CctvCamera
import com.spyderwatch.bandung.ui.CameraListFilter
import com.spyderwatch.bandung.ui.SpyderWatchUiState
import com.spyderwatch.bandung.ui.SpyderWatchViewModel
import com.spyderwatch.bandung.ui.theme.SpiderColors

private val BANDUNG_CORRIDORS = listOf(
    "Alun-Alun", "Braga", "Dago", "Asia Afrika", "Borma", "Laswi", "Pasteur"
)

@Composable
fun CctvListSection(
    state: SpyderWatchUiState,
    viewModel: SpyderWatchViewModel,
    onCameraSelected: (CctvCamera) -> Unit,
    modifier: Modifier = Modifier
) {
    val cameras = state.filteredCameras

    Column(modifier = modifier.fillMaxSize()) {
        // Search Bar + Sync Official API Button
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = { viewModel.setSearchQuery(it) },
                placeholder = { Text("Cari 436 CCTV Bandung (nama, dinas)...", fontSize = 12.sp) },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = SpiderColors.ElectricBlue) },
                trailingIcon = {
                    if (state.searchQuery.isNotEmpty()) {
                        IconButton(onClick = { viewModel.setSearchQuery("") }) {
                            Icon(Icons.Filled.Close, contentDescription = "Hapus", tint = SpiderColors.TextSecondary)
                        }
                    }
                },
                singleLine = true,
                modifier = Modifier.weight(1f),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = SpiderColors.ElectricBlue,
                    unfocusedBorderColor = SpiderColors.BorderSlate,
                    focusedContainerColor = SpiderColors.SurfaceNavy,
                    unfocusedContainerColor = SpiderColors.SurfaceNavy,
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White
                ),
                shape = RoundedCornerShape(8.dp)
            )

            Spacer(Modifier.width(8.dp))

            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(SpiderColors.CardNavy)
                    .border(1.5.dp, SpiderColors.ElectricBlue, RoundedCornerShape(8.dp))
                    .clickable(enabled = !state.isSyncingApi) { viewModel.syncOfficialApi(silent = false) },
                contentAlignment = Alignment.Center
            ) {
                if (state.isSyncingApi) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = SpiderColors.ElectricBlue)
                } else {
                    Icon(Icons.Filled.Sync, contentDescription = "Sinkron API Resmi", tint = SpiderColors.ElectricBlue)
                }
            }
        }

        // Quick Corridor Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            for (corridor in BANDUNG_CORRIDORS) {
                val selected = state.selectedCorridor == corridor
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (selected) SpiderColors.ComicAmber else SpiderColors.CardNavy)
                        .border(1.dp, if (selected) SpiderColors.InkBlack else SpiderColors.BorderSlate, RoundedCornerShape(16.dp))
                        .clickable { viewModel.toggleCorridorChip(corridor) }
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = corridor,
                        color = if (selected) SpiderColors.BgDeep else SpiderColors.TextPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // Filter Tabs
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            for (tab in CameraListFilter.entries) {
                val active = state.selectedFilter == tab
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (active) SpiderColors.SpiderCrimson else SpiderColors.SurfaceNavy)
                        .border(1.dp, if (active) SpiderColors.InkBlack else SpiderColors.BorderSlate, RoundedCornerShape(6.dp))
                        .clickable { viewModel.setListFilter(tab) }
                        .padding(vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = tab.label,
                        color = if (active) Color.White else SpiderColors.TextSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
        }

        // Sync info caption
        Text(
            text = "${cameras.size} kamera ditampilkan · ${state.syncStatusMessage}",
            color = SpiderColors.TextSecondary,
            fontSize = 10.sp,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 2.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        // Camera List
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(cameras, key = { it.uuid }) { camera ->
                CameraRowCard(
                    camera = camera,
                    isActive = state.activeCamera?.uuid == camera.uuid,
                    isFavorite = camera.uuid in state.favoriteUuids,
                    onClick = { onCameraSelected(camera) },
                    onToggleFavorite = { viewModel.toggleFavorite(camera) }
                )
            }
        }
    }
}

@Composable
private fun CameraRowCard(
    camera: CctvCamera,
    isActive: Boolean,
    isFavorite: Boolean,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    val borderColor = if (isActive) SpiderColors.ElectricBlue else SpiderColors.BorderSlate
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(if (isActive) SpiderColors.CardNavy else SpiderColors.SurfaceNavy)
            .border(if (isActive) 2.dp else 1.dp, borderColor, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .background(if (isActive) SpiderColors.SpiderCrimson else SpiderColors.BgDeep, RoundedCornerShape(4.dp))
                .padding(horizontal = 6.dp, vertical = 3.dp)
        ) {
            Text(
                text = "#${camera.id.toString().padStart(3, '0')}",
                color = Color.White,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold
            )
        }

        Spacer(Modifier.width(10.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = camera.name,
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "${camera.vendor} · ${camera.dinas}",
                    color = SpiderColors.TextSecondary,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace
                )
                val statusColor = when (camera.status) {
                    CameraAvailability.ONLINE -> SpiderColors.EmeraldGreen
                    CameraAvailability.UNAVAILABLE -> SpiderColors.SpiderCrimson
                    else -> SpiderColors.ElectricBlue
                }
                Text(
                    text = "● ${camera.status.label}",
                    color = statusColor,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        IconButton(onClick = onToggleFavorite, modifier = Modifier.size(32.dp)) {
            Icon(
                imageVector = if (isFavorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                contentDescription = "Favorit",
                tint = if (isFavorite) SpiderColors.ComicAmber else SpiderColors.TextSecondary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
