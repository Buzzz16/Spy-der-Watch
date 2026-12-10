package com.spyderwatch.bandung.ai

import com.spyderwatch.bandung.data.model.CountingLineStats
import com.spyderwatch.bandung.data.model.DetectionBox
import com.spyderwatch.bandung.data.model.VehicleClass

/**
 * 2D Geometry & Directional Line-Crossing Counter.
 * Exact Kotlin port of Vehicle-Detection-System / backend/vision.py:
 * - Counter-clockwise orientation test (ccw)
 * - 2D segment intersection test (segmentsIntersect)
 * - Signed cross product for directional flow (Dir A = Down/Entry, Dir B = Up/Exit)
 * - Zero duplicate counting per trackId
 */
object LineCrossingGeometry {

    fun ccw(ax: Float, ay: Float, bx: Float, by: Float, cx: Float, cy: Float): Boolean {
        return (cy - ay) * (bx - ax) > (by - ay) * (cx - ax)
    }

    fun segmentsIntersect(
        ax: Float, ay: Float,
        bx: Float, by: Float,
        cx: Float, cy: Float,
        dx: Float, dy: Float
    ): Boolean {
        return ccw(ax, ay, cx, cy, dx, dy) != ccw(bx, by, cx, cy, dx, dy) &&
            ccw(ax, ay, bx, by, cx, cy) != ccw(ax, ay, bx, by, dx, dy)
    }

    fun pointSide(px: Float, py: Float, ax: Float, ay: Float, bx: Float, by: Float): Float {
        return (bx - ax) * (py - ay) - (by - ay) * (px - ax)
    }
}

class LineCrossingEngine(
    private val staleTimeoutMs: Long = 45_000L,
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {
    private val lastCenters = mutableMapOf<Int, Pair<Float, Float>>()
    private val lastSeenMs = mutableMapOf<Int, Long>()
    private val countedIds = mutableSetOf<Int>()
    private val dirAIds = mutableSetOf<Int>()
    private val dirBIds = mutableSetOf<Int>()
    private val counts = VehicleClass.entries.associateWith { 0 }.toMutableMap()

    @Synchronized
    fun reset() {
        lastCenters.clear()
        lastSeenMs.clear()
        countedIds.clear()
        dirAIds.clear()
        dirBIds.clear()
        VehicleClass.entries.forEach { counts[it] = 0 }
    }

    @Synchronized
    fun update(
        detections: List<DetectionBox>,
        lineY: Float = 0.55f,
        enabled: Boolean = true
    ): Pair<List<DetectionBox>, CountingLineStats> {
        val clampedY = lineY.coerceIn(0.15f, 0.85f)
        if (!enabled) {
            return detections to CountingLineStats(
                enabled = false,
                lineY = clampedY,
                totalCrossed = countedIds.size,
                dirACount = dirAIds.size,
                dirBCount = dirBIds.size,
                breakdown = counts.toMap()
            )
        }

        val p1x = 0f
        val p1y = clampedY
        val p2x = 1f
        val p2y = clampedY

        val now = clockMs()
        val staleKeys = lastSeenMs.filterValues { now - it > staleTimeoutMs }.keys.toList()
        for (tid in staleKeys) {
            lastCenters.remove(tid)
            lastSeenMs.remove(tid)
        }

        val updatedDetections = detections.map { det ->
            val tid = det.trackId
            if (tid == null) {
                det.copy(isCrossed = false)
            } else {
                val cx = det.centerX
                val cy = det.centerY
                val prev = lastCenters[tid]

                if (prev != null && tid !in countedIds) {
                    val crossed = LineCrossingGeometry.segmentsIntersect(
                        prev.first, prev.second,
                        cx, cy,
                        p1x, p1y,
                        p2x, p2y
                    )
                    if (crossed) {
                        countedIds.add(tid)
                        counts[det.vehicleClass] = (counts[det.vehicleClass] ?: 0) + 1
                        val side = LineCrossingGeometry.pointSide(cx, cy, p1x, p1y, p2x, p2y)
                        if (side >= 0f) {
                            dirAIds.add(tid)
                        } else {
                            dirBIds.add(tid)
                        }
                    }
                }

                lastCenters[tid] = cx to cy
                lastSeenMs[tid] = now
                det.copy(isCrossed = tid in countedIds)
            }
        }

        val stats = CountingLineStats(
            enabled = true,
            lineY = clampedY,
            totalCrossed = countedIds.size,
            dirACount = dirAIds.size,
            dirBCount = dirBIds.size,
            breakdown = counts.toMap()
        )
        return updatedDetections to stats
    }
}
