package com.spyderwatch.bandung.data.network

object UrlNormalizer {
    const val DEFAULT_BANDUNG_LAT = -6.9175
    const val DEFAULT_BANDUNG_LNG = 107.6191

    /**
     * Fixes malformed URLs returned by Pelindung Bandung official API:
     * - Missing second slash: "https:/pelindung..." -> "https://pelindung..."
     * - Embedded spaces before extension: "Alunalunujungberung .m3u8" -> "...%20.m3u8"
     */
    fun normalizeStreamUrl(rawUrl: String): String {
        var url = rawUrl.trim()
        if (url.startsWith("https:/") && !url.startsWith("https://")) {
            url = url.replaceFirst("https:/", "https://")
        } else if (url.startsWith("http:/") && !url.startsWith("http://")) {
            url = url.replaceFirst("http:/", "http://")
        }
        return url.replace(" ", "%20")
    }

    /**
     * Builds ordered candidate URLs so cameras with API quirks (spaces, missing :3443, .m3u)
     * still connect whenever the upstream server has the stream available.
     */
    fun buildCandidateUrls(rawUrl: String): List<String> {
        val primary = normalizeStreamUrl(rawUrl)
        if (primary.isBlank()) return emptyList()

        val candidates = linkedSetOf(primary)

        // Fallback 1: remove spaces altogether (e.g., "Alunalunujungberung .m3u8" -> "Alunalunujungberung.m3u8")
        if (primary.contains("%20")) {
            candidates.add(primary.replace("%20", ""))
        }

        // Fallback 2: add :3443 if Pelindung URL omitted the streaming port
        if (primary.startsWith("https://pelindung.bandung.go.id/")) {
            candidates.add(
                primary.replaceFirst(
                    "https://pelindung.bandung.go.id/",
                    "https://pelindung.bandung.go.id:3443/"
                )
            )
        }

        // Fallback 3: .m3u -> .m3u8 (e.g., samsat.m3u)
        if (primary.endsWith(".m3u", ignoreCase = true)) {
            candidates.add("${primary}8")
        }

        return candidates.toList()
    }

    fun parseCoordinate(raw: String?, fallback: Double): Double {
        val cleaned = raw?.trim().orEmpty()
        if (cleaned.isEmpty()) return fallback
        return cleaned.toDoubleOrNull()?.takeIf { it.isFinite() && it != 0.0 } ?: fallback
    }

    fun detectVendor(url: String, dinas: String): String {
        val upper = url.uppercase()
        return when {
            "/DAHUA/" in upper -> "DAHUA"
            "/HIKSVISION/" in upper || "/HIKVISION/" in upper -> "HIKVISION"
            "/HUAWEI/" in upper -> "HUAWEI"
            "/DISHUB/" in upper -> "DISHUB"
            "/DPKP3/" in upper -> "DPKP3"
            "/DPU/" in upper -> "DSDABM"
            else -> dinas.trim().ifBlank { "DISKOMINFO" }.uppercase()
        }
    }
}
