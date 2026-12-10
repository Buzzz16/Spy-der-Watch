package com.spyderwatch.bandung.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddAlert
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.GppGood
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.spyderwatch.bandung.ui.SpyderWatchUiState
import com.spyderwatch.bandung.ui.SpyderWatchViewModel
import com.spyderwatch.bandung.ui.theme.SpiderColors

@Composable
fun SecurityScreen(
    state: SpyderWatchUiState,
    viewModel: SpyderWatchViewModel,
    modifier: Modifier = Modifier
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("17 Kontrol", "Audit Log", "Media SHA", "Insiden")
    val auditLogs by viewModel.recentAuditLogs.collectAsState()
    val incidents by viewModel.incidents.collectAsState()
    val recordings by viewModel.recordedMedia.collectAsState()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(SpiderColors.BgDeep)
    ) {
        // Header Banner
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(SpiderColors.CardNavy)
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Filled.Shield, contentDescription = null, tint = SpiderColors.EmeraldGreen, modifier = Modifier.size(28.dp))
            Spacer(Modifier.width(10.dp))
            Column {
                Text(
                    text = "TATA KELOLA KEAMANAN SIBER",
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = "NIST SP 800-53 & ISO 27001 · 17 Kontrol Aktif On-Device",
                    color = SpiderColors.ElectricBlue,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
        }

        // Sub-Tabs
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            tabs.forEachIndexed { idx, label ->
                val active = selectedTab == idx
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (active) SpiderColors.SpiderCrimson else SpiderColors.SurfaceNavy)
                        .border(1.dp, if (active) SpiderColors.InkBlack else SpiderColors.BorderSlate, RoundedCornerShape(6.dp))
                        .clickable { selectedTab = idx }
                        .padding(vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        color = if (active) Color.White else SpiderColors.TextSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        when (selectedTab) {
            0 -> {
                // 17 NIST/ISO Controls Catalog
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(viewModel.securityControls) { ctrl ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(SpiderColors.SurfaceNavy)
                                .border(1.dp, SpiderColors.BorderSlate, RoundedCornerShape(8.dp))
                                .padding(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .background(SpiderColors.CardNavy, RoundedCornerShape(4.dp))
                                            .border(1.dp, SpiderColors.ElectricBlue, RoundedCornerShape(4.dp))
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = ctrl.code,
                                            color = SpiderColors.ElectricBlue,
                                            fontSize = 10.sp,
                                            fontFamily = FontFamily.Monospace,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = ctrl.name,
                                        color = Color.White,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Text(
                                    text = "${ctrl.category} · ${ctrl.status}",
                                    color = SpiderColors.EmeraldGreen,
                                    fontSize = 9.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = ctrl.summary,
                                color = SpiderColors.TextSecondary,
                                fontSize = 11.sp
                            )
                        }
                    }
                }
            }

            1 -> {
                // Hash-Chained Audit Log (AU)
                Column(modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
                    Button(
                        onClick = { viewModel.verifyAuditChain() },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = SpiderColors.EmeraldGreen),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Icon(Icons.Filled.VerifiedUser, contentDescription = null, tint = SpiderColors.BgDeep)
                        Spacer(Modifier.width(6.dp))
                        Text("VERIFIKASI INTEGRITAS RANTAI SHA-256", color = SpiderColors.BgDeep, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                    }

                    state.auditVerification?.let { res ->
                        Spacer(Modifier.height(6.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (res.valid) Color(0x2210B981) else Color(0x33E11D48))
                                .border(1.dp, if (res.valid) SpiderColors.EmeraldGreen else SpiderColors.SpiderCrimson, RoundedCornerShape(8.dp))
                                .padding(10.dp)
                        ) {
                            Text(
                                text = "${res.message}\nDiverifikasi: ${res.verifiedAtIso}",
                                color = Color.White,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }

                    Spacer(Modifier.height(8.dp))

                    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(auditLogs, key = { it.id }) { log ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(SpiderColors.SurfaceNavy)
                                    .border(1.dp, SpiderColors.BorderSlate, RoundedCornerShape(8.dp))
                                    .padding(8.dp)
                            ) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(log.action, color = SpiderColors.ComicAmber, fontSize = 11.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                                    Text(log.status, color = SpiderColors.EmeraldGreen, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                                }
                                Text(log.resource, color = Color.White, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    text = "SHA: ${log.recordHash.take(28)}...",
                                    color = SpiderColors.TextSecondary,
                                    fontSize = 9.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                    }
                }
            }

            2 -> {
                // Media Protection (MP) & SHA-256 Verifier
                var hashInput by remember { mutableStateOf("") }
                Column(modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
                    OutlinedTextField(
                        value = hashInput,
                        onValueChange = { hashInput = it },
                        placeholder = { Text("Tempel hash SHA-256 rekaman .mp4...", fontSize = 11.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = SpiderColors.ElectricBlue,
                            unfocusedBorderColor = SpiderColors.BorderSlate,
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        )
                    )
                    Spacer(Modifier.height(6.dp))
                    Button(
                        onClick = { viewModel.verifyMediaHash(hashInput) },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = SpiderColors.ElectricBlue),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Icon(Icons.Filled.GppGood, contentDescription = null, tint = SpiderColors.BgDeep)
                        Spacer(Modifier.width(6.dp))
                        Text("VERIFIKASI KEASLIAN BUKTI REKAMAN", color = SpiderColors.BgDeep, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                    }

                    if (state.verifiedMediaChecked) {
                        Spacer(Modifier.height(6.dp))
                        val matched = state.verifiedMediaMatch
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (matched != null) Color(0x2210B981) else Color(0x33E11D48))
                                .border(1.dp, if (matched != null) SpiderColors.EmeraldGreen else SpiderColors.SpiderCrimson, RoundedCornerShape(8.dp))
                                .padding(8.dp)
                        ) {
                            Text(
                                text = if (matched != null) {
                                    "ASLI & TERDAFTAR: ${matched.filename} (${matched.cameraName})"
                                } else {
                                    "HASH TIDAK DITEMUKAN DI REGISTRY LOKAL"
                                },
                                color = Color.White,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    Text("Rekaman Tersimpan (${recordings.size}):", color = SpiderColors.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))

                    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(recordings, key = { it.id }) { rec ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(SpiderColors.SurfaceNavy)
                                    .border(1.dp, SpiderColors.BorderSlate, RoundedCornerShape(8.dp))
                                    .padding(8.dp)
                            ) {
                                Text(rec.filename, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                Text("${rec.cameraName} · ${rec.recordMode} · ${rec.sizeBytes / 1024} KB", color = SpiderColors.ElectricBlue, fontSize = 10.sp)
                                Text("SHA-256: ${rec.sha256Hash}", color = SpiderColors.TextSecondary, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                            }
                        }
                    }
                }
            }

            else -> {
                // Incident Response (IR) + Optional Hybrid Server URL
                var title by remember { mutableStateOf("") }
                var desc by remember { mutableStateOf("") }
                Column(modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        placeholder = { Text("Judul Insiden (mis. Kamera Mati / Anomali Lalu Lintas)...", fontSize = 11.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = SpiderColors.ComicAmber,
                            unfocusedBorderColor = SpiderColors.BorderSlate,
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        )
                    )
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = desc,
                        onValueChange = { desc = it },
                        placeholder = { Text("Deskripsi singkat insiden...", fontSize = 11.sp) },
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = SpiderColors.ComicAmber,
                            unfocusedBorderColor = SpiderColors.BorderSlate,
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        )
                    )
                    Spacer(Modifier.height(6.dp))
                    Button(
                        onClick = {
                            if (title.isNotBlank()) {
                                viewModel.reportIncident(title, "HIGH", "CCTV_OPS", desc)
                                title = ""
                                desc = ""
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = SpiderColors.SpiderCrimson),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Icon(Icons.Filled.AddAlert, contentDescription = null, tint = Color.White)
                        Spacer(Modifier.width(6.dp))
                        Text("CATAT INSIDEN KEAMANAN (NIST IR)", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                    }

                    Spacer(Modifier.height(10.dp))
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(incidents, key = { it.id }) { inc ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(SpiderColors.SurfaceNavy)
                                    .border(1.dp, SpiderColors.BorderSlate, RoundedCornerShape(8.dp))
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${inc.severity} · ${inc.title}", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    if (inc.description.isNotBlank()) {
                                        Text(inc.description, color = SpiderColors.TextSecondary, fontSize = 11.sp)
                                    }
                                    Text("${inc.status} · ${inc.timestampIso.take(19)}", color = SpiderColors.ElectricBlue, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                                }
                                if (inc.status != "RESOLVED") {
                                    Button(
                                        onClick = { viewModel.resolveIncident(inc.id) },
                                        colors = ButtonDefaults.buttonColors(containerColor = SpiderColors.EmeraldGreen),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                    ) {
                                        Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = SpiderColors.BgDeep, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Selesai", color = SpiderColors.BgDeep, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
