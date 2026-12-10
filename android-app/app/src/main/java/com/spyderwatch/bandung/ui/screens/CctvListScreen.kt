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
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.RadioButtonChecked
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.VideocamOff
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
import androidx.compose.ui.graphics.vector.ImageVector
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
fun CctvFilterHeader(
    state: SpyderWatchUiState,
    viewModel: SpyderWatchViewModel,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        // Search Input + Sync Icon
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = if (compact) 4.dp else 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = { viewModel.setSearchQuery(it) },
                placeholder = { Text("Cari CCTV...", fontSize = 12.sp) },
                leadingIcon = {
                    Icon(
                        Icons.Filled.Search,
                        contentDescription = null,
                        tint = SpiderColors.ElectricBlue,
                        modifier = Modifier.size(18.dp)
                    )
                },
                trailingIcon = {
                    if (state.searchQuery.isNotEmpty()) {
                        IconButton(onClick = { viewModel.setSearchQuery("") }, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Filled.Close, contentDescription = "Hapus", tint = SpiderColors.TextSecondary, modifier = Modifier.size(16.dp))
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

            Spacer(Modifier.width(6.dp))

            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(SpiderColors.CardNavy)
                    .border(1.dp, SpiderColors.ElectricBlue, RoundedCornerShape(8.dp))
                    .clickable(enabled = !state.isSyncingApi) { viewModel.syncOfficialApi(silent = false) },
                contentAlignment = Alignment.Center
            ) {
                if (state.isSyncingApi) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = SpiderColors.ElectricBlue)
                } else {
                    Icon(Icons.Filled.Sync, contentDescription = "Sinkron API", tint = SpiderColors.ElectricBlue, modifier = Modifier.size(20.dp))
                }
            }
        }

        // Horizontal Scrollable Filter Icons + Corridor Chips in one clean row (zero vertical stacking!)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilterIconPill(Icons.Filled.GridView, "Semua", state.selectedFilter == CameraListFilter.ALL) {
                viewModel.setListFilter(CameraListFilter.ALL)
            }
            FilterIconPill(Icons.Filled.Star, "Favorit", state.selectedFilter == CameraListFilter.FAVORITES, SpiderColors.ComicAmber) {
                viewModel.setListFilter(CameraListFilter.FAVORITES)
            }
            FilterIconPill(Icons.Filled.RadioButtonChecked, "Live", state.selectedFilter == CameraListFilter.LIVE, SpiderColors.EmeraldGreen) {
                viewModel.setListFilter(CameraListFilter.LIVE)
            }
            FilterIconPill(Icons.Filled.VideocamOff, "Tidak Tersedia", state.selectedFilter == CameraListFilter.UNAVAILABLE, SpiderColors.SpiderCrimson) {
                viewModel.setListFilter(CameraListFilter.UNAVAILABLE)
            }

            // Subtle divider dot
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(18.dp)
                    .background(SpiderColors.BorderSlate)
            )

            for (corridor in BANDUNG_CORRIDORS) {
                val selected = state.selectedCorridor == corridor
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (selected) SpiderColors.ComicAmber else SpiderColors.CardNavy)
                        .border(1.dp, if (selected) SpiderColors.InkBlack else SpiderColors.BorderSlate, RoundedCornerShape(14.dp))
                        .clickable { viewModel.toggleCorridorChip(corridor) }
                        .padding(horizontal = 9.dp, vertical = 5.dp)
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
    }
}

@Composable
private fun FilterIconPill(
    icon: ImageVector,
    desc: String,
    active: Boolean,
    activeTint: Color = SpiderColors.ElectricBlue,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(30.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (active) activeTint else SpiderColors.SurfaceNavy)
            .border(1.dp, if (active) SpiderColors.InkBlack else SpiderColors.BorderSlate, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = desc,
            tint = if (active) SpiderColors.BgDeep else SpiderColors.TextSecondary,
            modifier = Modifier.size(16.dp)
        )
    }
}

/**
 * Reusable LazyListScope extension so Portrait Monitor screen can combine Video + Filters + 436 Cameras
 * inside ONE smoothly scrollable LazyColumn!
 */
fun LazyListScope.cctvCameraItems(
    state: SpyderWatchUiState,
    viewModel: SpyderWatchViewModel,
    onCameraSelected: (CctvCamera) -> Unit
) {
    items(state.filteredCameras, key = { it.uuid }) { camera ->
        CameraRowCard(
            camera = camera,
            isActive = state.activeCamera?.uuid == camera.uuid,
            isFavorite = camera.uuid in state.favoriteUuids,
            onClick = { onCameraSelected(camera) },
            onToggleFavorite = { viewModel.toggleFavorite(camera) },
            modifier = Modifier.padding(horizontal = 10.dp)
        )
    }
}

@Composable
fun CctvListSection(
    state: SpyderWatchUiState,
    viewModel: SpyderWatchViewModel,
    onCameraSelected: (CctvCamera) -> Unit,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxSize()) {
        CctvFilterHeader(
            state = state,
            viewModel = viewModel,
            compact = compact
        )

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentPadding = PaddingValues(top = 4.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            cctvCameraItems(
                state = state,
                viewModel = viewModel,
                onCameraSelected = onCameraSelected
            )
        }
    }
}

@Composable
private fun CameraRowCard(
    camera: CctvCamera,
    isActive: Boolean,
    isFavorite: Boolean,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    modifier: Modifier = Modifier
) {
    val borderColor = if (isActive) SpiderColors.ElectricBlue else SpiderColors.BorderSlate
    val statusDot = when (camera.status) {
        CameraAvailability.ONLINE -> SpiderColors.EmeraldGreen
        CameraAvailability.UNAVAILABLE -> SpiderColors.SpiderCrimson
        else -> SpiderColors.ElectricBlue
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(if (isActive) SpiderColors.CardNavy else SpiderColors.SurfaceNavy)
            .border(if (isActive) 1.5.dp else 1.dp, borderColor, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(statusDot)
        )

        Spacer(Modifier.width(8.dp))

        Text(
            text = "#${camera.id.toString().padStart(3, '0')}",
            color = if (isActive) SpiderColors.SpiderCrimson else SpiderColors.TextSecondary,
            fontSize = 10.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold
        )

        Spacer(Modifier.width(8.dp))

        Text(
            text = camera.name,
            color = Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )

        IconButton(onClick = onToggleFavorite, modifier = Modifier.size(28.dp)) {
            Icon(
                imageVector = if (isFavorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                contentDescription = "Favorit",
                tint = if (isFavorite) SpiderColors.ComicAmber else SpiderColors.TextSecondary,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}
