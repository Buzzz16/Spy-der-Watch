package com.spyderwatch.bandung.security

import com.spyderwatch.bandung.data.local.AuditLogEntity
import com.spyderwatch.bandung.data.local.RecordedMediaEntity
import com.spyderwatch.bandung.data.local.SecurityIncidentEntity
import com.spyderwatch.bandung.data.local.SpyderWatchDatabase
import kotlinx.coroutines.flow.Flow
import java.security.MessageDigest
import java.time.Instant

data class SecurityControlItem(
    val code: String,
    val name: String,
    val category: String,
    val standard: String,
    val status: String,
    val summary: String
)

data class AuditVerificationResult(
    val valid: Boolean,
    val totalRecords: Int,
    val verifiedAtIso: String,
    val message: String
)

/**
 * Pure-Kotlin SHA-256 hash-chain primitives for NIST SP 800-53 AU (Audit & Accountability).
 * Fully unit-testable on JVM.
 */
object AuditChainCrypto {
    const val GENESIS_HASH = "0000000000000000000000000000000000000000000000000000000000000000"

    fun sha256Hex(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return bytesToHex(bytes)
    }

    fun bytesToHex(bytes: ByteArray): String {
        val sb = StringBuilder(bytes.size * 2)
        for (b in bytes) {
            sb.append(String.format("%02x", b))
        }
        return sb.toString()
    }

    fun computeRecordHash(
        prevHash: String,
        timestampIso: String,
        action: String,
        resource: String,
        actor: String,
        status: String,
        details: String
    ): String {
        val canonical = "$prevHash|$timestampIso|$action|$resource|$actor|$status|$details"
        return sha256Hex(canonical)
    }

    fun verifyChain(recordsAscending: List<AuditLogEntity>): Boolean {
        var expectedPrev = GENESIS_HASH
        for (rec in recordsAscending) {
            if (rec.prevHash != expectedPrev) return false
            val recomputed = computeRecordHash(
                prevHash = rec.prevHash,
                timestampIso = rec.timestampIso,
                action = rec.action,
                resource = rec.resource,
                actor = rec.actor,
                status = rec.status,
                details = rec.details
            )
            if (recomputed != rec.recordHash) return false
            expectedPrev = rec.recordHash
        }
        return true
    }
}

class SecurityGovernanceManager(private val database: SpyderWatchDatabase) {

    val recentAuditLogs: Flow<List<AuditLogEntity>> = database.auditLogDao().observeRecentLogs()
    val incidents: Flow<List<SecurityIncidentEntity>> = database.incidentDao().observeIncidents()
    val recordedMedia: Flow<List<RecordedMediaEntity>> = database.recordedMediaDao().observeRecordings()

    suspend fun recordAuditEvent(
        action: String,
        resource: String,
        actor: String = "mobile-operator",
        status: String = "SUCCESS",
        details: String = ""
    ) {
        val dao = database.auditLogDao()
        val prevHash = dao.getLatestLog()?.recordHash ?: AuditChainCrypto.GENESIS_HASH
        val ts = Instant.now().toString()
        val recordHash = AuditChainCrypto.computeRecordHash(
            prevHash = prevHash,
            timestampIso = ts,
            action = action,
            resource = resource,
            actor = actor,
            status = status,
            details = details
        )
        dao.insert(
            AuditLogEntity(
                timestampIso = ts,
                action = action,
                resource = resource,
                actor = actor,
                status = status,
                details = details,
                prevHash = prevHash,
                recordHash = recordHash
            )
        )
    }

    suspend fun verifyAuditIntegrity(): AuditVerificationResult {
        val all = database.auditLogDao().getAllLogsAscending()
        val ok = AuditChainCrypto.verifyChain(all)
        return AuditVerificationResult(
            valid = ok,
            totalRecords = all.size,
            verifiedAtIso = Instant.now().toString(),
            message = if (ok) {
                "Rantai hash SHA-256 utuh (${all.size} catatan terverifikasi)"
            } else {
                "PERINGATAN: Ditemukan anomali integritas pada rantai log audit!"
            }
        )
    }

    suspend fun registerRecordedMedia(
        filename: String,
        cameraName: String,
        recordMode: String,
        sizeBytes: Long,
        sha256Hash: String,
        contentUri: String
    ) {
        val ts = Instant.now().toString()
        database.recordedMediaDao().insert(
            RecordedMediaEntity(
                filename = filename,
                cameraName = cameraName,
                recordMode = recordMode,
                sizeBytes = sizeBytes,
                sha256Hash = sha256Hash,
                contentUri = contentUri,
                recordedAtIso = ts
            )
        )
        recordAuditEvent(
            action = "MEDIA_PROTECT_RECORDING",
            resource = filename,
            details = "camera=$cameraName;mode=$recordMode;bytes=$sizeBytes;sha256=${sha256Hash.take(16)}..."
        )
    }

