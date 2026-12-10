package com.spyderwatch.bandung.recorder

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Rect
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.view.Surface
import com.spyderwatch.bandung.data.model.RecordMode
import com.spyderwatch.bandung.data.model.TrafficAnalysisState
import com.spyderwatch.bandung.data.model.VehicleClass
import com.spyderwatch.bandung.security.AuditChainCrypto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class RecordingResult(
    val filename: String,
    val sizeBytes: Long,
    val sha256Hash: String,
    val contentUri: String,
    val durationSec: Int,
    val mode: RecordMode
)

/**
 * Hardware-accelerated H.264 (.mp4) CCTV Recorder using MediaCodec + MediaMuxer.
 * Supports:
 * - CLEAN mode: Pure raw CCTV video frame
 * - AI_HUD mode: Burns live YOLO bounding boxes, counting line, directional stats & timestamp
 * - Automatic export to Android Gallery (Movies/SpyderWatch) + SHA-256 integrity hash
 */
class CctvVideoRecorder(private val context: Context) {

    private var encoder: MediaCodec? = null
    private var inputSurface: Surface? = null
    private var muxer: MediaMuxer? = null
    private var videoTrackIndex: Int = -1
    private var muxerStarted: Boolean = false
    private var tempFile: File? = null
    private var targetFilename: String = ""
    private var recordMode: RecordMode = RecordMode.CLEAN
    private var cameraName: String = "CCTV"
    private var width: Int = 640
    private var height: Int = 360
    private var startTimeMs: Long = 0L

    @Volatile
    var isRecording: Boolean = false
        private set

