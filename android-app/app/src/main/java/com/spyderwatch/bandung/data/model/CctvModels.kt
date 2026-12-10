package com.spyderwatch.bandung.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

enum class CameraAvailability(val label: String) {
    READY("SIAP"),
    ONLINE("LIVE"),
    CHECKING("CEK..."),
    UNAVAILABLE("TIDAK TERSEDIA")
}

data class CctvCamera(
    val id: Int,
    val uuid: String,
    val name: String,
    val url: String,
    val fallbackUrls: List<String>,
    val lat: Double,
    val lng: Double,
    val dinas: String,
    val vendor: String,
    val status: CameraAvailability = CameraAvailability.READY
)

@Serializable
data class OfficialApiCameraDto(
    val id: String = "",
    @SerialName("cctv_name") val cctvName: String = "",
    val lat: String = "",
    val lng: String = "",
    @SerialName("stream_cctv") val streamCctv: String = "",
    val dinas: String = "DISKOMINFO"
)

@Serializable
data class BundledDatasetDto(
    val title: String = "",
    @SerialName("total_cameras") val totalCameras: Int = 0,
    val data: List<BundledCameraDto> = emptyList()
)

@Serializable
data class BundledCameraDto(
    val id: Int = 0,
    val uuid: String = "",
    val name: String = "",
    val url: String = "",
    val lat: String = "",
    val lng: String = "",
    val dinas: String = "DISKOMINFO",
    val status: String = "READY"
)

enum class VehicleClass(
    val modelIndex: Int,
    val key: String,
    val labelId: String
) {
    BUS(0, "bus", "Bus"),
    CAR(1, "car", "Mobil"),
    MOTORCYCLE(2, "motorcycle", "Motor"),
    TRUCK(3, "truck", "Truk");

    companion object {
        fun fromModelIndex(index: Int): VehicleClass? = entries.firstOrNull { it.modelIndex == index }
    }
}

enum class CongestionStatus(val label: String) {
    KOSONG("Kosong"),
    NORMAL("Normal"),
    MACET("Macet");

    companion object {
        fun classify(totalVehicles: Int): CongestionStatus = when {
            totalVehicles <= 5 -> KOSONG
            totalVehicles <= 15 -> NORMAL
            else -> MACET
        }
    }
}

data class DetectionBox(
    val trackId: Int? = null,
    val vehicleClass: VehicleClass,
    val confidence: Float,
    /** Normalized [0f..1f] coordinates relative to the video frame */
    val x1: Float,
    val y1: Float,
    val x2: Float,
    val y2: Float,
    val isCrossed: Boolean = false
) {
    val centerX: Float get() = (x1 + x2) * 0.5f
    val centerY: Float get() = (y1 + y2) * 0.5f
}

data class CountingLineStats(
    val enabled: Boolean = true,
    val lineY: Float = 0.55f,
    val totalCrossed: Int = 0,
    val dirACount: Int = 0,
    val dirBCount: Int = 0,
    val breakdown: Map<VehicleClass, Int> = VehicleClass.entries.associateWith { 0 }
)

data class TrafficAnalysisState(
    val cameraId: Int? = null,
    val totalVehicles: Int = 0,
    val breakdown: Map<VehicleClass, Int> = VehicleClass.entries.associateWith { 0 },
    val status: CongestionStatus = CongestionStatus.KOSONG,
    val detections: List<DetectionBox> = emptyList(),
    val countingLine: CountingLineStats = CountingLineStats(),
    val inferenceMs: Long = 0L,
    val fps: Float = 0f,
    val modelName: String = "best_mobile.onnx",
    val isAiActive: Boolean = true
)

enum class RecordMode(val label: String) {
    CLEAN("Murni"),
    AI_HUD("AI + HUD")
}