    suspend fun verifyMediaSha256(hash: String): RecordedMediaEntity? {
        val clean = hash.trim().lowercase()
        val found = database.recordedMediaDao().findBySha256(clean)
        recordAuditEvent(
            action = "MEDIA_VERIFY_SHA256",
            resource = found?.filename ?: "unknown",
            status = if (found != null) "VERIFIED" else "NOT_FOUND",
            details = "query=${clean.take(16)}..."
        )
        return found
    }

    suspend fun reportIncident(
        title: String,
        severity: String,
        category: String,
        description: String
    ) {
        database.incidentDao().insert(
            SecurityIncidentEntity(
                timestampIso = Instant.now().toString(),
                title = title.trim(),
                severity = severity,
                category = category,
                description = description.trim()
            )
        )
        recordAuditEvent(
            action = "INCIDENT_REPORTED",
            resource = category,
            status = severity,
            details = title.trim()
        )
    }

    suspend fun resolveIncident(id: Long) {
        database.incidentDao().updateStatus(id, "RESOLVED")
        recordAuditEvent(action = "INCIDENT_RESOLVED", resource = "incident#$id")
    }

    /**
     * Complete 17 NIST SP 800-53 / ISO 27001 Security Controls aligned with the Web platform.
     */
    fun getAllSecurityControls(): List<SecurityControlItem> = listOf(
        // Technical Controls (4)
        SecurityControlItem("AC", "Access Control", "Technical", "NIST AC-3", "ACTIVE", "Isolasi sandbox Android & kontrol mode operator lokal"),
        SecurityControlItem("IA", "Identification & Auth", "Technical", "NIST IA-2", "ACTIVE", "Dukungan Android BiometricPrompt / kunci perangkat operator"),
        SecurityControlItem("SC", "System & Comm Protection", "Technical", "NIST SC-8", "ACTIVE", "TLS terisolasi khusus host pelindung.bandung.go.id, blokir cleartext publik"),
        SecurityControlItem("AU", "Audit & Accountability", "Technical", "NIST AU-9", "ACTIVE", "Audit log lokal SQLite dengan rantai hash kriptografi SHA-256"),
        // Operational Controls (9)
        SecurityControlItem("AT", "Awareness & Training", "Operational", "NIST AT-2", "ACTIVE", "Panduan kesadaran keamanan siber operator CCTV mobile"),
        SecurityControlItem("CM", "Configuration Management", "Operational", "NIST CM-2", "ACTIVE", "Version Catalog Gradle & konfigurasi build terkunci di Git"),
        SecurityControlItem("CP", "Contingency Planning", "Operational", "NIST CP-9", "ACTIVE", "Dataset 436 CCTV offline-first + ekspor cadangan log audit"),
        SecurityControlItem("IR", "Incident Response", "Operational", "NIST IR-4", "ACTIVE", "Pelaporan & pelacakan status insiden keamanan langsung di aplikasi"),
        SecurityControlItem("MA", "Maintenance", "Operational", "NIST MA-2", "ACTIVE", "Rilis versi terkontrol & pembaruan otomatis via GitHub Releases"),
        SecurityControlItem("MP", "Media Protection", "Operational", "NIST MP-4", "ACTIVE", "Hashing SHA-256 otomatis & verifikator bukti rekaman .mp4"),
        SecurityControlItem("PE", "Physical & Environmental", "Operational", "NIST PE-6", "ACTIVE", "Pemantauan status jaringan & suhu/beban inferensi perangkat"),
        SecurityControlItem("PS", "Personnel Security", "Operational", "NIST PS-4", "ACTIVE", "Pencatatan identitas aktor operator pada setiap aksi audit"),
        SecurityControlItem("SI", "System & Info Integrity", "Operational", "NIST SI-7", "ACTIVE", "Model AI lokal terverifikasi & proteksi integritas APK (R8/Signing)"),
        // Management Controls (4)
        SecurityControlItem("CA", "Security Assessment", "Management", "NIST CA-2", "ACTIVE", "Uji otomatis JUnit & verifikasi integritas rantai audit satu klik"),
        SecurityControlItem("PL", "Security Planning", "Management", "NIST PL-2", "ACTIVE", "Dokumentasi arsitektur keamanan terpadu pada plan.md & README"),
        SecurityControlItem("RA", "Risk Assessment", "Management", "NIST RA-3", "ACTIVE", "Klasifikasi keparahan insiden (LOW/MEDIUM/HIGH/CRITICAL)"),
        SecurityControlItem("SA", "System Acquisition", "Management", "NIST SA-11", "ACTIVE", "Pipeline CI/CD GitHub Actions reproducible build & signing")
    )
}
