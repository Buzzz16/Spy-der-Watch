package com.spyderwatch.bandung.ai

import com.spyderwatch.bandung.data.model.DetectionBox
import com.spyderwatch.bandung.data.model.VehicleClass
import kotlin.math.max
import kotlin.math.min

/**
 * Lightweight ByteTrack-inspired Multi-Object Tracker for Android On-Device AI.
 * Features:
 * - Constant-velocity linear motion prediction for smooth frame-to-frame matching
 * - Two-stage ByteTrack association (High-confidence first, then Low-confidence recovery
 *   for partially occluded motorcycles/cars in dense Bandung intersections)
 * - Persistent numeric Track IDs with configurable expiration window
 */
class ByteTrackLite(
    private val highConfThresh: Float = 0.28f,
    private val lowConfThresh: Float = 0.14f,
    private val iouMatchThresh: Float = 0.22f,
    private val maxLostFrames: Int = 15
) {
    private data class TrackState(
        val trackId: Int,
        var vehicleClass: VehicleClass,
        var x1: Float,
        var y1: Float,
        var x2: Float,
        var y2: Float,
        var vx: Float = 0f,
        var vy: Float = 0f,
        var confidence: Float = 0f,
        var lostFrames: Int = 0
    ) {
        fun predictBox(): FloatArray {
            val dx = vx.coerceIn(-0.12f, 0.12f)
            val dy = vy.coerceIn(-0.12f, 0.12f)
            return floatArrayOf(
                (x1 + dx).coerceIn(0f, 1f),
                (y1 + dy).coerceIn(0f, 1f),
                (x2 + dx).coerceIn(0f, 1f),
                (y2 + dy).coerceIn(0f, 1f)
            )
        }

        fun updateFrom(det: DetectionBox) {
            val prevCx = (x1 + x2) * 0.5f
            val prevCy = (y1 + y2) * 0.5f
            val newCx = det.centerX
            val newCy = det.centerY
            // Exponentially smoothed velocity
            vx = vx * 0.4f + (newCx - prevCx) * 0.6f
            vy = vy * 0.4f + (newCy - prevCy) * 0.6f
            x1 = det.x1
            y1 = det.y1
            x2 = det.x2
            y2 = det.y2
            vehicleClass = det.vehicleClass
            confidence = det.confidence
            lostFrames = 0
        }
    }

    private var nextTrackId = 1
    private val tracks = mutableListOf<TrackState>()

    @Synchronized
    fun reset() {
        tracks.clear()
        nextTrackId = 1
    }

    @Synchronized
    fun update(rawDetections: List<DetectionBox>): List<DetectionBox> {
        val highDets = rawDetections.filter { it.confidence >= highConfThresh }
        val lowDets = rawDetections.filter { it.confidence in lowConfThresh..<highConfThresh }

        val predictedBoxes = tracks.associateWith { it.predictBox() }
        val matchedTrackIds = mutableSetOf<Int>()
        val matchedHighIndices = mutableSetOf<Int>()
        val output = mutableListOf<DetectionBox>()

        // Stage 1: Match active tracks against high-confidence detections
        val stage1Pairs = mutableListOf<Triple<TrackState, Int, Float>>()
        for (track in tracks) {
            val pBox = predictedBoxes[track] ?: continue
            highDets.forEachIndexed { idx, det ->
                val iou = computeIoU(pBox[0], pBox[1], pBox[2], pBox[3], det.x1, det.y1, det.x2, det.y2)
                if (iou >= iouMatchThresh) {
                    stage1Pairs.add(Triple(track, idx, iou))
                }
            }
        }
        stage1Pairs.sortByDescending { it.third }

        for ((track, detIdx, _) in stage1Pairs) {
            if (track.trackId in matchedTrackIds || detIdx in matchedHighIndices) continue
            val det = highDets[detIdx]
            track.updateFrom(det)
            matchedTrackIds.add(track.trackId)
            matchedHighIndices.add(detIdx)
            output.add(det.copy(trackId = track.trackId))
        }

        // Stage 2 (ByteTrack): Recover unmatched tracks using low-confidence detections
        val remainingTracks = tracks.filter { it.trackId !in matchedTrackIds }
        val stage2Pairs = mutableListOf<Triple<TrackState, Int, Float>>()
        val matchedLowIndices = mutableSetOf<Int>()

        for (track in remainingTracks) {
            val pBox = predictedBoxes[track] ?: continue
            lowDets.forEachIndexed { idx, det ->
                val iou = computeIoU(pBox[0], pBox[1], pBox[2], pBox[3], det.x1, det.y1, det.x2, det.y2)
                if (iou >= iouMatchThresh) {
                    stage2Pairs.add(Triple(track, idx, iou))
                }
            }
        }
        stage2Pairs.sortByDescending { it.third }

        for ((track, detIdx, _) in stage2Pairs) {
            if (track.trackId in matchedTrackIds || detIdx in matchedLowIndices) continue
            val det = lowDets[detIdx]
            track.updateFrom(det)
            matchedTrackIds.add(track.trackId)
            matchedLowIndices.add(detIdx)
            output.add(det.copy(trackId = track.trackId))
        }

        // Spawn new tracks for unmatched high-confidence detections
        highDets.forEachIndexed { idx, det ->
            if (idx !in matchedHighIndices) {
                val tid = nextTrackId++
                tracks.add(
                    TrackState(
                        trackId = tid,
                        vehicleClass = det.vehicleClass,
                        x1 = det.x1,
                        y1 = det.y1,
                        x2 = det.x2,
                        y2 = det.y2,
                        confidence = det.confidence
                    )
                )
                matchedTrackIds.add(tid)
                output.add(det.copy(trackId = tid))
            }
        }

        // Age unmatched tracks and prune expired tracks
        val iterator = tracks.iterator()
        while (iterator.hasNext()) {
            val t = iterator.next()
            if (t.trackId !in matchedTrackIds) {
                t.lostFrames += 1
                if (t.lostFrames > maxLostFrames) {
                    iterator.remove()
                }
            }
        }

        return output
    }

    companion object {
        fun computeIoU(
            ax1: Float, ay1: Float, ax2: Float, ay2: Float,
            bx1: Float, by1: Float, bx2: Float, by2: Float
        ): Float {
            val interX1 = max(ax1, bx1)
            val interY1 = max(ay1, by1)
            val interX2 = min(ax2, bx2)
            val interY2 = min(ay2, by2)
            val interW = max(0f, interX2 - interX1)
            val interH = max(0f, interY2 - interY1)
            val interArea = interW * interH
            if (interArea <= 0f) return 0f

            val areaA = max(0f, ax2 - ax1) * max(0f, ay2 - ay1)
            val areaB = max(0f, bx2 - bx1) * max(0f, by2 - by1)
            val union = areaA + areaB - interArea
            return if (union > 1e-6f) interArea / union else 0f
        }
    }
}
