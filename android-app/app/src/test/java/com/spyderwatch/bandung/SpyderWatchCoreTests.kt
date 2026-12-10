package com.spyderwatch.bandung

import com.spyderwatch.bandung.ai.ByteTrackLite
import com.spyderwatch.bandung.ai.LineCrossingEngine
import com.spyderwatch.bandung.ai.VehicleDetector
import com.spyderwatch.bandung.data.local.AuditLogEntity
import com.spyderwatch.bandung.data.model.DetectionBox
import com.spyderwatch.bandung.data.model.VehicleClass
import com.spyderwatch.bandung.data.network.UrlNormalizer
import com.spyderwatch.bandung.data.update.SemVerComparator
import com.spyderwatch.bandung.security.AuditChainCrypto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpyderWatchCoreTests {

    @Test
    fun urlNormalizerFixesAllOfficialPelindungQuirks() {
        // 1. Typo https:/ -> https://
        assertEquals(
            "https://pelindung.bandung.go.id:3443/video/HUAWEI/soetakircon.m3u8",
            UrlNormalizer.normalizeStreamUrl("https:/pelindung.bandung.go.id:3443/video/HUAWEI/soetakircon.m3u8")
        )

        // 2. Embedded space generates encoded primary + spaceless fallback
        val spaceCandidates = UrlNormalizer.buildCandidateUrls(
            "https://pelindung.bandung.go.id:3443/video/HIKSVISION/Alunalunujungberung .m3u8"
        )
        assertTrue(spaceCandidates.contains("https://pelindung.bandung.go.id:3443/video/HIKSVISION/Alunalunujungberung%20.m3u8"))
        assertTrue(spaceCandidates.contains("https://pelindung.bandung.go.id:3443/video/HIKSVISION/Alunalunujungberung.m3u8"))

        // 3. Missing :3443 port adds :3443 fallback
        val portCandidates = UrlNormalizer.buildCandidateUrls(
            "https://pelindung.bandung.go.id/video/HUAWEI/Pagarsih.m3u8"
        )
        assertTrue(portCandidates.contains("https://pelindung.bandung.go.id:3443/video/HUAWEI/Pagarsih.m3u8"))

        // 4. .m3u adds .m3u8 fallback
        val m3uCandidates = UrlNormalizer.buildCandidateUrls(
            "https://pelindung.bandung.go.id:3443/video/DISHUB/samsat.m3u"
        )
        assertTrue(m3uCandidates.contains("https://pelindung.bandung.go.id:3443/video/DISHUB/samsat.m3u8"))

        // 5. Coordinate trimming & empty coordinate fallback
        assertEquals(107.61675, UrlNormalizer.parseCoordinate(" 107.61675", 0.0), 0.0001)
        assertEquals(UrlNormalizer.DEFAULT_BANDUNG_LAT, UrlNormalizer.parseCoordinate("", UrlNormalizer.DEFAULT_BANDUNG_LAT), 0.0001)
    }

    @Test
    fun lineCrossingCountsDirectionsWithoutDuplicates() {
        val engine = LineCrossingEngine()

        // Frame 1: Car above line (cy=0.48)
        val (f1, s1) = engine.update(
            listOf(DetectionBox(trackId = 10, vehicleClass = VehicleClass.CAR, confidence = 0.85f, x1 = 0.25f, y1 = 0.45f, x2 = 0.35f, y2 = 0.51f)),
            lineY = 0.55f
        )
        assertEquals(0, s1.totalCrossed)
        assertFalse(f1[0].isCrossed)

        // Frame 2: Car crosses DOWN across y=0.55 -> Dir A
        val (f2, s2) = engine.update(
            listOf(DetectionBox(trackId = 10, vehicleClass = VehicleClass.CAR, confidence = 0.87f, x1 = 0.25f, y1 = 0.55f, x2 = 0.35f, y2 = 0.65f)),
            lineY = 0.55f
        )
        assertEquals(1, s2.totalCrossed)
        assertEquals(1, s2.dirACount)
        assertEquals(0, s2.dirBCount)
        assertEquals(1, s2.breakdown[VehicleClass.CAR])
        assertTrue(f2[0].isCrossed)

        // Frame 3: Same car keeps moving DOWN -> MUST NOT double count
        val (f3, s3) = engine.update(
            listOf(DetectionBox(trackId = 10, vehicleClass = VehicleClass.CAR, confidence = 0.88f, x1 = 0.25f, y1 = 0.66f, x2 = 0.35f, y2 = 0.76f)),
            lineY = 0.55f
        )
        assertEquals(1, s3.totalCrossed)
        assertTrue(f3[0].isCrossed)

        // Frame 4-5: Motorcycle crosses UP across y=0.55 -> Dir B
        engine.update(
            listOf(DetectionBox(trackId = 20, vehicleClass = VehicleClass.MOTORCYCLE, confidence = 0.75f, x1 = 0.70f, y1 = 0.58f, x2 = 0.74f, y2 = 0.66f)),
            lineY = 0.55f
        )
        val (f5, s5) = engine.update(
            listOf(DetectionBox(trackId = 20, vehicleClass = VehicleClass.MOTORCYCLE, confidence = 0.78f, x1 = 0.70f, y1 = 0.44f, x2 = 0.74f, y2 = 0.52f)),
            lineY = 0.55f
        )
        assertEquals(2, s5.totalCrossed)
        assertEquals(1, s5.dirACount)
        assertEquals(1, s5.dirBCount)
        assertEquals(1, s5.breakdown[VehicleClass.MOTORCYCLE])
        assertTrue(f5[0].isCrossed)
    }

    @Test
    fun byteTrackMaintainsPersistentIdsAcrossFramesIncludingLowConfRecovery() {
        val tracker = ByteTrackLite()

        val frame1 = tracker.update(
            listOf(DetectionBox(vehicleClass = VehicleClass.CAR, confidence = 0.82f, x1 = 0.20f, y1 = 0.30f, x2 = 0.34f, y2 = 0.44f))
        )
        assertEquals(1, frame1.size)
        val firstId = frame1[0].trackId
        assertNotNull(firstId)

        // Frame 2: Slightly moved & occluded (lower confidence 0.20 -> recovered in Stage 2!)
        val frame2 = tracker.update(
            listOf(DetectionBox(vehicleClass = VehicleClass.CAR, confidence = 0.20f, x1 = 0.21f, y1 = 0.32f, x2 = 0.35f, y2 = 0.46f))
        )
        assertEquals(1, frame2.size)
        assertEquals(firstId, frame2[0].trackId)
    }

    @Test
    fun yoloOutputDecoderUnpadsAndAppliesNms() {
        // Synthetic [8, 2] YOLO output: two overlapping car boxes (class index 1)
        val output = Array(8) { FloatArray(2) }
        // Anchor 0: cx=320, cy=320, w=128, h=128, car conf=0.90
        output[0][0] = 320f; output[1][0] = 320f; output[2][0] = 128f; output[3][0] = 128f; output[5][0] = 0.90f
        // Anchor 1: overlapping box, car conf=0.60 (should be suppressed by NMS)
        output[0][1] = 324f; output[1][1] = 322f; output[2][1] = 128f; output[3][1] = 128f; output[5][1] = 0.60f

        val decoded = VehicleDetector.decodeYoloOutput(
            output = output,
            confThreshold = 0.25f,
            iouThreshold = 0.45f,
            padX = 0f,
            padY = 0f,
            scale = 1f,
            origWidth = 640,
            origHeight = 640
        )
        assertEquals(1, decoded.size)
        assertEquals(VehicleClass.CAR, decoded[0].vehicleClass)
        assertEquals(0.90f, decoded[0].confidence, 0.001f)
    }

    @Test
    fun auditChainCryptoVerifiesIntegrityAndDetectsTampering() {
        val h1 = AuditChainCrypto.computeRecordHash(
            AuditChainCrypto.GENESIS_HASH, "2026-12-10T00:00:00Z", "APP_BOOT", "App", "op", "SUCCESS", "ok"
        )
        val rec1 = AuditLogEntity(1, "2026-12-10T00:00:00Z", "APP_BOOT", "App", "op", "SUCCESS", "ok", AuditChainCrypto.GENESIS_HASH, h1)

        val h2 = AuditChainCrypto.computeRecordHash(
            h1, "2026-12-10T00:01:00Z", "MEDIA_PROTECT", "vid.mp4", "op", "SUCCESS", "sha"
        )
        val rec2 = AuditLogEntity(2, "2026-12-10T00:01:00Z", "MEDIA_PROTECT", "vid.mp4", "op", "SUCCESS", "sha", h1, h2)

        assertTrue(AuditChainCrypto.verifyChain(listOf(rec1, rec2)))

        // Tamper details on rec1 -> chain must fail verification
        val tampered = rec1.copy(details = "tampered")
        assertFalse(AuditChainCrypto.verifyChain(listOf(tampered, rec2)))
    }

    @Test
    fun semVerComparatorRanksFourLevelVersionsAndComputesMonotonicCode() {
        // Hotfix bump (4th digit)
        assertTrue(SemVerComparator.isNewer("android-v1.2.0.1", "1.2.0.0-debug"))
        // Patch bump beats any hotfix
        assertTrue(SemVerComparator.isNewer("android-v1.2.1.0", "1.2.0.9"))
        // Minor bump beats any patch
        assertTrue(SemVerComparator.isNewer("v1.3.0.0", "1.2.9.9"))
        // Major bump beats any minor
        assertTrue(SemVerComparator.isNewer("android-v2.0.0.0", "1.9.9.9"))
        // Equal versions are NOT newer
        assertFalse(SemVerComparator.isNewer("android-v1.2.0.0", "1.2.0.0-debug"))
        assertFalse(SemVerComparator.isNewer("1.2.0", "1.2.0.0"))

        // Monotonic versionCode formula
        assertEquals(1_000_000, SemVerComparator.computeVersionCode("1.0.0.0"))
        assertEquals(1_000_001, SemVerComparator.computeVersionCode("1.0.0.1"))
        assertEquals(1_000_100, SemVerComparator.computeVersionCode("1.0.1.0"))
        assertEquals(1_020_000, SemVerComparator.computeVersionCode("android-v1.2.0.0"))
        assertEquals(2_000_000, SemVerComparator.computeVersionCode("2.0.0.0"))
    }
}
