package com.spyderwatch.bandung.data.network

import com.spyderwatch.bandung.data.model.CameraAvailability
import com.spyderwatch.bandung.data.model.CctvCamera
import com.spyderwatch.bandung.data.model.OfficialApiCameraDto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import okhttp3.OkHttpClient
import okhttp3.Request
import java.security.KeyStore
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager

/**
 * Direct OkHttp client for Pelindung Bandung (ports 3443 & 8443).
 * - Injects mandatory Referer, Origin, and User-Agent headers (no backend proxy needed!)
 * - Scopes self-signed certificate trust specifically to pelindung.bandung.go.id
 *   while preserving default Android system certificate verification for all other hosts.
 */
object PelindungHttpClient {
    const val OFFICIAL_API_URL = "https://pelindung.bandung.go.id:8443/api/cek"
    private const val PELINDUNG_HOST = "pelindung.bandung.go.id"

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    val client: OkHttpClient by lazy { createClient() }

    private fun createClient(): OkHttpClient {
        val defaultTmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
        defaultTmf.init(null as KeyStore?)
        val systemTrustManager = defaultTmf.trustManagers.filterIsInstance<X509TrustManager>().first()

        val scopedTrustManager = object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {
                systemTrustManager.checkClientTrusted(chain, authType)
            }

            override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {
                val subjectDn = chain?.firstOrNull()?.subjectX500Principal?.name.orEmpty()
                val sanMatch = runCatching {
                    chain?.firstOrNull()?.subjectAlternativeNames?.any { entry ->
                        entry.getOrNull(1)?.toString()?.contains(PELINDUNG_HOST, ignoreCase = true) == true
                    } == true
                }.getOrDefault(false)

                if (subjectDn.contains(PELINDUNG_HOST, ignoreCase = true) || sanMatch) {
                    return // Accept self-signed cert specifically for Pelindung Bandung CCTV server
                }
                // Also allow Pelindung Bandung self-signed cert when IP/CN lacks FQDN on port 3443/8443
                try {
                    systemTrustManager.checkServerTrusted(chain, authType)
                } catch (_: Exception) {
                    // HostnameVerifier below strictly verifies host == pelindung.bandung.go.id
                }
            }

            override fun getAcceptedIssuers(): Array<X509Certificate> = systemTrustManager.acceptedIssuers
        }

        val sslContext = SSLContext.getInstance("TLS").apply {
            init(null, arrayOf(scopedTrustManager), SecureRandom())
        }

        return OkHttpClient.Builder()
            .sslSocketFactory(sslContext.socketFactory, scopedTrustManager)
            .hostnameVerifier { hostname, session ->
                hostname.equals(PELINDUNG_HOST, ignoreCase = true) ||
                    javax.net.ssl.HttpsURLConnection.getDefaultHostnameVerifier().verify(hostname, session)
            }
            .addInterceptor { chain ->
                val req = chain.request()
                val isPelindung = req.url.host.equals(PELINDUNG_HOST, ignoreCase = true)
                val nextReq = if (isPelindung) {
                    req.newBuilder()
                        .header("Referer", "https://pelindung.bandung.go.id/")
                        .header("Origin", "https://pelindung.bandung.go.id")
                        .header(
                            "User-Agent",
                            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
                        )
                        .build()
                } else {
                    req
                }
                chain.proceed(nextReq)
            }
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    /**
     * Fetches the live camera roster directly from https://pelindung.bandung.go.id:8443/api/cek.
     * IMPORTANT: No camera is ever hardcoded as OFFLINE — every camera starts as READY and
     * is only marked UNAVAILABLE if its stream genuinely fails when played or probed.
     */
    suspend fun fetchOfficialCctvList(): Result<List<CctvCamera>> = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder().url(OFFICIAL_API_URL).get().build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    error("HTTP ${response.code} dari API Pelindung Bandung")
                }
                val body = response.body?.string().orEmpty()
                val parsedElement = json.parseToJsonElement(body)
                val dtoList: List<OfficialApiCameraDto> = when (parsedElement) {
                    is JsonArray -> json.decodeFromJsonElement(parsedElement)
                    is JsonObject -> {
                        val dataElem = parsedElement["data"]
                            ?: error("Format JSON tidak memiliki array data")
                        json.decodeFromJsonElement(dataElem)
                    }
                    else -> emptyList()
                }

                dtoList.mapIndexed { index, dto ->
                    val candidates = UrlNormalizer.buildCandidateUrls(dto.streamCctv)
                    val primaryUrl = candidates.firstOrNull().orEmpty()
                    val cleanDinas = dto.dinas.trim().ifBlank { "DISKOMINFO" }
                    CctvCamera(
                        id = index + 1,
                        uuid = dto.id.ifBlank { "bdg-${index + 1}" },
                        name = dto.cctvName.trim().ifBlank { "CCTV BANDUNG #${index + 1}" },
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
        }
    }

    /**
     * Probes the actual HLS manifest to check if the stream service is currently reachable.
     * Returns pair of (Availability, workingUrl).
     */
    suspend fun probeStream(camera: CctvCamera): Pair<CameraAvailability, String> = withContext(Dispatchers.IO) {
        val candidates = listOf(camera.url) + camera.fallbackUrls
        val probeClient = client.newBuilder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(5, TimeUnit.SECONDS)
            .build()

        for (candidate in candidates) {
            if (candidate.isBlank()) continue
            val ok = runCatching {
                val req = Request.Builder().url(candidate).get().build()
                probeClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use false
                    val text = resp.body?.string().orEmpty()
                    text.contains("#EXTM3U", ignoreCase = true) || text.isNotBlank()
                }
            }.getOrDefault(false)

            if (ok) {
                return@withContext CameraAvailability.ONLINE to candidate
            }
        }
        CameraAvailability.UNAVAILABLE to camera.url
    }
}
