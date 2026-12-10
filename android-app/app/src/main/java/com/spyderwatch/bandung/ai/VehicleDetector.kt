package com.spyderwatch.bandung.ai

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import com.spyderwatch.bandung.data.model.DetectionBox
import com.spyderwatch.bandung.data.model.VehicleClass
import java.io.Closeable
import java.nio.FloatBuffer
import kotlin.math.max
import kotlin.math.min

/**
 * On-Device YOLOv8 Vehicle Detector powered by ONNX Runtime Android.
 * Runs quantized best_mobile.onnx (4 classes: bus, car, motorcycle, truck)
 * with aspect-ratio-preserving 640x640 letterboxing and night-time brightness boost.
 */
class VehicleDetector(
    context: Context,
    private val modelAssetPath: String = "models/best_mobile.onnx"
) : Closeable {

    companion object {
        const val INPUT_SIZE = 640
        private const val NUM_CLASSES = 4
        private const val LETTERBOX_GRAY = 114

        /**
         * Pure-Kotlin YOLOv8 output parser + class-aware NMS (unit-testable on JVM).
         * Expects raw output tensor flattened from shape [1, 8, N] (where 8 = 4 box coords + 4 classes).
         */
        fun decodeYoloOutput(
            output: Array<FloatArray>,
            confThreshold: Float,
            iouThreshold: Float,
            padX: Float,
            padY: Float,
            scale: Float,
            origWidth: Int,
            origHeight: Int
        ): List<DetectionBox> {
            if (output.size < 4 + NUM_CLASSES || origWidth <= 0 || origHeight <= 0 || scale <= 0f) {
                return emptyList()
            }
            val numAnchors = output[0].size
            val candidates = mutableListOf<DetectionBox>()

            for (i in 0 until numAnchors) {
                var bestClassIdx = -1
                var bestScore = confThreshold
                for (c in 0 until NUM_CLASSES) {
                    val score = output[4 + c][i]
                    if (score > bestScore) {
                        bestScore = score
                        bestClassIdx = c
                    }
                }
                if (bestClassIdx < 0) continue

                val vehicleClass = VehicleClass.fromModelIndex(bestClassIdx) ?: continue
                val cx = output[0][i]
                val cy = output[1][i]
                val w = output[2][i]
                val h = output[3][i]

                // Convert from 640x640 letterboxed pixel space back to original normalized [0..1]
                val x1Orig = ((cx - w * 0.5f) - padX) / scale
                val y1Orig = ((cy - h * 0.5f) - padY) / scale
                val x2Orig = ((cx + w * 0.5f) - padX) / scale
                val y2Orig = ((cy + h * 0.5f) - padY) / scale

                val nx1 = (x1Orig / origWidth).coerceIn(0f, 1f)
                val ny1 = (y1Orig / origHeight).coerceIn(0f, 1f)
                val nx2 = (x2Orig / origWidth).coerceIn(0f, 1f)
                val ny2 = (y2Orig / origHeight).coerceIn(0f, 1f)

                if (nx2 - nx1 < 0.005f || ny2 - ny1 < 0.005f) continue

                candidates.add(
                    DetectionBox(
                        vehicleClass = vehicleClass,
                        confidence = bestScore,
                        x1 = nx1,
                        y1 = ny1,
                        x2 = nx2,
                        y2 = ny2
                    )
                )
            }

            return applyNms(candidates, iouThreshold)
        }

        fun applyNms(boxes: List<DetectionBox>, iouThreshold: Float): List<DetectionBox> {
            if (boxes.size <= 1) return boxes
            val sorted = boxes.sortedByDescending { it.confidence }
            val kept = mutableListOf<DetectionBox>()
            val suppressed = BooleanArray(sorted.size)

            for (i in sorted.indices) {
                if (suppressed[i]) continue
                val a = sorted[i]
                kept.add(a)
                for (j in i + 1 until sorted.size) {
                    if (suppressed[j]) continue
                    val b = sorted[j]
                    val iou = ByteTrackLite.computeIoU(a.x1, a.y1, a.x2, a.y2, b.x1, b.y1, b.x2, b.y2)
                    if (iou > iouThreshold) {
                        suppressed[j] = true
                    }
                }
            }
            return kept
        }
    }

    private val ortEnv: OrtEnvironment = OrtEnvironment.getEnvironment()
    private val ortSession: OrtSession
    private val inputName: String

    // Reusable allocations to avoid GC pauses during 10-20 FPS inference
    private val letterboxBitmap: Bitmap = Bitmap.createBitmap(INPUT_SIZE, INPUT_SIZE, Bitmap.Config.ARGB_8888)
    private val letterboxCanvas: Canvas = Canvas(letterboxBitmap)
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val pixelBuffer = IntArray(INPUT_SIZE * INPUT_SIZE)
    private val floatInput = FloatArray(3 * INPUT_SIZE * INPUT_SIZE)

    val activeExecutionProvider: String

    init {
        val modelBytes = context.assets.open(modelAssetPath).use { it.readBytes() }
        val threads = min(4, max(2, Runtime.getRuntime().availableProcessors() / 2))

        val sessionResult = runCatching {
            val opts = OrtSession.SessionOptions().apply {
                setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
                setIntraOpNumThreads(threads)
                runCatching { addNnapi() }
            }
            ortEnv.createSession(modelBytes, opts) to "NNAPI/CPU"
        }.getOrElse {
            val cpuOpts = OrtSession.SessionOptions().apply {
                setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
                setIntraOpNumThreads(threads)
            }
            ortEnv.createSession(modelBytes, cpuOpts) to "CPU/XNNPACK"
        }

        ortSession = sessionResult.first
        activeExecutionProvider = sessionResult.second
        inputName = ortSession.inputNames.first()
    }

    @Synchronized
    fun detect(
        bitmap: Bitmap,
        confThreshold: Float = 0.16f,
        iouThreshold: Float = 0.45f
    ): List<DetectionBox> {
        val origW = bitmap.width
        val origH = bitmap.height
        if (origW <= 0 || origH <= 0) return emptyList()

        // 1. Aspect-ratio-preserving letterbox resize to 640x640
        val scale = min(INPUT_SIZE.toFloat() / origW, INPUT_SIZE.toFloat() / origH)
        val newW = origW * scale
        val newH = origH * scale
        val padX = (INPUT_SIZE - newW) * 0.5f
        val padY = (INPUT_SIZE - newH) * 0.5f

        letterboxCanvas.drawColor(Color.rgb(LETTERBOX_GRAY, LETTERBOX_GRAY, LETTERBOX_GRAY))
        val dstRect = RectF(padX, padY, padX + newW, padY + newH)
        letterboxCanvas.drawBitmap(bitmap, null, dstRect, paint)

        // 2. Extract pixels & compute adaptive night-time brightness gain
        letterboxBitmap.getPixels(pixelBuffer, 0, INPUT_SIZE, 0, 0, INPUT_SIZE, INPUT_SIZE)

        var lumaSum = 0L
        var sampleCount = 0
        var idx = 0
        while (idx < pixelBuffer.size) {
            val px = pixelBuffer[idx]
            val r = (px ushr 16) and 0xFF
            val g = (px ushr 8) and 0xFF
            val b = px and 0xFF
            lumaSum += (r * 3 + g * 6 + b) / 10
            sampleCount++
            idx += 16 // Fast subsampling
        }
        val avgLuma = if (sampleCount > 0) lumaSum.toFloat() / sampleCount else 128f
        val nightGain = if (avgLuma < 72f) 1.38f else 1.0f

        // 3. Fill NCHW FloatArray [1, 3, 640, 640] normalized to [0f..1f]
        val planeSize = INPUT_SIZE * INPUT_SIZE
        val inv255 = nightGain / 255f
        for (i in 0 until planeSize) {
            val px = pixelBuffer[i]
            floatInput[i] = min(1f, ((px ushr 16) and 0xFF) * inv255)
            floatInput[planeSize + i] = min(1f, ((px ushr 8) and 0xFF) * inv255)
            floatInput[planeSize * 2 + i] = min(1f, (px and 0xFF) * inv255)
        }

        // 4. Execute ONNX Runtime inference
        val shape = longArrayOf(1, 3, INPUT_SIZE.toLong(), INPUT_SIZE.toLong())
        OnnxTensor.createTensor(ortEnv, FloatBuffer.wrap(floatInput), shape).use { inputTensor ->
            ortSession.run(mapOf(inputName to inputTensor)).use { result ->
                @Suppress("UNCHECKED_CAST")
                val rawBatch = result[0].value as Array<Array<FloatArray>>
                return decodeYoloOutput(
                    output = rawBatch[0],
                    confThreshold = confThreshold,
                    iouThreshold = iouThreshold,
                    padX = padX,
                    padY = padY,
                    scale = scale,
                    origWidth = origW,
                    origHeight = origH
                )
            }
        }
    }

    override fun close() {
        runCatching { ortSession.close() }
        runCatching { letterboxBitmap.recycle() }
    }
}
