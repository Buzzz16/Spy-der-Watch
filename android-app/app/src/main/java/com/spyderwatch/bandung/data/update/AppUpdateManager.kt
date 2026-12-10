package com.spyderwatch.bandung.data.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.spyderwatch.bandung.security.AuditChainCrypto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

@Serializable
data class GitHubReleaseDto(
    @SerialName("tag_name") val tagName: String = "",
    val name: String = "",
    val body: String = "",
    @SerialName("html_url") val htmlUrl: String = "",
    val assets: List<GitHubAssetDto> = emptyList()
)

@Serializable
data class GitHubAssetDto(
    val name: String = "",
    val size: Long = 0L,
    @SerialName("browser_download_url") val downloadUrl: String = ""
)

data class AppUpdateInfo(
    val latestVersion: String,
    val tagName: String,
    val releaseNotes: String,
    val apkName: String,
    val apkDownloadUrl: String,
    val apkSizeBytes: Long,
    val sha256DownloadUrl: String?,
    val releasePageUrl: String
)

sealed class UpdateCheckResult {
    data class UpdateAvailable(val info: AppUpdateInfo) : UpdateCheckResult()
    data class UpToDate(val currentVersion: String) : UpdateCheckResult()
    data class Error(val message: String) : UpdateCheckResult()
}

/**
 * Pure-Kotlin 4-level SemVer parser & comparator (MAJOR.MINOR.PATCH.HOTFIX).
 * Handles tags like "android-v1.2.0.1", "v1.2.0", and local names like "1.2.0.0-debug".
 */
object SemVerComparator {

    fun cleanVersion(raw: String): String {
        val stripped = raw.trim()
            .removePrefix("android-v")
            .removePrefix("android-")
            .removePrefix("v")
            .removePrefix("V")
            .substringBefore("-")
            .substringBefore("+")
        return stripped.trim()
    }

    fun parseSegments(raw: String): IntArray {
        val parts = cleanVersion(raw)
            .split(".")
            .mapNotNull { it.trim().toIntOrNull() }
        return IntArray(4) { idx -> parts.getOrElse(idx) { 0 } }
    }

    /**
     * Returns > 0 if [remote] is newer than [local], 0 if equal, < 0 if older.
     */
    fun compare(remote: String, local: String): Int {
        val r = parseSegments(remote)
        val l = parseSegments(local)
        for (i in 0 until 4) {
            if (r[i] != l[i]) return r[i].compareTo(l[i])
        }
        return 0
    }

    fun isNewer(remote: String, local: String): Boolean = compare(remote, local) > 0

    fun computeVersionCode(raw: String): Int {
        val s = parseSegments(raw)
        return s[0] * 1_000_000 + s[1] * 10_000 + s[2] * 100 + s[3]
    }
}

/**
 * In-App Self-Updater powered by GitHub Releases API.
 * Checks latest release, streams APK download with progress, verifies SHA-256 checksum,
 * and launches Android Package Installer via FileProvider for seamless in-place updates.
 */