    private val bufferInfo = MediaCodec.BufferInfo()
    private val boxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3f
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 18f
        isFakeBoldText = true
    }
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(251, 191, 36)
        strokeWidth = 4f
        pathEffect = DashPathEffect(floatArrayOf(14f, 8f), 0f)
    }

    @Synchronized
    fun start(
        cameraName: String,
        mode: RecordMode,
        videoWidth: Int = 640,
        videoHeight: Int = 360
    ): Boolean {
        if (isRecording) return false

        // H.264 encoders require dimensions divisible by 16
        val alignedW = (videoWidth.coerceIn(320, 1280) / 16) * 16
        val alignedH = (videoHeight.coerceIn(240, 720) / 16) * 16
        width = alignedW
        height = alignedH
        this.cameraName = cameraName
        this.recordMode = mode

        val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val safeCam = cameraName.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(30)
        val modeTag = if (mode == RecordMode.CLEAN) "MURNI" else "AI_HUD"
        targetFilename = "REKAMAN_${modeTag}_${safeCam}_${ts}.mp4"

        val outFile = File(context.cacheDir, targetFilename)
        tempFile = outFile

        return runCatching {
            val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, 2_000_000)
                setInteger(MediaFormat.KEY_FRAME_RATE, 15)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 2)
            }

            val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            val surface = codec.createInputSurface()
            codec.start()

            encoder = codec
            inputSurface = surface
            muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            videoTrackIndex = -1
            muxerStarted = false
            startTimeMs = System.currentTimeMillis()
            isRecording = true
            true
        }.getOrElse {
            cleanupQuietly()
            false
        }
    }

    @Synchronized
    fun encodeFrame(frameBitmap: Bitmap, analysis: TrafficAnalysisState?) {
        if (!isRecording) return
        val surface = inputSurface ?: return
        try {
            val canvas: Canvas = surface.lockCanvas(null)
            try {
                canvas.drawColor(Color.BLACK)
                canvas.drawBitmap(frameBitmap, null, Rect(0, 0, width, height), null)

                if (recordMode == RecordMode.AI_HUD) {
                    drawAiHud(canvas, analysis)
                }
            } finally {
                surface.unlockCanvasAndPost(canvas)
            }
            drainEncoder(endOfStream = false)
        } catch (_: Exception) {
            // Skip frame on transient surface lock error
        }
    }

    private fun drawAiHud(canvas: Canvas, analysis: TrafficAnalysisState?) {
        val w = width.toFloat()
        val h = height.toFloat()

        // 1. Counting line
        val lineY = (analysis?.countingLine?.lineY ?: 0.55f) * h
        canvas.drawLine(0f, lineY, w, lineY, linePaint)

        // 2. Bounding boxes
        analysis?.detections?.forEach { det ->
            val left = det.x1 * w
            val top = det.y1 * h
            val right = det.x2 * w
            val bottom = det.y2 * h

            val color = when {
                det.isCrossed -> Color.rgb(16, 185, 129)
                det.vehicleClass == VehicleClass.MOTORCYCLE -> Color.rgb(245, 158, 11)
                det.vehicleClass == VehicleClass.CAR -> Color.rgb(56, 189, 248)
                det.vehicleClass == VehicleClass.BUS -> Color.rgb(52, 211, 153)
                else -> Color.rgb(244, 63, 94)
            }

            boxPaint.color = color
            canvas.drawRect(left, top, right, bottom, boxPaint)

            val tag = buildString {
                append(det.vehicleClass.labelId)
                append(" ")
                append((det.confidence * 100).toInt())
                append("%")
                det.trackId?.let { append(" #$it") }
                if (det.isCrossed) append(" OK")
            }
            textPaint.textSize = 14f
            val tw = textPaint.measureText(tag)
            fillPaint.color = color
            val labelTop = (top - 20f).coerceAtLeast(0f)
            canvas.drawRect(left, labelTop, left + tw + 10f, labelTop + 20f, fillPaint)
            textPaint.color = Color.BLACK
            canvas.drawText(tag, left + 5f, labelTop + 15f, textPaint)
        }

        // 3. Bottom tactical timestamp & counting bar
        fillPaint.color = Color.argb(200, 6, 9, 19)
        canvas.drawRect(0f, h - 32f, w, h, fillPaint)
        textPaint.color = Color.WHITE
        textPaint.textSize = 14f
        val nowStr = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
        val crossed = analysis?.countingLine?.totalCrossed ?: 0
        val status = analysis?.status?.label ?: "LIVE"
        canvas.drawText(
            "REC // ${cameraName.take(22)} // $nowStr // $status // ARUS: $crossed",
            10f,
            h - 10f,
            textPaint
        )
    }

    private fun drainEncoder(endOfStream: Boolean) {
        val codec = encoder ?: return
        val localMuxer = muxer ?: return
        if (endOfStream) {
            runCatching { codec.signalEndOfInputStream() }
        }

        while (true) {
            val outIndex = codec.dequeueOutputBuffer(bufferInfo, if (endOfStream) 10_000L else 0L)
            when {
                outIndex == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                    if (!endOfStream) break
                }
                outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    if (!muxerStarted) {
                        videoTrackIndex = localMuxer.addTrack(codec.outputFormat)
                        localMuxer.start()
                        muxerStarted = true
                    }
                }
                outIndex >= 0 -> {
                    val encodedData = codec.getOutputBuffer(outIndex)
                    if (encodedData != null && bufferInfo.size > 0 && muxerStarted) {
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                            encodedData.position(bufferInfo.offset)
                            encodedData.limit(bufferInfo.offset + bufferInfo.size)
                            localMuxer.writeSampleData(videoTrackIndex, encodedData, bufferInfo)
                        }
                    }
                    codec.releaseOutputBuffer(outIndex, false)
                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        break
                    }
                }
            }
        }
    }

    suspend fun stopAndSave(): RecordingResult? = withContext(Dispatchers.IO) {
        val fileToSave: File?
        val durationSec: Int
        val modeSnapshot: RecordMode
        val filenameSnapshot: String

        synchronized(this@CctvVideoRecorder) {
            if (!isRecording) return@withContext null
            isRecording = false
            durationSec = (((System.currentTimeMillis() - startTimeMs) / 1000L).toInt()).coerceAtLeast(1)
            modeSnapshot = recordMode
            filenameSnapshot = targetFilename
            runCatching { drainEncoder(endOfStream = true) }
            fileToSave = tempFile
            cleanupQuietly()
        }

        val srcFile = fileToSave ?: return@withContext null
        if (!srcFile.exists() || srcFile.length() == 0L) return@withContext null

        val sha256 = computeFileSha256(srcFile)
        val sizeBytes = srcFile.length()
        val savedUri = saveToGallery(srcFile, filenameSnapshot)
        runCatching { srcFile.delete() }

        RecordingResult(
            filename = filenameSnapshot,
            sizeBytes = sizeBytes,
            sha256Hash = sha256,
            contentUri = savedUri.toString(),
            durationSec = durationSec,
            mode = modeSnapshot
        )
    }

    private fun saveToGallery(srcFile: File, filename: String): Uri {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, filename)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/SpyderWatch")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                ?: return Uri.fromFile(srcFile)
            resolver.openOutputStream(uri)?.use { out ->
                FileInputStream(srcFile).use { input -> input.copyTo(out) }
            }
            values.clear()
            values.put(MediaStore.Video.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            uri
        } else {
            val outDir = File(context.getExternalFilesDir(Environment.DIRECTORY_MOVIES), "SpyderWatch")
            outDir.mkdirs()
            val dst = File(outDir, filename)
            srcFile.copyTo(dst, overwrite = true)
            Uri.fromFile(dst)
        }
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

    private fun cleanupQuietly() {
        runCatching { encoder?.stop() }
        runCatching { encoder?.release() }
        runCatching { inputSurface?.release() }
        if (muxerStarted) {
            runCatching { muxer?.stop() }
        }
        runCatching { muxer?.release() }
        encoder = null
        inputSurface = null
        muxer = null
        muxerStarted = false
        videoTrackIndex = -1
    }
}
