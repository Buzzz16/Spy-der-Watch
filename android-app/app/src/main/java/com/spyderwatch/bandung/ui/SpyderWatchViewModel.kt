package com.spyderwatch.bandung.ui

import android.app.Application
import android.graphics.Bitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.spyderwatch.bandung.BuildConfig
import com.spyderwatch.bandung.SpyderWatchApp
import com.spyderwatch.bandung.ai.ByteTrackLite
import com.spyderwatch.bandung.ai.LineCrossingEngine
import com.spyderwatch.bandung.ai.VehicleDetector
import com.spyderwatch.bandung.data.local.AuditLogEntity
import com.spyderwatch.bandung.data.local.RecordedMediaEntity
import com.spyderwatch.bandung.data.local.SecurityIncidentEntity
import com.spyderwatch.bandung.data.model.CameraAvailability
import com.spyderwatch.bandung.data.model.CctvCamera
import com.spyderwatch.bandung.data.model.CongestionStatus
import com.spyderwatch.bandung.data.model.CountingLineStats
import com.spyderwatch.bandung.data.model.RecordMode
import com.spyderwatch.bandung.data.model.TrafficAnalysisState
import com.spyderwatch.bandung.data.model.VehicleClass
import com.spyderwatch.bandung.data.update.AppUpdateInfo
import com.spyderwatch.bandung.data.update.AppUpdateManager
import com.spyderwatch.bandung.data.update.SemVerComparator
import com.spyderwatch.bandung.data.update.UpdateCheckResult
import com.spyderwatch.bandung.recorder.CctvVideoRecorder
import com.spyderwatch.bandung.recorder.RecordingResult
import com.spyderwatch.bandung.security.AuditVerificationResult
import com.spyderwatch.bandung.security.SecurityControlItem
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean

enum class CameraListFilter(val label: String) {
    ALL("Semua"),
    FAVORITES("Favorit"),
    LIVE("Live"),
    UNAVAILABLE("Tdk Tersedia")
}

data class SpyderWatchUiState(
    val cameras: List<CctvCamera> = emptyList(),
    val favoriteUuids: Set<String> = emptySet(),
    val activeCamera: CctvCamera? = null,
    val searchQuery: String = "",
    val selectedCorridor: String? = null,
    val selectedFilter: CameraListFilter = CameraListFilter.ALL,
    val isSyncingApi: Boolean = false,
    val syncStatusMessage: String = "Memuat 436 CCTV Bandung...",
    val isBuffering: Boolean = false,
    val streamError: String? = null,
    val isMuted: Boolean = true,
    val isAiEnabled: Boolean = true,
    val showBoundingBoxes: Boolean = true,
    val isCountingLineEnabled: Boolean = true,
    val countingLineY: Float = 0.55f,
    val confThreshold: Float = 0.18f,
    val aiProviderLabel: String = "Memuat Model...",
    val analysis: TrafficAnalysisState = TrafficAnalysisState(),
    val isRecording: Boolean = false,
    val recordMode: RecordMode = RecordMode.AI_HUD,
    val recordingDurationSec: Int = 0,
    val lastRecording: RecordingResult? = null,
    val auditVerification: AuditVerificationResult? = null,
    val verifiedMediaMatch: RecordedMediaEntity? = null,
    val verifiedMediaChecked: Boolean = false,
    val optionalRemoteServerUrl: String = "",
    // In-App GitHub Releases Auto-Updater state
    val currentAppVersion: String = SemVerComparator.cleanVersion(BuildConfig.VERSION_NAME),
    val availableUpdate: AppUpdateInfo? = null,
    val showUpdateDialog: Boolean = false,
    val isCheckingUpdate: Boolean = false,
    val isDownloadingUpdate: Boolean = false,
    val updateDownloadProgress: Float = 0f,
    val updateStatusMessage: String? = null,
    val downloadedApkFile: File? = null
) {
    val filteredCameras: List<CctvCamera>
        get() {
            val q = searchQuery.trim().lowercase()
            val corridor = selectedCorridor?.lowercase()
            return cameras.filter { cam ->
                val tabMatch = when (selectedFilter) {
                    CameraListFilter.ALL -> true
                    CameraListFilter.FAVORITES -> cam.uuid in favoriteUuids
                    CameraListFilter.LIVE -> cam.status == CameraAvailability.ONLINE || cam.status == CameraAvailability.READY
                    CameraListFilter.UNAVAILABLE -> cam.status == CameraAvailability.UNAVAILABLE
                }
                val corridorMatch = corridor == null || cam.name.lowercase().contains(corridor)
                val queryMatch = q.isEmpty() ||
                    cam.name.lowercase().contains(q) ||
                    cam.vendor.lowercase().contains(q) ||
                    cam.dinas.lowercase().contains(q)
                tabMatch && corridorMatch && queryMatch
            }
        }
}

class SpyderWatchViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as SpyderWatchApp
    private val repository = app.cctvRepository
    private val securityManager = app.securityManager

    private val _uiState = MutableStateFlow(SpyderWatchUiState())
    val uiState: StateFlow<SpyderWatchUiState> = _uiState.asStateFlow()

    val recentAuditLogs: StateFlow<List<AuditLogEntity>> = securityManager.recentAuditLogs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val incidents: StateFlow<List<SecurityIncidentEntity>> = securityManager.incidents
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val recordedMedia: StateFlow<List<RecordedMediaEntity>> = securityManager.recordedMedia
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val securityControls: List<SecurityControlItem> = securityManager.getAllSecurityControls()

    private var detector: VehicleDetector? = null
    private val detectorInitStarted = AtomicBoolean(false)
    private val isInferenceBusy = AtomicBoolean(false)
    private val byteTrack = ByteTrackLite()
    private val lineCrossing = LineCrossingEngine()
    private val videoRecorder = CctvVideoRecorder(application)
    private val appUpdateManager = AppUpdateManager(application)
    private var recordingTimerJob: Job? = null

    init {
        observeFavorites()
        loadCamerasInitial()
        warmUpDetectorAsync()
        checkForAppUpdate(silent = true)
    }

    fun checkForAppUpdate(silent: Boolean = false) {
        if (_uiState.value.isCheckingUpdate || _uiState.value.isDownloadingUpdate) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isCheckingUpdate = true,
                    showUpdateDialog = if (silent) it.showUpdateDialog else true,
                    updateStatusMessage = if (silent) null else "Memeriksa rilis terbaru di GitHub..."
                )
            }
            when (val res = appUpdateManager.checkForUpdate(BuildConfig.VERSION_NAME)) {
                is UpdateCheckResult.UpdateAvailable -> {
                    _uiState.update {
                        it.copy(
                            isCheckingUpdate = false,
                            availableUpdate = res.info,
                            showUpdateDialog = true,
                            updateStatusMessage = null
                        )
                    }
                }
                is UpdateCheckResult.UpToDate -> {
                    _uiState.update {
                        it.copy(
                            isCheckingUpdate = false,
                            availableUpdate = null,
                            updateStatusMessage = if (silent) null else "Aplikasi sudah versi terbaru (v${res.currentVersion})"
                        )
                    }
                }
                is UpdateCheckResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isCheckingUpdate = false,
                            updateStatusMessage = if (silent) null else "Gagal cek update: ${res.message}"
                        )
                    }
                }
            }
        }
    }

    fun downloadAndInstallUpdate() {
        val info = _uiState.value.availableUpdate ?: return
        if (_uiState.value.isDownloadingUpdate) return

        // If already downloaded & verified, jump straight to installer
        val cached = _uiState.value.downloadedApkFile
        if (cached != null && cached.exists()) {
            launchInstallerWithMessage(cached)
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isDownloadingUpdate = true,
                    updateDownloadProgress = 0f,
                    updateStatusMessage = "Mengunduh v${info.latestVersion}..."
                )
            }
            val result = appUpdateManager.downloadAndVerifyApk(info) { progress ->
                _uiState.update { it.copy(updateDownloadProgress = progress) }
            }
            result.onSuccess { apkFile ->
                _uiState.update {
                    it.copy(
                        isDownloadingUpdate = false,
                        updateDownloadProgress = 1f,
                        downloadedApkFile = apkFile
                    )
                }
                launchInstallerWithMessage(apkFile)
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isDownloadingUpdate = false,
                        updateStatusMessage = err.message ?: "Gagal mengunduh update"
                    )
                }
            }
        }
    }

    private fun launchInstallerWithMessage(apkFile: File) {
        val launched = runCatching { appUpdateManager.launchApkInstaller(apkFile) }.getOrDefault(false)
        _uiState.update {
            it.copy(
                updateStatusMessage = if (launched) {
                    "APK terverifikasi SHA-256. Ketuk 'Update' pada dialog Android."
                } else {
                    "Aktifkan izin 'Install unknown apps' di Pengaturan, lalu kembali dan ketuk 'Pasang Update'."
                }
            )
        }
    }

    fun dismissUpdateDialog() {
        if (_uiState.value.isDownloadingUpdate) return
        _uiState.update { it.copy(showUpdateDialog = false) }
    }

    private fun observeFavorites() {
        viewModelScope.launch {
            repository.favoriteUuids.collect { favs ->
                _uiState.update { it.copy(favoriteUuids = favs) }
            }
        }
    }

    private fun loadCamerasInitial() {
        viewModelScope.launch {
            // 1. Instant boot from bundled dataset (zero hardcoded OFFLINE!)
            val bundled = runCatching { repository.loadBundledCameras() }.getOrDefault(emptyList())
            if (bundled.isNotEmpty()) {
                _uiState.update { state ->
                    state.copy(
                        cameras = bundled,
                        activeCamera = state.activeCamera ?: bundled.first(),
                        syncStatusMessage = "${bundled.size} CCTV siap (sinkronisasi API resmi...)"
                    )
                }
            }
            // 2. Automatically sync live from https://pelindung.bandung.go.id:8443/api/cek
            syncOfficialApi(silent = true)
            securityManager.recordAuditEvent(
                action = "APP_BOOT",
                resource = "SpyderWatchAndroid",
                details = "cameras_loaded=${_uiState.value.cameras.size}"
            )
        }
    }

    fun syncOfficialApi(silent: Boolean = false) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isSyncingApi = true,
                    syncStatusMessage = if (silent) it.syncStatusMessage else "Menyinkronkan dari pelindung.bandung.go.id:8443..."
                )
            }
            val result = repository.syncFromOfficialApi()
            result.onSuccess { liveList ->
                if (liveList.isNotEmpty()) {
                    _uiState.update { state ->
                        val currentUuid = state.activeCamera?.uuid
                        val matchedActive = liveList.firstOrNull { it.uuid == currentUuid } ?: liveList.first()
                        state.copy(
                            cameras = liveList,
                            activeCamera = matchedActive,
                            isSyncingApi = false,
                            syncStatusMessage = "Live API Tersinkron: ${liveList.size} CCTV resmi"
                        )
                    }
                    securityManager.recordAuditEvent(
                        action = "SYNC_OFFICIAL_API",
                        resource = "pelindung.bandung.go.id:8443/api/cek",
                        details = "synced=${liveList.size}"
                    )
                } else {
                    _uiState.update {
                        it.copy(isSyncingApi = false, syncStatusMessage = "Menggunakan dataset lokal (${it.cameras.size} CCTV)")
                    }
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isSyncingApi = false,
                        syncStatusMessage = "Mode Offline-First (${it.cameras.size} CCTV lokal) · ${err.message?.take(40)}"
                    )
                }
            }
        }
    }

    private fun warmUpDetectorAsync() {
        if (!detectorInitStarted.compareAndSet(false, true)) return
        viewModelScope.launch(Dispatchers.Default) {
            runCatching {
                val det = VehicleDetector(app)
                detector = det
                _uiState.update {
                    it.copy(aiProviderLabel = "ONNX ${det.activeExecutionProvider}")
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(aiProviderLabel = "AI Error: ${err.message?.take(28)}")
                }
            }
        }
    }

    fun selectCamera(camera: CctvCamera) {
        if (_uiState.value.isRecording) {
            stopRecording()
        }
        byteTrack.reset()
        lineCrossing.reset()
        _uiState.update {
            it.copy(
                activeCamera = camera,
                streamError = null,
                isBuffering = true,
                analysis = TrafficAnalysisState(
                    cameraId = camera.id,
                    countingLine = CountingLineStats(
                        enabled = it.isCountingLineEnabled,
                        lineY = it.countingLineY
                    ),
                    isAiActive = it.isAiEnabled
                )
            )
        }
        viewModelScope.launch {
            securityManager.recordAuditEvent(
                action = "SELECT_CAMERA",
                resource = camera.name,
                details = "id=${camera.id};vendor=${camera.vendor}"
            )
        }
    }

    fun onBufferingChanged(buffering: Boolean) {
        _uiState.update { it.copy(isBuffering = buffering) }
    }

    fun onStreamPlaying(camera: CctvCamera) {
        _uiState.update { state ->
            val updatedList = state.cameras.map {
                if (it.uuid == camera.uuid) it.copy(status = CameraAvailability.ONLINE) else it
            }
            val updatedActive = if (state.activeCamera?.uuid == camera.uuid) {
                state.activeCamera.copy(status = CameraAvailability.ONLINE)
            } else {
                state.activeCamera
            }
            state.copy(
                cameras = updatedList,
                activeCamera = updatedActive,
                isBuffering = false,
                streamError = null
            )
        }
    }

    /**
     * Marks a camera UNAVAILABLE ONLY when ExoPlayer genuinely fails on all candidate URLs.
     */
    fun onStreamUnavailable(camera: CctvCamera, reason: String) {
        _uiState.update { state ->
            val updatedList = state.cameras.map {
                if (it.uuid == camera.uuid) it.copy(status = CameraAvailability.UNAVAILABLE) else it
            }
            val updatedActive = if (state.activeCamera?.uuid == camera.uuid) {
                state.activeCamera.copy(status = CameraAvailability.UNAVAILABLE)
            } else {
                state.activeCamera
            }
            state.copy(
                cameras = updatedList,
                activeCamera = updatedActive,
                isBuffering = false,
                streamError = reason
            )
        }
    }

    fun setSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun toggleCorridorChip(corridor: String) {
        _uiState.update {
            it.copy(selectedCorridor = if (it.selectedCorridor == corridor) null else corridor)
        }
    }

    fun setListFilter(filter: CameraListFilter) {
        _uiState.update { it.copy(selectedFilter = filter) }
    }

    fun toggleFavorite(camera: CctvCamera) {
        val isFav = camera.uuid in _uiState.value.favoriteUuids
        viewModelScope.launch {
            repository.toggleFavorite(camera.uuid, isFav)
        }
    }

    fun toggleMuted() {
        _uiState.update { it.copy(isMuted = !it.isMuted) }
    }

    fun toggleAiEnabled() {
        _uiState.update { it.copy(isAiEnabled = !it.isAiEnabled) }
    }

    fun toggleBoundingBoxes() {
        _uiState.update { it.copy(showBoundingBoxes = !it.showBoundingBoxes) }
    }

    fun toggleCountingLine() {
        _uiState.update { it.copy(isCountingLineEnabled = !it.isCountingLineEnabled) }
    }

    fun updateCountingLineY(newY: Float) {
        val clamped = newY.coerceIn(0.20f, 0.85f)
        _uiState.update {
            it.copy(
                countingLineY = clamped,
                analysis = it.analysis.copy(countingLine = it.analysis.countingLine.copy(lineY = clamped))
            )
        }
    }

    fun resetCountingLine() {
        lineCrossing.reset()
        _uiState.update { state ->
            state.copy(
                analysis = state.analysis.copy(
                    countingLine = CountingLineStats(
                        enabled = state.isCountingLineEnabled,
                        lineY = state.countingLineY
                    )
                )
            )
        }
    }

    fun setRecordMode(mode: RecordMode) {
        _uiState.update { it.copy(recordMode = mode) }
    }

    fun setOptionalRemoteServerUrl(url: String) {
        _uiState.update { it.copy(optionalRemoteServerUrl = url.trim()) }
    }

    fun startRecording() {
        val cam = _uiState.value.activeCamera ?: return
        val started = videoRecorder.start(
            cameraName = cam.name,
            mode = _uiState.value.recordMode
        )
        if (started) {
            _uiState.update { it.copy(isRecording = true, recordingDurationSec = 0, lastRecording = null) }
            recordingTimerJob?.cancel()
            recordingTimerJob = viewModelScope.launch {
                while (true) {
                    delay(1000L)
                    _uiState.update { it.copy(recordingDurationSec = it.recordingDurationSec + 1) }
                }
            }
        }
    }

    fun stopRecording() {
        recordingTimerJob?.cancel()
        recordingTimerJob = null
        val camName = _uiState.value.activeCamera?.name ?: "CCTV BANDUNG"
        _uiState.update { it.copy(isRecording = false) }
        viewModelScope.launch {
            val result = videoRecorder.stopAndSave()
            if (result != null) {
                securityManager.registerRecordedMedia(
                    filename = result.filename,
                    cameraName = camName,
                    recordMode = result.mode.label,
                    sizeBytes = result.sizeBytes,
                    sha256Hash = result.sha256Hash,
                    contentUri = result.contentUri
                )
                _uiState.update { it.copy(lastRecording = result) }
            }
        }
    }

    fun dismissRecordingDialog() {
        _uiState.update { it.copy(lastRecording = null) }
    }

    /**
     * Called directly from TextureView frame sampler.
     * Feeds frame to MP4 recorder (if active) and runs On-Device ONNX + ByteTrack + LineCrossing.
     */
    fun onVideoFrameCaptured(frame: Bitmap) {
        val state = _uiState.value

        // 1. Feed hardware MP4 encoder immediately if recording
        if (state.isRecording && videoRecorder.isRecording) {
            viewModelScope.launch(Dispatchers.Default) {
                videoRecorder.encodeFrame(frame, _uiState.value.analysis)
            }
        }

        // 2. Run On-Device Edge AI inference (non-overlapping single flight)
        val activeDetector = detector ?: return
        if (!state.isAiEnabled || !isInferenceBusy.compareAndSet(false, true)) {
            if (!state.isRecording) frame.recycle()
            return
        }

        val camId = state.activeCamera?.id
        val lineY = state.countingLineY
        val countingEnabled = state.isCountingLineEnabled
        val confThresh = state.confThreshold

        viewModelScope.launch(Dispatchers.Default) {
            try {
                val t0 = System.nanoTime()
                val rawDets = activeDetector.detect(frame, confThreshold = confThresh)
                val trackedDets = byteTrack.update(rawDets)
                val (finalDets, lineStats) = lineCrossing.update(
                    detections = trackedDets,
                    lineY = lineY,
                    enabled = countingEnabled
                )
                val elapsedMs = ((System.nanoTime() - t0) / 1_000_000L).coerceAtLeast(1L)
                val fps = 1000f / elapsedMs.toFloat()

                val breakdown = VehicleClass.entries.associateWith { vc ->
                    finalDets.count { it.vehicleClass == vc }
                }
                val total = finalDets.size
                val status = CongestionStatus.classify(total)

                _uiState.update { s ->
                    if (s.activeCamera?.id != camId) s
                    else s.copy(
                        analysis = TrafficAnalysisState(
                            cameraId = camId,
                            totalVehicles = total,
                            breakdown = breakdown,
                            status = status,
                            detections = finalDets,
                            countingLine = lineStats,
                            inferenceMs = elapsedMs,
                            fps = fps,
                            modelName = "best_mobile.onnx",
                            isAiActive = true
                        )
                    )
                }
            } finally {
                if (!_uiState.value.isRecording) {
                    runCatching { frame.recycle() }
                }
                isInferenceBusy.set(false)
            }
        }
    }

    fun verifyAuditChain() {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { securityManager.verifyAuditIntegrity() }
            _uiState.update { it.copy(auditVerification = result) }
        }
    }

    fun verifyMediaHash(sha256: String) {
        viewModelScope.launch {
            val match = withContext(Dispatchers.IO) { securityManager.verifyMediaSha256(sha256) }
            _uiState.update { it.copy(verifiedMediaMatch = match, verifiedMediaChecked = true) }
        }
    }

    fun reportIncident(title: String, severity: String, category: String, description: String) {
        if (title.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            securityManager.reportIncident(title, severity, category, description)
        }
    }

    fun resolveIncident(id: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            securityManager.resolveIncident(id)
        }
    }

    override fun onCleared() {
        super.onCleared()
        recordingTimerJob?.cancel()
        detector?.close()
    }
}