class AppUpdateManager(
    private val context: Context,
    private val repoOwner: String = "Buzzz16",
    private val repoName: String = "Spy-der-Watch"
) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    suspend fun checkForUpdate(currentVersionName: String): UpdateCheckResult = withContext(Dispatchers.IO) {
        runCatching {
            val apiUrl = "https://api.github.com/repos/$repoOwner/$repoName/releases/latest"
            val req = Request.Builder()
                .url(apiUrl)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "SpyderWatchBandung-Android/$currentVersionName")
                .build()

            httpClient.newCall(req).execute().use { resp ->
                if (resp.code == 404) {
                    return@withContext UpdateCheckResult.UpToDate(SemVerComparator.cleanVersion(currentVersionName))
                }
                if (!resp.isSuccessful) {
                    return@withContext UpdateCheckResult.Error("GitHub API HTTP ${resp.code}")
                }
                val body = resp.body?.string().orEmpty()
                val release = json.decodeFromString<GitHubReleaseDto>(body)
                val remoteClean = SemVerComparator.cleanVersion(release.tagName)
                val localClean = SemVerComparator.cleanVersion(currentVersionName)

                val apkAsset = release.assets.firstOrNull {
                    it.name.endsWith(".apk", ignoreCase = true)
                }

                if (apkAsset != null && SemVerComparator.isNewer(remoteClean, localClean)) {
                    val shaAsset = release.assets.firstOrNull {
                        it.name.endsWith(".sha256", ignoreCase = true)
                    }
                    UpdateCheckResult.UpdateAvailable(
                        AppUpdateInfo(
                            latestVersion = remoteClean,
                            tagName = release.tagName,
                            releaseNotes = release.body.trim().ifBlank { "Pembaruan fitur & perbaikan bug terbaru." },
                            apkName = apkAsset.name,
                            apkDownloadUrl = apkAsset.downloadUrl,
                            apkSizeBytes = apkAsset.size,
                            sha256DownloadUrl = shaAsset?.downloadUrl,
                            releasePageUrl = release.htmlUrl
                        )
                    )
                } else {
                    UpdateCheckResult.UpToDate(localClean)
                }
            }
        }.getOrElse { err ->
            UpdateCheckResult.Error(err.message ?: "Gagal menghubungi GitHub")
        }
    }

    /**
     * Downloads APK to cacheDir/updates/ with streaming progress and optional SHA-256 verification.
     */
    suspend fun downloadAndVerifyApk(
        info: AppUpdateInfo,
        onProgress: (Float) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val updateDir = File(context.cacheDir, "updates").apply {
                mkdirs()
                // Clean old cached APKs to preserve storage
                listFiles()?.forEach { it.delete() }
            }

            val apkFile = File(updateDir, info.apkName.ifBlank { "Spy-der-Watch-update.apk" })

            val req = Request.Builder()
                .url(info.apkDownloadUrl)
                .header("User-Agent", "SpyderWatchBandung-Android")
                .build()

            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("Gagal mengunduh APK (HTTP ${resp.code})")
                val body = resp.body ?: error("Respons unduhan kosong")
                val totalBytes = if (body.contentLength() > 0) body.contentLength() else info.apkSizeBytes

                body.byteStream().use { input ->
                    FileOutputStream(apkFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        var downloaded = 0L
                        var lastReported = -1
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            if (totalBytes > 0) {
                                val pct = ((downloaded * 100L) / totalBytes).toInt().coerceIn(0, 100)
                                if (pct != lastReported) {
                                    lastReported = pct
                                    onProgress(pct / 100f)
                                }
                            }
                        }
                    }
                }
            }

            // Verify SHA-256 if GitHub Release published a .sha256 asset
            if (!info.sha256DownloadUrl.isNullOrBlank()) {
                val expectedSha = fetchExpectedSha256(info.sha256DownloadUrl)
                if (expectedSha != null) {
                    val actualSha = computeFileSha256(apkFile)
                    if (!actualSha.equals(expectedSha, ignoreCase = true)) {
                        apkFile.delete()
                        error("Verifikasi SHA-256 gagal! File unduhan mungkin rusak.")
                    }
                }
            }

            onProgress(1f)
            apkFile
        }
    }

    private fun fetchExpectedSha256(url: String): String? {
        return runCatching {
            val req = Request.Builder().url(url).get().build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                // Standard sha256sum format: "<64-hex-hash>  filename.apk"
                resp.body?.string()?.trim()?.split(Regex("\\s+"))?.firstOrNull()
                    ?.takeIf { it.length == 64 }
            }
        }.getOrNull()
    }

    private fun computeFileSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { fis ->
            val buf = ByteArray(8192)
            while (true) {
                val read = fis.read(buf)
                if (read <= 0) break
                digest.update(buf, 0, read)
            }
        }
        return AuditChainCrypto.bytesToHex(digest.digest())
    }

    /**
     * Checks unknown-app-install permission on Android 8+ and launches Android Package Installer.
     * Returns true if installer launched, false if user was directed to Settings to enable permission.
     */
    fun launchApkInstaller(apkFile: File): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            val settingsIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(settingsIntent)
            return false
        }

        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(installIntent)
        return true
    }
}
