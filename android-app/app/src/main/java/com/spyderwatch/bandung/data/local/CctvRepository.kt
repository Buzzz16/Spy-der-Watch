package com.spyderwatch.bandung.data.local

import android.content.Context
import com.spyderwatch.bandung.data.model.BundledDatasetDto
import com.spyderwatch.bandung.data.model.CameraAvailability
import com.spyderwatch.bandung.data.model.CctvCamera
import com.spyderwatch.bandung.data.network.PelindungHttpClient
import com.spyderwatch.bandung.data.network.UrlNormalizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

class CctvRepository(
    private val context: Context,
    private val database: SpyderWatchDatabase
) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    val favoriteUuids: Flow<Set<String>> = database.favoriteDao()
        .observeFavoriteUuids()
        .map { it.toSet() }

    /**
     * Loads the bundled 436 Bandung CCTV dataset immediately for instant startup.
     * Note: NEVER hardcodes OFFLINE — every camera begins as READY so the user can
     * attempt playback on all cameras; status only changes if the stream genuinely fails.
     */
    suspend fun loadBundledCameras(): List<CctvCamera> = withContext(Dispatchers.IO) {
        val rawText = context.assets.open("cctv_bandung.json").bufferedReader().use { it.readText() }
        val dataset = json.decodeFromString<BundledDatasetDto>(rawText)
        dataset.data.mapIndexed { idx, dto ->
            val candidates = UrlNormalizer.buildCandidateUrls(dto.url)
            val primaryUrl = candidates.firstOrNull().orEmpty()
            val cleanDinas = dto.dinas.trim().ifBlank { "DISKOMINFO" }
            CctvCamera(
                id = if (dto.id > 0) dto.id else idx + 1,
                uuid = dto.uuid.ifBlank { "bdg-${idx + 1}" },
                name = dto.name.trim(),
                url = primaryUrl,
                fallbackUrls = candidates.drop(1),
                lat = UrlNormalizer.parseCoordinate(dto.lat, UrlNormalizer.DEFAULT_BANDUNG_LAT),
                lng = UrlNormalizer.parseCoordinate(dto.lng, UrlNormalizer.DEFAULT_BANDUNG_LNG),
                dinas = cleanDinas,
                vendor = UrlNormalizer.detectVendor(primaryUrl, cleanDinas),
                status = CameraAvailability.READY
            )
        }.filter { it.url.isNotBlank() }
    }

    /**
     * Syncs the latest camera roster directly from official https://pelindung.bandung.go.id:8443/api/cek.
     */
    suspend fun syncFromOfficialApi(): Result<List<CctvCamera>> {
        return PelindungHttpClient.fetchOfficialCctvList()
    }

    /**
     * Probes an individual stream live to determine whether the service is available right now.
     */
    suspend fun probeCameraLive(camera: CctvCamera): Pair<CameraAvailability, String> {
        return PelindungHttpClient.probeStream(camera)
    }

    suspend fun toggleFavorite(uuid: String, currentlyFavorite: Boolean) {
        if (currentlyFavorite) {
            database.favoriteDao().removeFavorite(uuid)
        } else {
            database.favoriteDao().addFavorite(FavoriteCameraEntity(uuid = uuid))
        }
    }
}
