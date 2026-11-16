<script setup lang="ts">
import { ref, computed, onMounted, watch } from 'vue'
import {
  X,
  Shield,
  ShieldCheck,
  ShieldAlert,
  Lock,
  Unlock,
  Key,
  Fingerprint,
  Activity,
  Server,
  FileText,
  Download,
  CheckCircle2,
  AlertTriangle,
  AlertCircle,
  RefreshCw,
  Eye,
  UserCheck,
  Users,
  HardDrive,
  Database,
  Wifi,
  Cpu,
  FileCheck,
  Layers,
  Award,
  ClipboardCheck,
  Sliders,
  Play,
  Terminal,
  HelpCircle,
  ChevronRight,
  Hash,
  Zap,
  Check,
  Copy,
  Flame,
  BatteryCharging,
  Thermometer
} from 'lucide-vue-next'
import { useCctvStore } from '@/stores/cctvStore'
import SpiderOrnaments from '@/components/SpiderOrnaments.vue'
import type {
  SecurityRole,
  AuditEvent,
  SecurityIncident,
  RiskItem,
  VendorItem,
  SystemIntegrityResult,
  AuditVerificationResult,
  BackupResult
} from '@/types/security'

const store = useCctvStore()

// Active Top Category Tab
type SecurityCategoryTab = 'technical' | 'operational' | 'management'
const activeTab = ref<SecurityCategoryTab>('technical')

// Sub-navigation active section within tabs
const activeTechSub = ref<'ac' | 'ia' | 'sc' | 'au'>('ac')
const activeOperSub = ref<'at' | 'cm' | 'cp' | 'ir' | 'ma' | 'mp' | 'pe' | 'ps' | 'si'>('at')
const activeMgmtSub = ref<'ca' | 'pl' | 'ra' | 'sa'>('ca')

// Loading states
const isLoadingData = ref<boolean>(false)
const isVerifyingAudit = ref<boolean>(false)
const auditVerificationResult = ref<AuditVerificationResult | null>(null)
const isCreatingBackup = ref<boolean>(false)
const backupResult = ref<BackupResult | null>(null)
const isCheckingIntegrity = ref<boolean>(false)
const integrityResult = ref<SystemIntegrityResult | null>(null)

// Audit Log trail state
const auditLogs = ref<AuditEvent[]>([])
const auditFilterAction = ref<string>('all')
const auditFilterStatus = ref<string>('all')

// Incidents & Governance state
const incidents = ref<SecurityIncident[]>([])
const governanceData = ref<any>(null)
const isMaintenanceToggling = ref<boolean>(false)
const maintenanceState = ref<{ enabled: boolean; reason: string }>({ enabled: false, reason: '' })

// Media Protection Verifier state
const mediaHashInput = ref<string>('')
const mediaVerifyResult = ref<{ verified: boolean; match?: AuditEvent; message: string } | null>(null)
const isVerifyingMedia = ref<boolean>(false)

// Incident simulation state
const isSimulatingIncident = ref<boolean>(false)
const simulationSuccessMessage = ref<string | null>(null)

// Awareness & Training Quiz State
const quizCurrentQuestion = ref<number>(0)
const quizAnswers = ref<number[]>([-1, -1, -1])
const quizSubmitted = ref<boolean>(false)
const quizScore = ref<number>(0)

const quizQuestions = [
  {
    q: '1. Seorang staf menerima email mengatasnamakan Diskominfo meminta kredensial akun CCTV stream. Tindakan apa yang paling tepat?',
    options: [
      'Langsung berikan password untuk mempercepat koordinasi operasional',
      'Verifikasi identitas pengirim melalui saluran resmi (Out-of-band) dan laporkan ke CSIRT sebagai potensi Phishing (AT-2)',
      'Balas email tersebut dengan password sementara',
      'Abaikan saja tanpa melaporkan'
    ],
    correct: 1
  },
  {
    q: '2. Mengapa rekaman CCTV yang dijadikan barang bukti harus diverifikasi dengan hash kriptografis SHA-256 (MP-3)?',
    options: [
      'Agar ukuran berkas video menjadi lebih kecil',
      'Untuk memastikan integritas video tidak diubah, dipotong, atau direkayasa sejak waktu perekaman (Chain of Custody)',
      'Agar video dapat diputar di semua pemutar media jadul',
      'Hanya sebagai formalitas administrasi'
    ],
    correct: 1
  },
  {
    q: '3. Prinsip Least Privilege (AC-6) dalam tata kelola CCTV Bandung berarti:',
    options: [
      'Semua pengguna diberi hak akses Administrator agar tidak terhambat',
      'Setiap pengguna hanya diberikan hak akses minimum yang benar-benar dibutuhkan untuk menjalankan tugasnya',
      'Hanya kepala dinas yang boleh melihat CCTV',
      'Akses diberikan secara acak setiap hari'
    ],
    correct: 1
  }
]

// Fetch all security data
async function loadAllSecurityData() {
  isLoadingData.value = true
  try {
    const [auditRes, incRes, govRes, intRes] = await Promise.all([
      fetch('/api/security/audit-logs?limit=50').then(r => r.json()).catch(() => ({ logs: [] })),
      fetch('/api/security/incidents').then(r => r.json()).catch(() => []),
      fetch('/api/security/governance').then(r => r.json()).catch(() => null),
      fetch('/api/security/integrity').then(r => r.json()).catch(() => null)
    ])

    if (auditRes?.logs) auditLogs.value = auditRes.logs
    if (Array.isArray(incRes)) {
      incidents.value = incRes
    } else if (incRes?.incidents) {
      incidents.value = incRes.incidents
    }
    if (govRes) {
      governanceData.value = govRes
      maintenanceState.value = {
        enabled: govRes.maintenance_mode || false,
        reason: 'Pemeliharaan rutin keamanan server'
      }
    }
    if (intRes) integrityResult.value = intRes
  } catch (err) {
    console.error('Failed to load security data:', err)
  } finally {
    isLoadingData.value = false
  }
}

// Verify Audit Trail Integrity
async function triggerAuditVerification() {
  isVerifyingAudit.value = true
  auditVerificationResult.value = null
  try {
    const res = await fetch('/api/security/audit-logs/verify', { method: 'POST' })
    const data: AuditVerificationResult = await res.json()
    auditVerificationResult.value = data
    store.logSecurityEvent('AUDIT_LOG_VERIFY', {
      valid: data.status === 'VALID' || data.valid,
      total_records: data.total_records || data.total_events
    }, 'SUCCESS')
  } catch (err) {
    console.error(err)
  } finally {
    isVerifyingAudit.value = false
  }
}

// Create Backup
async function triggerCreateBackup() {
  isCreatingBackup.value = true
  backupResult.value = null
  try {
    const res = await fetch('/api/security/backup', { method: 'POST' })
    const data = await res.json()
    backupResult.value = data
    store.logSecurityEvent('CONTINGENCY_BACKUP_GENERATE', { file: data.backup_file, sha256: data.sha256_manifest }, 'SUCCESS')
  } catch (err) {
    console.error(err)
  } finally {
    isCreatingBackup.value = false
  }
}

// Check System Integrity
async function triggerIntegrityCheck() {
  isCheckingIntegrity.value = true
  try {
    const res = await fetch('/api/security/integrity')
    const data = await res.json()
    integrityResult.value = data
    store.logSecurityEvent('SYSTEM_INTEGRITY_CHECK', { status: data.status }, 'SUCCESS')
  } catch (err) {
    console.error(err)
  } finally {
    isCheckingIntegrity.value = false
  }
}

// Toggle Maintenance Mode
async function toggleMaintenanceMode() {
  isMaintenanceToggling.value = true
  const nextMode = !maintenanceState.value.enabled
  try {
    const res = await fetch('/api/security/maintenance', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        enabled: nextMode,
        reason: nextMode ? 'Audit investigasi & patch sistem keamanan' : 'Sistem beroperasi normal'
      })
    })
    const data = await res.json()
    maintenanceState.value.enabled = data.maintenance_mode
    maintenanceState.value.reason = data.reason
    store.logSecurityEvent('MAINTENANCE_MODE_TOGGLE', { enabled: nextMode }, 'SUCCESS')
  } catch (err) {
    console.error(err)
  } finally {
    isMaintenanceToggling.value = false
  }
}

// Verify Media Hash (MP)
async function verifyMediaProtectionHash() {
  if (!mediaHashInput.value.trim()) return
  isVerifyingMedia.value = true
  mediaVerifyResult.value = null
  try {
    const res = await fetch('/api/security/media-verify', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ sha256_hash: mediaHashInput.value.trim() })
    })
    const data = await res.json()
    mediaVerifyResult.value = data
    store.logSecurityEvent('MEDIA_PROTECT_VERIFY_QUERY', {
      query_hash: mediaHashInput.value.trim(),
      verified: data.verified
    }, data.verified ? 'SUCCESS' : 'WARNING')
  } catch (err) {
    console.error(err)
  } finally {
    isVerifyingMedia.value = false
  }
}

// Simulate Incident
async function simulateSecurityIncident(scenario: 'BRUTE_FORCE' | 'STREAM_MITM' | 'TAMPER_SENSOR') {
  isSimulatingIncident.value = true
  simulationSuccessMessage.value = null
  const payload = {
    title: scenario === 'BRUTE_FORCE'
      ? 'Percobaan Brute Force Login Terdeteksi dari IP Tidak Dikenal'
      : scenario === 'STREAM_MITM'
      ? 'Anomali Sertifikat TLS Stream RTSP (Potensi MITM)'
      : 'Sensor Penutup Tiang CCTV Terbuka di Titik Braga',
    type: scenario,
    severity: scenario === 'BRUTE_FORCE' ? 'MEDIUM' : scenario === 'STREAM_MITM' ? 'HIGH' : 'LOW',
    description: `Simulasi uji respon insiden IR-4 untuk skenario ${scenario}. Tim CSIRT Bandung diaktifkan.`,
    reported_by: store.currentUserSession?.username || 'admin',
    containment: 'IP diblokir otomatis oleh firewall SC-7 & log forensik disimpan.'
  }

  try {
    const res = await fetch('/api/security/incidents', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(payload)
    })
    const data = await res.json()
    if (data.incident) {
      incidents.value.unshift(data.incident)
      simulationSuccessMessage.value = `Insiden [${data.incident.id}] berhasil disimulasikan & didaftarkan ke Incident Register.`
      store.logSecurityEvent('SIMULATE_INCIDENT', { incident_id: data.incident.id, type: scenario }, 'WARNING')
    }
  } catch (err) {
    console.error(err)
  } finally {
    isSimulatingIncident.value = false
  }
}

// Awareness Quiz Submission
function submitQuiz() {
  let score = 0
  for (let i = 0; i < quizQuestions.length; i++) {
    if (quizAnswers.value[i] === quizQuestions[i].correct) {
      score++
    }
  }
  quizScore.value = score
  quizSubmitted.value = true
  store.logSecurityEvent('AWARENESS_QUIZ_COMPLETED', { score, total: quizQuestions.length, passed: score >= 2 }, 'SUCCESS')
}

function resetQuiz() {
  quizAnswers.value = [-1, -1, -1]
  quizSubmitted.value = false
  quizScore.value = 0
}

// Filtered Audit Logs
const filteredAuditLogs = computed(() => {
  return auditLogs.value.filter(log => {
    if (auditFilterAction.value !== 'all' && log.action !== auditFilterAction.value) return false
    if (auditFilterStatus.value !== 'all' && log.status !== auditFilterStatus.value) return false
    return true
  })
})

// Export Audit Logs as JSON
function exportAuditLogsJson() {
  const blob = new Blob([JSON.stringify(auditLogs.value, null, 2)], { type: 'application/json' })
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url
  a.download = `AUDIT_LOG_BANDUNG_CCTV_${new Date().toISOString().slice(0, 10)}.json`
  a.click()
  URL.revokeObjectURL(url)
  store.logSecurityEvent('AUDIT_LOG_EXPORT', { format: 'JSON', count: auditLogs.value.length }, 'SUCCESS')
}

// Initial fetch on mount or when modal opened
watch(() => store.isSecurityModalOpen, (isOpen) => {
  if (isOpen) {
    loadAllSecurityData()
  }
})

onMounted(() => {
  if (store.isSecurityModalOpen) {
    loadAllSecurityData()
  }
})

function closeModal() {
  store.isSecurityModalOpen = false
}
</script>

<template>
  <div
    v-if="store.isSecurityModalOpen"
    class="fixed inset-0 z-50 flex items-center justify-center p-2 sm:p-4 bg-black/85 backdrop-blur-md overflow-y-auto"
    role="dialog"
    aria-modal="true"
    aria-labelledby="security-center-title"
    @click.self="closeModal"
  >
    <div
      class="comic-panel w-full max-w-6xl max-h-[92vh] rounded-xl overflow-hidden bg-[#090d16] border-2 border-[#e11d48] shadow-comic-lg text-slate-100 flex flex-col my-auto animate-in fade-in zoom-in-95 duration-150"
    >
      <!-- MODAL HEADER: Governance Brand & Status -->
      <div class="px-4 py-3 bg-gradient-to-r from-[#1e1b4b] via-[#0f172a] to-[#1e1b4b] border-b-2 border-black flex flex-wrap items-center justify-between gap-3">
        <div class="flex items-center gap-3">
          <div class="p-2 rounded-lg bg-[#e11d48] text-white border-2 border-black shadow-comic-sm">
            <ShieldCheck class="w-6 h-6" />
          </div>
          <div>
            <div class="flex items-center gap-2">
              <h2 id="security-center-title" class="font-display font-extrabold text-base sm:text-lg uppercase tracking-wider text-white">
                Pusat Tata Kelola Keamanan Siber & Kontrol Sistem
              </h2>
              <span class="px-2 py-0.5 rounded-full text-[10px] font-mono font-bold bg-emerald-500/20 text-emerald-300 border border-emerald-500/40">
                NIST SP 800-53 / ISO 27001
              </span>
            </div>
            <p class="text-[11px] font-mono text-slate-400">
              Sistem Pengawasan CCTV AI Kota Bandung &bull; Otoritas: Diskominfo & CSIRT Bandung
            </p>
          </div>
        </div>

        <div class="flex items-center gap-2">
          <!-- Compliance Score Badge -->
          <div class="hidden sm:flex items-center gap-1.5 px-2.5 py-1 rounded bg-[#060913] border border-[#1e293b] text-xs font-mono">
            <Award class="w-4 h-4 text-amber-400" />
            <span class="text-slate-400">Kepatuhan:</span>
            <span class="font-bold text-emerald-400">96.4%</span>
          </div>

          <!-- Close Modal -->
          <button
            type="button"
            aria-label="Tutup Pusat Kontrol Keamanan"
            class="p-1.5 rounded-lg bg-[#060913] hover:bg-rose-600 text-slate-300 hover:text-white border border-black transition-colors"
            @click="closeModal"
          >
            <X class="w-5 h-5" />
          </button>
        </div>
      </div>

      <!-- CATEGORY TABS (3 Core Pillars from User Prompt) -->
      <div class="px-4 py-2 bg-[#060913] border-b border-[#1e293b] flex flex-wrap items-center justify-between gap-2">
        <div class="flex items-center gap-1.5 overflow-x-auto py-1">
          <button
            type="button"
            class="px-3.5 py-1.5 rounded-lg font-display font-bold text-xs uppercase tracking-wider transition-all border border-black flex items-center gap-2"
            :class="activeTab === 'technical' ? 'bg-[#e11d48] text-white shadow-comic-sm' : 'bg-[#111c35] text-slate-300 hover:text-white hover:bg-[#1e293b]'"
            @click="activeTab = 'technical'"
          >
            <Lock class="w-3.5 h-3.5" />
            <span>1. Kontrol Teknis (Technical)</span>
            <span class="px-1.5 py-0.2 rounded bg-black/40 text-[10px] font-mono">AC, IA, SC, AU</span>
          </button>

          <button
            type="button"
            class="px-3.5 py-1.5 rounded-lg font-display font-bold text-xs uppercase tracking-wider transition-all border border-black flex items-center gap-2"
            :class="activeTab === 'operational' ? 'bg-[#0284c7] text-white shadow-comic-sm' : 'bg-[#111c35] text-slate-300 hover:text-white hover:bg-[#1e293b]'"
            @click="activeTab = 'operational'"
          >
            <Activity class="w-3.5 h-3.5" />
            <span>2. Kontrol Operasional (Operational)</span>
            <span class="px-1.5 py-0.2 rounded bg-black/40 text-[10px] font-mono">9 Modul</span>
          </button>

          <button
            type="button"
            class="px-3.5 py-1.5 rounded-lg font-display font-bold text-xs uppercase tracking-wider transition-all border border-black flex items-center gap-2"
            :class="activeTab === 'management' ? 'bg-[#d97706] text-white shadow-comic-sm' : 'bg-[#111c35] text-slate-300 hover:text-white hover:bg-[#1e293b]'"
            @click="activeTab = 'management'"
          >
            <FileText class="w-3.5 h-3.5" />
            <span>3. Kontrol Manajemen (Management)</span>
            <span class="px-1.5 py-0.2 rounded bg-black/40 text-[10px] font-mono">CA, PL, RA, SA</span>
          </button>
        </div>

        <!-- Role Simulator Switcher -->
        <div class="flex items-center gap-2 text-xs font-mono">
          <span class="text-slate-400 hidden md:inline">Simulasi Role Akun:</span>
          <select
            :value="store.currentUserRole"
            class="bg-[#111c35] border border-[#38bdf8]/40 rounded px-2.5 py-1 text-sky-300 font-bold text-xs focus:outline-none"
            @change="(e) => store.switchUserRole((e.target as HTMLSelectElement).value as SecurityRole)"
          >
            <option value="admin">Administrator (Level 4)</option>
            <option value="operator">Operator Dishub (Level 3)</option>
            <option value="auditor">Auditor Siber BSSN (Level 2)</option>
            <option value="guest">Publik / Warga (Level 1)</option>
          </select>
        </div>
      </div>

      <!-- MODAL BODY -->
      <div class="flex-1 overflow-y-auto p-4 sm:p-5 space-y-5">
        <!-- ========================================================================= -->
        <!-- PILLAR 1: KONTROL TEKNIS (TECHNICAL CONTROLS)                             -->
        <!-- ========================================================================= -->
        <div v-if="activeTab === 'technical'" class="space-y-4">
          <!-- Sub-navigation for Technical Controls -->
          <div class="flex items-center gap-1.5 border-b border-[#1e293b] pb-2 overflow-x-auto text-xs font-mono">
            <button
              v-for="sub in [
                { id: 'ac', label: 'Access Control (AC)', desc: 'Hak Akses & RBAC' },
                { id: 'ia', label: 'Identification & Authentication (IA)', desc: 'MFA & Kredensial' },
                { id: 'sc', label: 'System & Comms Protection (SC)', desc: 'Firewall & Enkripsi' },
                { id: 'au', label: 'Audit & Accountability (AU)', desc: 'Immutable Log Trail' }
              ]"
              :key="sub.id"
              class="px-3 py-1.5 rounded-lg border transition-all text-left"
              :class="activeTechSub === sub.id ? 'bg-[#e11d48] text-white border-black font-bold shadow-comic-sm' : 'bg-[#0f172a] text-slate-300 border-[#1e293b] hover:bg-[#1e293b]'"
              @click="activeTechSub = sub.id as any"
            >
              <div>{{ sub.label }}</div>
            </button>
          </div>

          <!-- SUB 1.1: ACCESS CONTROL (AC) -->
          <div v-if="activeTechSub === 'ac'" class="space-y-4 animate-in fade-in duration-100">
            <div class="p-4 rounded-xl bg-[#0c1222] border border-[#1e293b]">
              <div class="flex items-center justify-between mb-3">
                <div class="flex items-center gap-2">
                  <UserCheck class="w-5 h-5 text-rose-400" />
                  <h3 class="font-display font-bold text-sm uppercase text-white">
                    Access Control (AC): Role-Based Access Control (RBAC) & Clearance Tiers
                  </h3>
                </div>
                <span class="px-2 py-0.5 rounded text-[10px] font-mono bg-rose-500/20 text-rose-300 border border-rose-500/40">
                  NIST AC-2 / AC-3 / AC-6
                </span>
              </div>
              <p class="text-xs text-slate-300 mb-4">
                Mengatur hak akses pengguna dan proses terhadap sumber daya sistem secara terstruktur. Menerapkan prinsip
                <span class="text-amber-300 font-bold">Least Privilege (AC-6)</span> sehingga setiap personel hanya memiliki wewenang sesuai tugas operasionalnya.
              </p>

              <!-- Current User Clearance Card -->
              <div class="grid grid-cols-1 md:grid-cols-3 gap-3 mb-4">
                <div class="p-3 rounded-lg bg-[#060913] border border-[#1e293b]">
                  <span class="block text-[10px] font-mono text-slate-400 uppercase">Pengguna Aktif</span>
                  <span class="font-bold text-sm text-sky-400 font-mono">{{ store.currentUserSession?.full_name }}</span>
                  <span class="block text-[11px] text-slate-400 mt-0.5">Departemen: {{ store.currentUserSession?.department }}</span>
                </div>
                <div class="p-3 rounded-lg bg-[#060913] border border-[#1e293b]">
                  <span class="block text-[10px] font-mono text-slate-400 uppercase">Tingkat Izin (Clearance Level)</span>
                  <span class="font-bold text-sm text-emerald-400 font-mono flex items-center gap-1.5 mt-0.5">
                    <ShieldCheck class="w-4 h-4 text-emerald-400" />
                    {{ store.currentUserSession?.clearance }}
                  </span>
                  <span class="block text-[11px] text-slate-400 mt-0.5">IP Klien: {{ store.currentUserSession?.ip_address }}</span>
                </div>
                <div class="p-3 rounded-lg bg-[#060913] border border-[#1e293b]">
                  <span class="block text-[10px] font-mono text-slate-400 uppercase">Masa Berlaku Sesi</span>
                  <span class="font-bold text-sm text-amber-400 font-mono">Aktif (8 Jam Maks)</span>
                  <span class="block text-[10px] font-mono text-slate-400 mt-0.5">Auto-lock setelah 15 mnt inaktif</span>
                </div>
              </div>

              <!-- Permission Matrix -->
              <div class="p-3 rounded-lg bg-[#060913] border border-[#1e293b]">
                <h4 class="font-mono font-bold text-xs text-slate-300 mb-2 uppercase flex items-center gap-1.5">
                  <CheckCircle2 class="w-3.5 h-3.5 text-emerald-400" />
                  Matriks Hak Akses Efektif Pengguna Saat Ini:
                </h4>
                <div class="flex flex-wrap gap-1.5">
                  <span
                    v-for="perm in store.currentUserSession?.permissions"
                    :key="perm"
                    class="px-2 py-1 rounded bg-[#111c35] text-sky-300 font-mono text-xs border border-[#38bdf8]/30"
                  >
                    {{ perm }}
                  </span>
                </div>
              </div>
            </div>
          </div>

          <!-- SUB 1.2: IDENTIFICATION & AUTHENTICATION (IA) -->
          <div v-if="activeTechSub === 'ia'" class="space-y-4 animate-in fade-in duration-100">
            <div class="p-4 rounded-xl bg-[#0c1222] border border-[#1e293b]">
              <div class="flex items-center justify-between mb-3">
                <div class="flex items-center gap-2">
                  <Fingerprint class="w-5 h-5 text-sky-400" />
                  <h3 class="font-display font-bold text-sm uppercase text-white">
                    Identification and Authentication (IA): Autentikasi Kuat & MFA
                  </h3>
                </div>
                <span class="px-2 py-0.5 rounded text-[10px] font-mono bg-sky-500/20 text-sky-300 border border-sky-500/40">
                  NIST IA-2 / IA-5 / IA-8
                </span>
              </div>
              <p class="text-xs text-slate-300 mb-4">
                Memverifikasi identitas pengguna dan perangkat secara berkala sebelum memberikan hak akses ke feed CCTV dan kontrol model AI.
              </p>

              <div class="grid grid-cols-1 md:grid-cols-2 gap-4">
                <!-- MFA Status Simulator -->
                <div class="p-3.5 rounded-lg bg-[#060913] border border-[#1e293b] space-y-3">
                  <div class="flex items-center justify-between">
                    <span class="font-mono font-bold text-xs text-slate-200 uppercase flex items-center gap-1.5">
                      <Zap class="w-4 h-4 text-amber-400" />
                      Multi-Factor Authentication (MFA / TOTP)
                    </span>
                    <span class="px-2 py-0.5 rounded text-[10px] font-mono font-bold bg-emerald-500/20 text-emerald-300 border border-emerald-500/40">
                      ENFORCED (IA-2)
                    </span>
                  </div>
                  <p class="text-[11px] text-slate-400">
                    Setiap akses level Operator dan Administrator diwajibkan menggunakan kunci keamanan berbasis waktu (TOTP / FIDO2).
                  </p>
                  <div class="p-2.5 rounded bg-black/60 border border-[#1e293b] flex items-center justify-between font-mono">
                    <div>
                      <span class="text-[10px] text-slate-400 block">KODE TOTP DINAMIS (30s)</span>
                      <span class="text-base font-bold text-emerald-400 tracking-widest">749 201</span>
                    </div>
                    <span class="text-xs text-slate-400">Kedaluwarsa dlm 18s</span>
                  </div>
                </div>

                <!-- Password Policy Checklist -->
                <div class="p-3.5 rounded-lg bg-[#060913] border border-[#1e293b] space-y-2.5">
                  <span class="font-mono font-bold text-xs text-slate-200 uppercase flex items-center gap-1.5">
                    <Lock class="w-4 h-4 text-rose-400" />
                    Kebijakan Kredensial & Sandi (IA-5)
                  </span>
                  <ul class="text-[11px] text-slate-300 space-y-1.5 font-mono">
                    <li class="flex items-center gap-1.5 text-emerald-400">
                      <CheckCircle2 class="w-3.5 h-3.5 shrink-0" />
                      Panjang sandi minimum 12 karakter dengan entropi tinggi
                    </li>
                    <li class="flex items-center gap-1.5 text-emerald-400">
                      <CheckCircle2 class="w-3.5 h-3.5 shrink-0" />
                      Hash sandi menggunakan SHA-256 + Unique Salt per akun
                    </li>
                    <li class="flex items-center gap-1.5 text-emerald-400">
                      <CheckCircle2 class="w-3.5 h-3.5 shrink-0" />
                      Account lockout otomatis setelah 5 kali gagal login berturut-turut
                    </li>
                    <li class="flex items-center gap-1.5 text-emerald-400">
                      <CheckCircle2 class="w-3.5 h-3.5 shrink-0" />
                      Larangan penggunaan kembali 5 sandi terakhir
                    </li>
                  </ul>
                </div>
              </div>
            </div>
          </div>

          <!-- SUB 1.3: SYSTEM & COMMS PROTECTION (SC) -->
          <div v-if="activeTechSub === 'sc'" class="space-y-4 animate-in fade-in duration-100">
            <div class="p-4 rounded-xl bg-[#0c1222] border border-[#1e293b]">
              <div class="flex items-center justify-between mb-3">
                <div class="flex items-center gap-2">
                  <Shield class="w-5 h-5 text-emerald-400" />
                  <h3 class="font-display font-bold text-sm uppercase text-white">
                    System & Communications Protection (SC): Batas Jaringan & Enkripsi
                  </h3>
                </div>
                <span class="px-2 py-0.5 rounded text-[10px] font-mono bg-emerald-500/20 text-emerald-300 border border-emerald-500/40">
                  NIST SC-7 / SC-8 / SC-13
                </span>
              </div>
              <p class="text-xs text-slate-300 mb-4">
                Melindungi lalu lintas data CCTV, membatasi transmisi jaringan melalui firewall batas (*boundary protection*), dan menerapkan enkripsi kriptografis menyeluruh.
              </p>

              <div class="grid grid-cols-1 md:grid-cols-3 gap-3 mb-4">
                <div class="p-3 rounded-lg bg-[#060913] border border-[#1e293b]">
                  <span class="text-[10px] font-mono text-slate-400 block uppercase">Firewall Rate Limiter (SC-7)</span>
                  <span class="font-bold text-sm text-emerald-400 font-mono">120 Req / Menit</span>
                  <span class="block text-[11px] text-slate-400 mt-0.5">Sliding window token bucket aktif</span>
                </div>
                <div class="p-3 rounded-lg bg-[#060913] border border-[#1e293b]">
                  <span class="text-[10px] font-mono text-slate-400 block uppercase">Enkripsi In-Transit (SC-8)</span>
                  <span class="font-bold text-sm text-sky-400 font-mono">TLS 1.3 Strict</span>
                  <span class="block text-[11px] text-slate-400 mt-0.5">AES-256-GCM / ChaCha20-Poly1305</span>
                </div>
                <div class="p-3 rounded-lg bg-[#060913] border border-[#1e293b]">
                  <span class="text-[10px] font-mono text-slate-400 block uppercase">Proteksi Batas Sistem</span>
                  <span class="font-bold text-sm text-amber-400 font-mono">CORS & HSTS Enforced</span>
                  <span class="block text-[11px] text-slate-400 mt-0.5">X-Frame-Options: DENY</span>
                </div>
              </div>

              <!-- Security Headers Table -->
              <div class="p-3 rounded-lg bg-[#060913] border border-[#1e293b]">
                <h4 class="font-mono font-bold text-xs text-slate-300 mb-2 uppercase">
                  Header Keamanan HTTP yang Diterapkan Otomatis di Middleware Backend:
                </h4>
                <div class="grid grid-cols-1 sm:grid-cols-2 gap-2 text-[11px] font-mono">
                  <div class="p-2 rounded bg-black/40 border border-[#1e293b]">
                    <span class="text-sky-300 font-bold">X-Content-Type-Options:</span>
                    <span class="text-slate-300 ml-1">nosniff (Mencegah MIME-sniffing)</span>
                  </div>
                  <div class="p-2 rounded bg-black/40 border border-[#1e293b]">
                    <span class="text-sky-300 font-bold">X-Frame-Options:</span>
                    <span class="text-slate-300 ml-1">DENY (Mencegah Clickjacking)</span>
                  </div>
                  <div class="p-2 rounded bg-black/40 border border-[#1e293b]">
                    <span class="text-sky-300 font-bold">Strict-Transport-Security:</span>
                    <span class="text-slate-300 ml-1">max-age=31536000; includeSubDomains</span>
                  </div>
                  <div class="p-2 rounded bg-black/40 border border-[#1e293b]">
                    <span class="text-sky-300 font-bold">Content-Security-Policy:</span>
                    <span class="text-slate-300 ml-1">default-src 'self'; frame-ancestors 'none'</span>
                  </div>
                </div>
              </div>
            </div>
          </div>

          <!-- SUB 1.4: AUDIT & ACCOUNTABILITY (AU) -->
          <div v-if="activeTechSub === 'au'" class="space-y-4 animate-in fade-in duration-100">
            <div class="p-4 rounded-xl bg-[#0c1222] border border-[#1e293b]">
              <div class="flex flex-wrap items-center justify-between gap-2 mb-3">
                <div class="flex items-center gap-2">
                  <Database class="w-5 h-5 text-amber-400" />
                  <h3 class="font-display font-bold text-sm uppercase text-white">
                    Audit and Accountability (AU): Immutable Cryptographic Audit Trail
                  </h3>
                </div>
                <span class="px-2 py-0.5 rounded text-[10px] font-mono bg-amber-500/20 text-amber-300 border border-amber-500/40">
                  NIST AU-2 / AU-3 / AU-6 / AU-9
                </span>
              </div>
              <p class="text-xs text-slate-300 mb-3">
                Menyimpan catatan aktivitas sistem (*audit logs*) dalam struktur berantai mirip Blockchain yang ditandatangani menggunakan
                <span class="text-amber-300 font-bold font-mono">HMAC-SHA256</span>. Setiap tindakan dapat ditelusuri ke pelakunya secara nir-sangkal (*non-repudiation*).
              </p>

              <!-- Action Toolbar -->
              <div class="flex flex-wrap items-center justify-between gap-2 mb-3 p-2.5 rounded-lg bg-[#060913] border border-[#1e293b]">
                <div class="flex items-center gap-2">
                  <!-- Integrity Verification Button -->
                  <button
                    type="button"
                    class="inline-flex items-center gap-1.5 px-3 py-1.5 rounded bg-[#0284c7] hover:bg-[#0369a1] text-white font-mono font-bold text-xs uppercase border border-black transition-colors"
                    :disabled="isVerifyingAudit"
                    @click="triggerAuditVerification"
                  >
                    <RefreshCw class="w-3.5 h-3.5" :class="isVerifyingAudit ? 'animate-spin' : ''" />
                    <span>Uji Integritas Rantai Hash (AU-9)</span>
                  </button>

                  <button
                    type="button"
                    class="inline-flex items-center gap-1.5 px-3 py-1.5 rounded bg-[#111c35] hover:bg-[#1e293b] text-slate-200 font-mono font-bold text-xs uppercase border border-[#1e293b] transition-colors"
                    @click="exportAuditLogsJson"
                  >
                    <Download class="w-3.5 h-3.5" />
                    <span>Ekspor Log JSON</span>
                  </button>
                </div>

                <!-- Filter Controls -->
                <div class="flex items-center gap-2 text-xs font-mono">
                  <span class="text-slate-400">Status:</span>
                  <select
                    v-model="auditFilterStatus"
                    class="bg-[#111c35] border border-[#1e293b] rounded px-2 py-1 text-slate-300 text-xs"
                  >
                    <option value="all">Semua</option>
                    <option value="SUCCESS">SUCCESS</option>
                    <option value="WARNING">WARNING</option>
                    <option value="FAILURE">FAILURE</option>
                  </select>
                </div>
              </div>

              <!-- Verification Badge if triggered -->
              <div
                v-if="auditVerificationResult"
                class="p-3 rounded-lg border mb-3 flex items-center justify-between text-xs font-mono"
                :class="(auditVerificationResult.status === 'VALID' || auditVerificationResult.valid) ? 'bg-emerald-950/40 border-emerald-500/40 text-emerald-300' : 'bg-rose-950/40 border-rose-500/40 text-rose-300'"
              >
                <div class="flex items-center gap-2">
                  <CheckCircle2 v-if="auditVerificationResult.status === 'VALID' || auditVerificationResult.valid" class="w-4 h-4 text-emerald-400" />
                  <AlertCircle v-else class="w-4 h-4 text-rose-400" />
                  <span>
                    Hasil Uji Integritas AU-9: {{ (auditVerificationResult.status === 'VALID' || auditVerificationResult.valid) ? 'SEMUA BLOK HASH VALID & TIDAK DIMANIPULASI' : 'TERDETEKSI ANOMALI INTEGRITAS' }}
                    ({{ auditVerificationResult.total_records || auditVerificationResult.total_events || 0 }} peristiwa diperiksa).
                  </span>
                </div>
                <span class="text-[10px] text-slate-400">{{ (auditVerificationResult.verified_at || auditVerificationResult.checked_at || '').slice(11, 19) }} WIB</span>
              </div>

              <!-- Audit Logs Table -->
              <div class="rounded-lg border border-[#1e293b] overflow-hidden bg-[#060913]">
                <div class="max-h-60 overflow-y-auto">
                  <table class="w-full text-left text-xs font-mono">
                    <thead class="bg-[#111c35] text-slate-300 uppercase text-[10px] sticky top-0">
                      <tr>
                        <th class="p-2">Waktu</th>
                        <th class="p-2">Pengguna / Role</th>
                        <th class="p-2">Aksi</th>
                        <th class="p-2">Status</th>
                        <th class="p-2">HMAC Signature</th>
                      </tr>
                    </thead>
                    <tbody class="divide-y divide-[#1e293b]/60">
                      <tr v-for="log in filteredAuditLogs" :key="log.event_id" class="hover:bg-[#111c35]/40 text-[11px]">
                        <td class="p-2 text-slate-400 whitespace-nowrap">{{ log.timestamp.slice(11, 19) }}</td>
                        <td class="p-2 whitespace-nowrap">
                          <span class="text-sky-300 font-bold">{{ log.username }}</span>
                          <span class="text-[9px] text-slate-400 ml-1">({{ log.role }})</span>
                        </td>
                        <td class="p-2 text-slate-200 font-bold whitespace-nowrap">{{ log.action }}</td>
                        <td class="p-2 whitespace-nowrap">
                          <span
                            class="px-1.5 py-0.2 rounded text-[9px] font-bold"
                            :class="log.status === 'SUCCESS' ? 'bg-emerald-500/20 text-emerald-300' : log.status === 'WARNING' ? 'bg-amber-500/20 text-amber-300' : 'bg-rose-500/20 text-rose-300'"
                          >
                            {{ log.status }}
                          </span>
                        </td>
                        <td class="p-2 text-slate-400 font-mono text-[10px] truncate max-w-[150px]" :title="log.hmac_signature">
                          {{ log.hmac_signature.slice(0, 16) }}...
                        </td>
                      </tr>
                      <tr v-if="filteredAuditLogs.length === 0">
                        <td colspan="5" class="p-4 text-center text-slate-500">Tidak ada log yang sesuai filter.</td>
                      </tr>
                    </tbody>
                  </table>
                </div>
              </div>
            </div>
          </div>
        </div>

        <!-- ========================================================================= -->
        <!-- PILLAR 2: KONTROL OPERASIONAL (OPERATIONAL CONTROLS)                       -->
        <!-- ========================================================================= -->
        <div v-if="activeTab === 'operational'" class="space-y-4">
          <!-- Sub-navigation for Operational Controls -->
          <div class="flex items-center gap-1.5 border-b border-[#1e293b] pb-2 overflow-x-auto text-xs font-mono">
            <button
              v-for="sub in [
                { id: 'at', label: 'Awareness & Training (AT)' },
                { id: 'cm', label: 'Configuration Mgmt (CM)' },
                { id: 'cp', label: 'Contingency Planning (CP)' },
                { id: 'ir', label: 'Incident Response (IR)' },
                { id: 'ma', label: 'Maintenance (MA)' },
                { id: 'mp', label: 'Media Protection (MP)' },
                { id: 'pe', label: 'Physical Protection (PE)' },
                { id: 'ps', label: 'Personnel Security (PS)' },
                { id: 'si', label: 'System Integrity (SI)' }
              ]"
              :key="sub.id"
              class="px-2.5 py-1.5 rounded-lg border transition-all whitespace-nowrap"
              :class="activeOperSub === sub.id ? 'bg-[#0284c7] text-white border-black font-bold shadow-comic-sm' : 'bg-[#0f172a] text-slate-300 border-[#1e293b] hover:bg-[#1e293b]'"
              @click="activeOperSub = sub.id as any"
            >
              {{ sub.label }}
            </button>
          </div>

          <!-- SUB 2.1: AWARENESS & TRAINING (AT) -->
          <div v-if="activeOperSub === 'at'" class="space-y-4 animate-in fade-in duration-100">
            <div class="p-4 rounded-xl bg-[#0c1222] border border-[#1e293b]">
              <div class="flex items-center justify-between mb-3">
                <div class="flex items-center gap-2">
                  <Award class="w-5 h-5 text-sky-400" />
                  <h3 class="font-display font-bold text-sm uppercase text-white">
                    Awareness and Training (AT): Edukasi & Kuis Kesadaran Keamanan Siber
                  </h3>
                </div>
                <span class="px-2 py-0.5 rounded text-[10px] font-mono bg-sky-500/20 text-sky-300 border border-sky-500/40">
                  NIST AT-2 / AT-3
                </span>
              </div>
              <p class="text-xs text-slate-300 mb-4">
                Pelatihan keamanan siber bagi seluruh pegawai/operator agar terbiasa mengidentifikasi serangan rekayasa sosial (*phishing*), menjaga kerahasiaan kunci akses, dan mematuhi SOP.
              </p>

              <!-- Interactive Quiz Box -->
              <div class="p-4 rounded-lg bg-[#060913] border border-[#1e293b] space-y-4">
                <div class="flex items-center justify-between border-b border-[#1e293b] pb-2">
                  <h4 class="font-mono font-bold text-xs text-amber-300 uppercase">
                    Kuis Cepat Kesadaran Siber (3 Soal Wajib Operator)
                  </h4>
                  <span v-if="quizSubmitted" class="text-xs font-mono font-bold" :class="quizScore >= 2 ? 'text-emerald-400' : 'text-rose-400'">
                    Skor: {{ quizScore }} / 3 ({{ quizScore >= 2 ? 'LULUS KOMPETEN' : 'PERLU REMEDIAL' }})
                  </span>
                </div>

                <div v-for="(item, qIdx) in quizQuestions" :key="qIdx" class="space-y-2">
                  <p class="text-xs font-bold text-slate-200">{{ item.q }}</p>
                  <div class="grid grid-cols-1 gap-1.5">
                    <label
                      v-for="(opt, optIdx) in item.options"
                      :key="optIdx"
                      class="flex items-center gap-2 p-2 rounded cursor-pointer text-xs border transition-colors"
                      :class="
                        quizSubmitted
                          ? optIdx === item.correct
                            ? 'bg-emerald-950/60 border-emerald-500 text-emerald-200'
                            : quizAnswers[qIdx] === optIdx
                            ? 'bg-rose-950/60 border-rose-500 text-rose-200'
                            : 'bg-black/30 border-[#1e293b] text-slate-400'
                          : quizAnswers[qIdx] === optIdx
                          ? 'bg-[#111c35] border-[#38bdf8] text-white'
                          : 'bg-black/30 border-[#1e293b] text-slate-300 hover:bg-[#111c35]'
                      "
                    >
                      <input
                        type="radio"
                        :name="'q_' + qIdx"
                        :disabled="quizSubmitted"
                        :checked="quizAnswers[qIdx] === optIdx"
                        class="accent-[#e11d48]"
                        @change="quizAnswers[qIdx] = optIdx"
                      />
                      <span>{{ opt }}</span>
                    </label>
                  </div>
                </div>

                <div class="flex items-center justify-end gap-2 pt-2">
                  <button
                    v-if="!quizSubmitted"
                    type="button"
                    class="px-4 py-1.5 rounded bg-[#0284c7] hover:bg-[#0369a1] text-white font-mono font-bold text-xs uppercase border border-black transition-colors"
                    :disabled="quizAnswers.includes(-1)"
                    @click="submitQuiz"
                  >
                    Kirim Jawaban Kuis (AT-2)
                  </button>
                  <button
                    v-else
                    type="button"
                    class="px-4 py-1.5 rounded bg-[#111c35] hover:bg-[#1e293b] text-slate-200 font-mono text-xs uppercase border border-[#1e293b] transition-colors"
                    @click="resetQuiz"
                  >
                    Ulangi Kuis
                  </button>
                </div>
              </div>
            </div>
          </div>

          <!-- SUB 2.2: CONFIGURATION MANAGEMENT (CM) -->
          <div v-if="activeOperSub === 'cm'" class="space-y-4 animate-in fade-in duration-100">
            <div class="p-4 rounded-xl bg-[#0c1222] border border-[#1e293b]">
              <div class="flex items-center justify-between mb-3">
                <div class="flex items-center gap-2">
                  <Sliders class="w-5 h-5 text-emerald-400" />
                  <h3 class="font-display font-bold text-sm uppercase text-white">
                    Configuration Management (CM): Kontrol Baseline & Drift Detection
                  </h3>
                </div>
                <span class="px-2 py-0.5 rounded text-[10px] font-mono bg-emerald-500/20 text-emerald-300 border border-emerald-500/40">
                  NIST CM-2 / CM-3 / CM-8
                </span>
              </div>
              <p class="text-xs text-slate-300 mb-4">
                Mengontrol dan mendokumentasikan setiap perubahan konfigurasi perangkat keras, bobot model AI, dan API agar selalu sesuai dengan baseline keamanan yang disetujui.
              </p>

              <div class="grid grid-cols-1 md:grid-cols-2 gap-3 text-xs font-mono">
                <div class="p-3 rounded-lg bg-[#060913] border border-[#1e293b] space-y-2">
                  <span class="text-slate-400 uppercase text-[10px] block">Model AI YOLOv8n Baseline</span>
                  <div class="flex items-center justify-between text-emerald-400 font-bold">
                    <span>Versi: YOLOv8n Nano (6.2 MB)</span>
                    <span class="text-xs">TERKUNCI (CM-3)</span>
                  </div>
                  <p class="text-[11px] text-slate-400">
                    Modifikasi bobot model harus melalui persetujuan Change Advisory Board (CAB) dan pengujian mAP &gt; 0.85.
                  </p>
                </div>
                <div class="p-3 rounded-lg bg-[#060913] border border-[#1e293b] space-y-2">
                  <span class="text-slate-400 uppercase text-[10px] block">Baseline Server Ports & Protokol</span>
                  <div class="flex items-center justify-between text-emerald-400 font-bold">
                    <span>Port Terbuka: 8000 (API), 5173 (UI)</span>
                    <span class="text-xs">SESUAI BASELINE</span>
                  </div>
                  <p class="text-[11px] text-slate-400">
                    Port manajemen SSH/RDP ditutup dari akses publik dan hanya dapat diakses melalui Zero Trust WireGuard VPN.
                  </p>
                </div>
              </div>
            </div>
          </div>

          <!-- SUB 2.3: CONTINGENCY PLANNING (CP) -->
          <div v-if="activeOperSub === 'cp'" class="space-y-4 animate-in fade-in duration-100">
            <div class="p-4 rounded-xl bg-[#0c1222] border border-[#1e293b]">
              <div class="flex items-center justify-between mb-3">
                <div class="flex items-center gap-2">
                  <HardDrive class="w-5 h-5 text-amber-400" />
                  <h3 class="font-display font-bold text-sm uppercase text-white">
                    Contingency Planning (CP): Pencadangan Sistem & Disaster Recovery
                  </h3>
                </div>
                <span class="px-2 py-0.5 rounded text-[10px] font-mono bg-amber-500/20 text-amber-300 border border-amber-500/40">
                  NIST CP-4 / CP-9 / CP-10
                </span>
              </div>
              <p class="text-xs text-slate-300 mb-4">
                Pencadangan otomatis dataset, log audit, dan metadata CCTV untuk menjaga keberlangsungan layanan (*business continuity*) ketika terjadi gangguan besar atau bencana.
              </p>

              <!-- Metrics -->
              <div class="grid grid-cols-1 sm:grid-cols-3 gap-3 mb-4">
                <div class="p-3 rounded-lg bg-[#060913] border border-[#1e293b]">
                  <span class="text-[10px] font-mono text-slate-400 block uppercase">RPO (Recovery Point Objective)</span>
                  <span class="font-bold text-sm text-emerald-400 font-mono">15 Menit</span>
                  <span class="block text-[11px] text-slate-400 mt-0.5">Toleransi kehilangan data maks.</span>
                </div>
                <div class="p-3 rounded-lg bg-[#060913] border border-[#1e293b]">
                  <span class="text-[10px] font-mono text-slate-400 block uppercase">RTO (Recovery Time Objective)</span>
                  <span class="font-bold text-sm text-sky-400 font-mono">30 Menit</span>
                  <span class="block text-[11px] text-slate-400 mt-0.5">Target sistem pulih sepenuhnya</span>
                </div>
                <div class="p-3 rounded-lg bg-[#060913] border border-[#1e293b]">
                  <span class="text-[10px] font-mono text-slate-400 block uppercase">Replikasi Off-site</span>
                  <span class="font-bold text-sm text-amber-400 font-mono">Cold Bunker Bandung</span>
                  <span class="block text-[11px] text-slate-400 mt-0.5">Tersinkronisasi harian</span>
                </div>
              </div>

              <!-- Backup Trigger Button -->
              <div class="p-3 rounded-lg bg-[#060913] border border-[#1e293b] flex flex-wrap items-center justify-between gap-2">
                <div>
                  <span class="font-bold text-xs font-mono text-slate-200 block">Jalankan Pencadangan Snapshot Kriptografis (CP-9)</span>
                  <span class="text-[11px] text-slate-400">Menghasilkan arsip ZIP terenkripsi berisi dataset 436 CCTV dan manifest SHA-256.</span>
                </div>
                <button
                  type="button"
                  class="inline-flex items-center gap-1.5 px-3.5 py-1.5 rounded bg-[#e11d48] hover:bg-[#f43f5e] text-white font-mono font-bold text-xs uppercase border border-black transition-colors"
                  :disabled="isCreatingBackup"
                  @click="triggerCreateBackup"
                >
                  <RefreshCw class="w-3.5 h-3.5" :class="isCreatingBackup ? 'animate-spin' : ''" />
                  <span>{{ isCreatingBackup ? 'Membuat Cadangan...' : 'Buat Snapshot Sekarang' }}</span>
                </button>
              </div>

              <div v-if="backupResult" class="p-3 rounded-lg bg-emerald-950/40 border border-emerald-500/40 text-emerald-300 text-xs font-mono space-y-1">
                <div class="font-bold flex items-center gap-1.5">
                  <CheckCircle2 class="w-4 h-4 text-emerald-400" />
                  Pencadangan Berhasil Disimpan (ID: {{ (backupResult as any).backup_id || 'BKP-SUCCESS' }})
                </div>
                <div class="text-[11px] text-slate-300">
                  Berkas: {{ (backupResult as any).filename || backupResult.backup_file }}
                  <span v-if="(backupResult as any).size_bytes">({{ (backupResult as any).size_bytes }} bytes)</span>
                  <span v-if="(backupResult as any).rpo_guarantee"> &bull; RPO: {{ (backupResult as any).rpo_guarantee }}</span>
                  <span v-if="(backupResult as any).rto_guarantee"> &bull; RTO: {{ (backupResult as any).rto_guarantee }}</span>
                </div>
                <div class="text-[10px] text-slate-400 break-all">Manifest SHA-256: {{ (backupResult as any).sha256_checksum || backupResult.sha256_manifest }}</div>
              </div>
            </div>
          </div>

          <!-- SUB 2.4: INCIDENT RESPONSE (IR) -->
          <div v-if="activeOperSub === 'ir'" class="space-y-4 animate-in fade-in duration-100">
            <div class="p-4 rounded-xl bg-[#0c1222] border border-[#1e293b]">
              <div class="flex items-center justify-between mb-3">
                <div class="flex items-center gap-2">
                  <AlertTriangle class="w-5 h-5 text-rose-400" />
                  <h3 class="font-display font-bold text-sm uppercase text-white">
                    Incident Response (IR): Penanganan Insiden & Kesiapsiagaan
                  </h3>
                </div>
                <span class="px-2 py-0.5 rounded text-[10px] font-mono bg-rose-500/20 text-rose-300 border border-rose-500/40">
                  NIST IR-4 / IR-5 / IR-6
                </span>
              </div>
              <p class="text-xs text-slate-300 mb-3">
                Prosedur deteksi, analisis, isolasi, dan pemulihan insiden keamanan siber. Terhubung dengan Tim Tanggap Insiden Keamanan Siber (CSIRT) Diskominfo Kota Bandung.
              </p>

              <!-- Incident Simulation Buttons -->
              <div class="p-3 rounded-lg bg-[#060913] border border-[#1e293b] space-y-2 mb-3">
                <span class="font-mono font-bold text-xs text-amber-300 uppercase block">
                  Simulasi Pengujian Penanganan Insiden (Red Team Drill):
                </span>
                <div class="flex flex-wrap gap-2">
                  <button
                    type="button"
                    class="px-2.5 py-1 rounded bg-[#111c35] hover:bg-[#1e293b] text-sky-300 border border-[#38bdf8]/30 font-mono text-xs"
                    :disabled="isSimulatingIncident"
                    @click="simulateSecurityIncident('BRUTE_FORCE')"
                  >
                    Uji Serangan Brute Force (IR-4)
                  </button>
                  <button
                    type="button"
                    class="px-2.5 py-1 rounded bg-[#111c35] hover:bg-[#1e293b] text-amber-300 border border-amber-500/30 font-mono text-xs"
                    :disabled="isSimulatingIncident"
                    @click="simulateSecurityIncident('STREAM_MITM')"
                  >
                    Uji Intersepsi Stream MITM (IR-5)
                  </button>
                  <button
                    type="button"
                    class="px-2.5 py-1 rounded bg-[#111c35] hover:bg-[#1e293b] text-emerald-300 border border-emerald-500/30 font-mono text-xs"
                    :disabled="isSimulatingIncident"
                    @click="simulateSecurityIncident('TAMPER_SENSOR')"
                  >
                    Uji Sensor Tampering Tiang (IR-6)
                  </button>
                </div>
                <div v-if="simulationSuccessMessage" class="text-[11px] font-mono text-emerald-400 mt-1">
                  {{ simulationSuccessMessage }}
                </div>
              </div>

              <!-- Incidents Registry -->
              <div class="space-y-2">
                <div
                  v-for="inc in incidents"
                  :key="inc.id"
                  class="p-3 rounded-lg bg-[#060913] border border-[#1e293b] text-xs font-mono space-y-1.5"
                >
                  <div class="flex items-center justify-between">
                    <span class="font-bold text-slate-200">[{{ inc.id }}] {{ inc.title }}</span>
                    <span
                      class="px-2 py-0.5 rounded text-[10px] font-bold"
                      :class="inc.severity === 'CRITICAL' ? 'bg-rose-500/20 text-rose-300' : inc.severity === 'HIGH' ? 'bg-amber-500/20 text-amber-300' : 'bg-sky-500/20 text-sky-300'"
                    >
                      {{ inc.severity }} &bull; {{ inc.status }}
                    </span>
                  </div>
                  <p class="text-[11px] text-slate-400">{{ inc.description }}</p>
                  <div class="text-[10px] text-emerald-400 flex items-center gap-1">
                    <CheckCircle2 class="w-3 h-3" />
                    Tindakan Penanganan: {{ inc.containment }}
                  </div>
                </div>
              </div>
            </div>
          </div>

          <!-- SUB 2.5: MAINTENANCE (MA) -->
          <div v-if="activeOperSub === 'ma'" class="space-y-4 animate-in fade-in duration-100">
            <div class="p-4 rounded-xl bg-[#0c1222] border border-[#1e293b]">
              <div class="flex items-center justify-between mb-3">
                <div class="flex items-center gap-2">
                  <Terminal class="w-5 h-5 text-sky-400" />
                  <h3 class="font-display font-bold text-sm uppercase text-white">
                    Maintenance (MA): Pemeliharaan Terkontrol & Status Server
                  </h3>
                </div>
                <span class="px-2 py-0.5 rounded text-[10px] font-mono bg-sky-500/20 text-sky-300 border border-sky-500/40">
                  NIST MA-2 / MA-4
                </span>
              </div>
              <p class="text-xs text-slate-300 mb-4">
                Melakukan pemeliharaan rutin perangkat lunak dan arsitektur model AI secara aman tanpa mengorbankan integritas data operasional.
              </p>

              <!-- Maintenance Mode Toggle Switch -->
              <div class="p-3.5 rounded-lg bg-[#060913] border border-[#1e293b] flex items-center justify-between mb-4">
                <div>
                  <span class="font-mono font-bold text-xs text-slate-200 block uppercase">Mode Pemeliharaan (Maintenance Window)</span>
                  <span class="text-[11px] text-slate-400">
                    Status saat ini:
                    <strong :class="maintenanceState.enabled ? 'text-amber-400' : 'text-emerald-400'">
                      {{ maintenanceState.enabled ? 'AKTIF (Akses Terbatas)' : 'NON-AKTIF (Sistem Berjalan Normal)' }}
                    </strong>
                  </span>
                </div>
                <button
                  type="button"
                  class="px-3 py-1.5 rounded font-mono font-bold text-xs uppercase border border-black transition-colors"
                  :class="maintenanceState.enabled ? 'bg-amber-600 hover:bg-amber-500 text-slate-950' : 'bg-[#111c35] hover:bg-[#1e293b] text-sky-300'"
                  :disabled="isMaintenanceToggling"
                  @click="toggleMaintenanceMode"
                >
                  {{ maintenanceState.enabled ? 'Matikan Mode Maintenance' : 'Aktifkan Mode Maintenance' }}
                </button>
              </div>

              <!-- Hardware Telemetry -->
              <div class="grid grid-cols-2 sm:grid-cols-4 gap-2 text-center text-xs font-mono">
                <div class="p-2.5 rounded bg-[#060913] border border-[#1e293b]">
                  <span class="text-[10px] text-slate-400 uppercase block">Beban CPU Server</span>
                  <span class="font-bold text-emerald-400 text-sm">18.4%</span>
                </div>
                <div class="p-2.5 rounded bg-[#060913] border border-[#1e293b]">
                  <span class="text-[10px] text-slate-400 uppercase block">Penggunaan RAM</span>
                  <span class="font-bold text-sky-400 text-sm">3.2 / 16 GB</span>
                </div>
                <div class="p-2.5 rounded bg-[#060913] border border-[#1e293b]">
                  <span class="text-[10px] text-slate-400 uppercase block">Latensi RTSP Stream</span>
                  <span class="font-bold text-amber-400 text-sm">42 ms</span>
                </div>
                <div class="p-2.5 rounded bg-[#060913] border border-[#1e293b]">
                  <span class="text-[10px] text-slate-400 uppercase block">Inferensi YOLOv8</span>
                  <span class="font-bold text-emerald-400 text-sm">14.1 ms/frame</span>
                </div>
              </div>
            </div>
          </div>

          <!-- SUB 2.6: MEDIA PROTECTION (MP) -->
          <div v-if="activeOperSub === 'mp'" class="space-y-4 animate-in fade-in duration-100">
            <div class="p-4 rounded-xl bg-[#0c1222] border border-[#1e293b]">
              <div class="flex items-center justify-between mb-3">
                <div class="flex items-center gap-2">
                  <ShieldCheck class="w-5 h-5 text-emerald-400" />
                  <h3 class="font-display font-bold text-sm uppercase text-white">
                    Media Protection (MP): Verifikasi Keaslian Bukti Rekaman & Sanitasi
                  </h3>
                </div>
                <span class="px-2 py-0.5 rounded text-[10px] font-mono bg-emerald-500/20 text-emerald-300 border border-emerald-500/40">
                  NIST MP-3 / MP-6
                </span>
              </div>
              <p class="text-xs text-slate-300 mb-4">
                Melindungi media penyimpanan digital dan membuktikan keaslian rekaman video CCTV (*chain of custody*) menggunakan verifikasi segel hash SHA-256 terhadap log audit yang tidak dapat diubah.
              </p>

              <!-- Media Verification Tool -->
              <div class="p-4 rounded-lg bg-[#060913] border border-[#1e293b] space-y-3">
                <h4 class="font-mono font-bold text-xs text-slate-200 uppercase flex items-center gap-1.5">
                  <Hash class="w-4 h-4 text-sky-400" />
                  Alat Uji Validasi Hash Rekaman CCTV (MP-3):
                </h4>
                <p class="text-[11px] text-slate-400">
                  Tempelkan (*paste*) nilai checksum SHA-256 dari berkas video rekaman CCTV yang diunduh untuk memverifikasi apakah berkas tersebut otentik dan tercatat dalam sistem.
                </p>
                <div class="flex gap-2">
                  <input
                    v-model="mediaHashInput"
                    type="text"
                    placeholder="Contoh: a8f4b1e9c2d3..."
                    class="flex-1 bg-black/60 border border-[#1e293b] rounded px-3 py-1.5 text-xs font-mono text-emerald-300 focus:outline-none focus:border-[#38bdf8]"
                  />
                  <button
                    type="button"
                    class="px-4 py-1.5 rounded bg-[#0284c7] hover:bg-[#0369a1] text-white font-mono font-bold text-xs uppercase border border-black transition-colors"
                    :disabled="isVerifyingMedia"
                    @click="verifyMediaProtectionHash"
                  >
                    Verifikasi Keaslian
                  </button>
                </div>

                <div
                  v-if="mediaVerifyResult"
                  class="p-3 rounded-lg border text-xs font-mono"
                  :class="mediaVerifyResult.verified ? 'bg-emerald-950/40 border-emerald-500/40 text-emerald-300' : 'bg-rose-950/40 border-rose-500/40 text-rose-300'"
                >
                  <div class="flex items-center gap-1.5 font-bold">
                    <component :is="mediaVerifyResult.verified ? CheckCircle2 : AlertCircle" class="w-4 h-4" />
                    {{ mediaVerifyResult.message }}
                  </div>
                  <div v-if="mediaVerifyResult.match" class="text-[11px] text-slate-300 mt-1">
                    Direkam oleh: {{ mediaVerifyResult.match.username }} &bull; Waktu: {{ mediaVerifyResult.match.timestamp }} &bull; Berkas: {{ mediaVerifyResult.match.details?.filename }}
                  </div>
                </div>
              </div>
            </div>
          </div>

          <!-- SUB 2.7: PHYSICAL & ENVIRONMENTAL PROTECTION (PE) -->
          <div v-if="activeOperSub === 'pe'" class="space-y-4 animate-in fade-in duration-100">
            <div class="p-4 rounded-xl bg-[#0c1222] border border-[#1e293b]">
              <div class="flex items-center justify-between mb-3">
                <div class="flex items-center gap-2">
                  <Flame class="w-5 h-5 text-amber-400" />
                  <h3 class="font-display font-bold text-sm uppercase text-white">
                    Physical & Environmental Protection (PE): Fasilitas Server & Tiang CCTV
                  </h3>
                </div>
                <span class="px-2 py-0.5 rounded text-[10px] font-mono bg-amber-500/20 text-amber-300 border border-amber-500/40">
                  NIST PE-3 / PE-10 / PE-14
                </span>
              </div>
              <p class="text-xs text-slate-300 mb-4">
                Membatasi akses fisik ke ruang server data center, memantau lingkungan (suhu, pencegah kebakaran FM-200), serta proteksi fisik tiang kamera di lapangan.
              </p>

              <div class="grid grid-cols-1 sm:grid-cols-2 md:grid-cols-4 gap-3 text-xs font-mono">
                <div class="p-3 rounded-lg bg-[#060913] border border-[#1e293b]">
                  <span class="text-[10px] text-slate-400 uppercase block">Suhu Ruang Server (PE-14)</span>
                  <span class="font-bold text-emerald-400 text-sm flex items-center gap-1 mt-0.5">
                    <Thermometer class="w-4 h-4" /> 20.5 °C (Optimal)
                  </span>
                  <span class="text-[10px] text-slate-400 block mt-0.5">Kelembaban: 45% RH</span>
                </div>
                <div class="p-3 rounded-lg bg-[#060913] border border-[#1e293b]">
                  <span class="text-[10px] text-slate-400 uppercase block">Pemadam Api Gas (PE-13)</span>
                  <span class="font-bold text-emerald-400 text-sm flex items-center gap-1 mt-0.5">
                    <CheckCircle2 class="w-4 h-4" /> FM-200 Clean Agent
                  </span>
                  <span class="text-[10px] text-slate-400 block mt-0.5">Status: Siaga Otomatis</span>
                </div>
                <div class="p-3 rounded-lg bg-[#060913] border border-[#1e293b]">
                  <span class="text-[10px] text-slate-400 uppercase block">Catu Daya Cadangan (PE-11)</span>
                  <span class="font-bold text-sky-400 text-sm flex items-center gap-1 mt-0.5">
                    <BatteryCharging class="w-4 h-4" /> UPS 100% (4.5 Jam)
                  </span>
                  <span class="text-[10px] text-slate-400 block mt-0.5">Genset Auto-Transfer Switch</span>
                </div>
                <div class="p-3 rounded-lg bg-[#060913] border border-[#1e293b]">
                  <span class="text-[10px] text-slate-400 uppercase block">Sensor Tiang Lapangan</span>
                  <span class="font-bold text-emerald-400 text-sm flex items-center gap-1 mt-0.5">
                    <ShieldCheck class="w-4 h-4" /> 436 Titik Terpantau
                  </span>
                  <span class="text-[10px] text-slate-400 block mt-0.5">0 Insiden Tampering Fisik</span>
                </div>
              </div>
            </div>
          </div>

          <!-- SUB 2.8: PERSONNEL SECURITY (PS) -->
          <div v-if="activeOperSub === 'ps'" class="space-y-4 animate-in fade-in duration-100">
            <div class="p-4 rounded-xl bg-[#0c1222] border border-[#1e293b]">
              <div class="flex items-center justify-between mb-3">
                <div class="flex items-center gap-2">
                  <Users class="w-5 h-5 text-sky-400" />
                  <h3 class="font-display font-bold text-sm uppercase text-white">
                    Personnel Security (PS): Skrining Latar Belakang & Pencabutan Akses
                  </h3>
                </div>
                <span class="px-2 py-0.5 rounded text-[10px] font-mono bg-sky-500/20 text-sky-300 border border-sky-500/40">
                  NIST PS-3 / PS-4 / PS-7
                </span>
              </div>
              <p class="text-xs text-slate-300 mb-4">
                Memastikan seluruh personel yang mengoperasikan sistem telah melalui pemeriksaan latar belakang (*background check*), menandatangani pakta kerahasiaan (*NDA*), dan akses langsung dicabut saat mutasi/keluar.
              </p>

              <!-- Personnel Roster Table -->
              <div class="rounded-lg border border-[#1e293b] overflow-hidden bg-[#060913]">
                <table class="w-full text-left text-xs font-mono">
                  <thead class="bg-[#111c35] text-slate-300 uppercase text-[10px]">
                    <tr>
                      <th class="p-2.5">Nama & Jabatan</th>
                      <th class="p-2.5">Instansi</th>
                      <th class="p-2.5">Clearance</th>
                      <th class="p-2.5">Skrining BSSN</th>
                      <th class="p-2.5">Status Akses</th>
                    </tr>
                  </thead>
                  <tbody class="divide-y divide-[#1e293b]/60">
                    <tr class="hover:bg-[#111c35]/40 text-[11px]">
                      <td class="p-2.5 font-bold text-white">Dr. Ir. Hendra Gunawan (Lead Admin)</td>
                      <td class="p-2.5 text-slate-400">Diskominfo Bandung</td>
                      <td class="p-2.5 text-emerald-400">Top Secret (Level 4)</td>
                      <td class="p-2.5 text-emerald-300">TERVERIFIKASI</td>
                      <td class="p-2.5 text-emerald-400 font-bold">AKTIF</td>
                    </tr>
                    <tr class="hover:bg-[#111c35]/40 text-[11px]">
                      <td class="p-2.5 font-bold text-white">Budi Santoso, S.Tr (Operator Lalu Lintas)</td>
                      <td class="p-2.5 text-slate-400">Dishub Kota Bandung</td>
                      <td class="p-2.5 text-sky-400">Secret (Level 3)</td>
                      <td class="p-2.5 text-emerald-300">TERVERIFIKASI</td>
                      <td class="p-2.5 text-emerald-400 font-bold">AKTIF</td>
                    </tr>
                    <tr class="hover:bg-[#111c35]/40 text-[11px]">
                      <td class="p-2.5 font-bold text-white">Rina Marlina, M.Kom (Lead Auditor)</td>
                      <td class="p-2.5 text-slate-400">Inspektorat / BSSN</td>
                      <td class="p-2.5 text-amber-400">Confidential (Level 2)</td>
                      <td class="p-2.5 text-emerald-300">TERVERIFIKASI</td>
                      <td class="p-2.5 text-emerald-400 font-bold">AKTIF</td>
                    </tr>
                  </tbody>
                </table>
              </div>
            </div>
          </div>

          <!-- SUB 2.9: SYSTEM & INFORMATION INTEGRITY (SI) -->
          <div v-if="activeOperSub === 'si'" class="space-y-4 animate-in fade-in duration-100">
            <div class="p-4 rounded-xl bg-[#0c1222] border border-[#1e293b]">
              <div class="flex items-center justify-between mb-3">
                <div class="flex items-center gap-2">
                  <CheckCircle2 class="w-5 h-5 text-emerald-400" />
                  <h3 class="font-display font-bold text-sm uppercase text-white">
                    System & Information Integrity (SI): Verifikasi Aset & Anti-Malware
                  </h3>
                </div>
                <span class="px-2 py-0.5 rounded text-[10px] font-mono bg-emerald-500/20 text-emerald-300 border border-emerald-500/40">
                  NIST SI-2 / SI-3 / SI-7
                </span>
              </div>
              <p class="text-xs text-slate-300 mb-4">
                Mendeteksi, melaporkan, dan mencegah modifikasi tidak sah terhadap berkas inti sistem (*file integrity monitoring* / FIM) serta model bobot YOLO.
              </p>

              <div class="p-3 rounded-lg bg-[#060913] border border-[#1e293b] flex items-center justify-between mb-4">
                <div>
                  <span class="font-bold text-xs font-mono text-slate-200 block">Pemeriksaan Integritas Berkas Realtime (SI-7)</span>
                  <span class="text-[11px] text-slate-400">Menghitung ulang hash SHA-256 berkas dataset CCTV, model YOLO, dan rantai audit.</span>
                </div>
                <button
                  type="button"
                  class="px-3.5 py-1.5 rounded bg-[#0284c7] hover:bg-[#0369a1] text-white font-mono font-bold text-xs uppercase border border-black transition-colors flex items-center gap-1.5"
                  :disabled="isCheckingIntegrity"
                  @click="triggerIntegrityCheck"
                >
                  <RefreshCw class="w-3.5 h-3.5" :class="isCheckingIntegrity ? 'animate-spin' : ''" />
                  <span>Pindai Ulang Integritas</span>
                </button>
              </div>

              <!-- Integrity Asset Cards -->
              <div class="grid grid-cols-1 md:grid-cols-3 gap-3 text-xs font-mono">
                <div
                  v-for="asset in integrityResult?.assets"
                  :key="asset.asset"
                  class="p-3 rounded-lg bg-[#060913] border border-[#1e293b] space-y-1.5"
                >
                  <div class="flex items-center justify-between">
                    <span class="font-bold text-slate-200 truncate">{{ asset.asset }}</span>
                    <span
                      class="px-1.5 py-0.2 rounded text-[9px] font-bold"
                      :class="asset.status === 'INTEGRAL' ? 'bg-emerald-500/20 text-emerald-300' : 'bg-rose-500/20 text-rose-300'"
                    >
                      {{ asset.status }}
                    </span>
                  </div>
                  <div class="text-[10px] text-slate-400 break-all">
                    SHA-256: {{ asset.sha256.slice(0, 24) }}...
                  </div>
                </div>
              </div>
            </div>
          </div>
        </div>

        <!-- ========================================================================= -->
        <!-- PILLAR 3: KONTROL MANAJEMEN (MANAGEMENT CONTROLS)                         -->
        <!-- ========================================================================= -->
        <div v-if="activeTab === 'management'" class="space-y-4">
          <!-- Sub-navigation for Management Controls -->
          <div class="flex items-center gap-1.5 border-b border-[#1e293b] pb-2 overflow-x-auto text-xs font-mono">
            <button
              v-for="sub in [
                { id: 'ca', label: 'Certification & Assessment (CA)' },
                { id: 'pl', label: 'Security Planning (PL)' },
                { id: 'ra', label: 'Risk Assessment (RA)' },
                { id: 'sa', label: 'Services Acquisition (SA)' }
              ]"
              :key="sub.id"
              class="px-3 py-1.5 rounded-lg border transition-all whitespace-nowrap"
              :class="activeMgmtSub === sub.id ? 'bg-[#d97706] text-white border-black font-bold shadow-comic-sm' : 'bg-[#0f172a] text-slate-300 border-[#1e293b] hover:bg-[#1e293b]'"
              @click="activeMgmtSub = sub.id as any"
            >
              {{ sub.label }}
            </button>
          </div>

          <!-- SUB 3.1: CERTIFICATION & ASSESSMENT (CA) -->
          <div v-if="activeMgmtSub === 'ca'" class="space-y-4 animate-in fade-in duration-100">
            <div class="p-4 rounded-xl bg-[#0c1222] border border-[#1e293b]">
              <div class="flex items-center justify-between mb-3">
                <div class="flex items-center gap-2">
                  <Award class="w-5 h-5 text-amber-400" />
                  <h3 class="font-display font-bold text-sm uppercase text-white">
                    Certification, Accreditation & Assessments (CA): Otorisasi Operasional
                  </h3>
                </div>
                <span class="px-2 py-0.5 rounded text-[10px] font-mono bg-amber-500/20 text-amber-300 border border-amber-500/40">
                  NIST CA-2 / CA-3 / CA-6
                </span>
              </div>
              <p class="text-xs text-slate-300 mb-4">
                Melakukan evaluasi berkala untuk memastikan kontrol keamanan bekerja efektif dan memberikan otorisasi resmi bahwa sistem layak beroperasi (*Authority to Operate / ATO*).
              </p>

              <!-- ATO Certificate Card -->
              <div class="p-4 rounded-xl bg-gradient-to-br from-[#1e1b4b] to-[#0f172a] border-2 border-amber-500/60 shadow-comic-sm space-y-3 font-mono">
                <div class="flex items-center justify-between border-b border-amber-500/30 pb-2">
                  <div>
                    <span class="text-[10px] text-amber-300 uppercase block font-bold tracking-widest">SERTIFIKAT AKREDITASI RESMI</span>
                    <span class="text-sm font-bold text-white">AUTHORITY TO OPERATE (ATO) - BANDUNG SMART CITY</span>
                  </div>
                  <span class="px-2.5 py-1 rounded bg-emerald-500/20 text-emerald-300 border border-emerald-500/50 text-xs font-bold">
                    STATUS: AKTIF & SAH
                  </span>
                </div>
                <div class="grid grid-cols-1 sm:grid-cols-3 gap-2 text-xs">
                  <div>
                    <span class="text-slate-400 block text-[10px]">Nomor Registrasi ATO:</span>
                    <span class="font-bold text-amber-300">ATO-BDO-CCTV-2026-ACTIVE</span>
                  </div>
                  <div>
                    <span class="text-slate-400 block text-[10px]">Otoritas Penilai:</span>
                    <span class="font-bold text-white">Diskominfo & Tim CSIRT Jabar</span>
                  </div>
                  <div>
                    <span class="text-slate-400 block text-[10px]">Masa Berlaku:</span>
                    <span class="font-bold text-white">15 Nov 2026 s/d 15 Nov 2027</span>
                  </div>
                </div>
              </div>
            </div>
          </div>

          <!-- SUB 3.2: SECURITY PLANNING (PL) -->
          <div v-if="activeMgmtSub === 'pl'" class="space-y-4 animate-in fade-in duration-100">
            <div class="p-4 rounded-xl bg-[#0c1222] border border-[#1e293b]">
              <div class="flex items-center justify-between mb-3">
                <div class="flex items-center gap-2">
                  <ClipboardCheck class="w-5 h-5 text-sky-400" />
                  <h3 class="font-display font-bold text-sm uppercase text-white">
                    Planning (PL): Rencana Keamanan Sistem Informasi (SSP)
                  </h3>
                </div>
                <span class="px-2 py-0.5 rounded text-[10px] font-mono bg-sky-500/20 text-sky-300 border border-sky-500/40">
                  NIST PL-2 / PL-8
                </span>
              </div>
              <p class="text-xs text-slate-300 mb-4">
                Menyusun, mendokumentasikan, dan memperbarui rencana keamanan sistem informasi (*System Security Plan*) organisasi secara menyeluruh.
              </p>

              <div class="grid grid-cols-1 md:grid-cols-2 gap-3 text-xs font-mono">
                <div class="p-3 rounded-lg bg-[#060913] border border-[#1e293b] space-y-2">
                  <span class="text-slate-400 uppercase text-[10px] block">Klasifikasi Data CCTV Bandung</span>
                  <ul class="text-[11px] text-slate-300 space-y-1">
                    <li>&bull; <strong class="text-emerald-400">Publik:</strong> Lokasi & Nama Kamera CCTV Jalan Raya</li>
                    <li>&bull; <strong class="text-sky-400">Internal:</strong> Log Telemetri & Statistik Kepadatan Lalu Lintas</li>
                    <li>&bull; <strong class="text-rose-400">Rahasia:</strong> Rekaman Forensik Kriminal & Kunci Kredensial</li>
                  </ul>
                </div>
                <div class="p-3 rounded-lg bg-[#060913] border border-[#1e293b] space-y-2">
                  <span class="text-slate-400 uppercase text-[10px] block">Jadwal Tinjauan Rencana Keamanan (SSP)</span>
                  <div class="text-[11px] text-slate-300 space-y-1">
                    <div>Pembaruan Terakhir: <span class="text-white font-bold">10 November 2026</span></div>
                    <div>Jadwal Tinjauan Berikutnya: <span class="text-amber-400 font-bold">Mei 2027</span></div>
                    <div>Penanggung Jawab: CISO & Koordinator CSIRT Kota Bandung</div>
                  </div>
                </div>
              </div>
            </div>
          </div>

          <!-- SUB 3.3: RISK ASSESSMENT (RA) -->
          <div v-if="activeMgmtSub === 'ra'" class="space-y-4 animate-in fade-in duration-100">
            <div class="p-4 rounded-xl bg-[#0c1222] border border-[#1e293b]">
              <div class="flex items-center justify-between mb-3">
                <div class="flex items-center gap-2">
                  <ShieldAlert class="w-5 h-5 text-rose-400" />
                  <h3 class="font-display font-bold text-sm uppercase text-white">
                    Risk Assessment (RA): Penilaian Risiko & Matriks Ancaman
                  </h3>
                </div>
                <span class="px-2 py-0.5 rounded text-[10px] font-mono bg-rose-500/20 text-rose-300 border border-rose-500/40">
                  NIST RA-3 / RA-5
                </span>
              </div>
              <p class="text-xs text-slate-300 mb-4">
                Mengidentifikasi serta menilai tingkat risiko terhadap aset dan operasional organisasi akibat potensi ancaman siber dan kerentanan sistem.
              </p>

              <!-- 5x5 Risk Evaluation Table -->
              <div class="rounded-lg border border-[#1e293b] overflow-hidden bg-[#060913]">
                <table class="w-full text-left text-xs font-mono">
                  <thead class="bg-[#111c35] text-slate-300 uppercase text-[10px]">
                    <tr>
                      <th class="p-2.5">Skenario Ancaman</th>
                      <th class="p-2.5">Kemungkinan (Likelihood)</th>
                      <th class="p-2.5">Dampak (Impact)</th>
                      <th class="p-2.5">Level Risiko</th>
                      <th class="p-2.5">Mitigasi Kontrol</th>
                    </tr>
                  </thead>
                  <tbody class="divide-y divide-[#1e293b]/60 text-[11px]">
                    <tr class="hover:bg-[#111c35]/40">
                      <td class="p-2.5 font-bold text-white">Serangan DDoS pada Stream API</td>
                      <td class="p-2.5 text-amber-300">Tinggi (4/5)</td>
                      <td class="p-2.5 text-slate-300">Sedang (3/5)</td>
                      <td class="p-2.5"><span class="px-1.5 py-0.5 rounded bg-amber-500/20 text-amber-300 font-bold">SEDANG</span></td>
                      <td class="p-2.5 text-slate-400">Cloudflare DDoS Shield & Rate Limiting (SC-7)</td>
                    </tr>
                    <tr class="hover:bg-[#111c35]/40">
                      <td class="p-2.5 font-bold text-white">Rekayasa & Pemalsuan Video Bukti</td>
                      <td class="p-2.5 text-emerald-300">Rendah (2/5)</td>
                      <td class="p-2.5 text-rose-300">Tinggi (4/5)</td>
                      <td class="p-2.5"><span class="px-1.5 py-0.5 rounded bg-emerald-500/20 text-emerald-300 font-bold">TERMITIGASI</span></td>
                      <td class="p-2.5 text-slate-400">Segel SHA-256 Otomatis & Log Rantai HMAC (MP-3)</td>
                    </tr>
                    <tr class="hover:bg-[#111c35]/40">
                      <td class="p-2.5 font-bold text-white">Pencurian Kredensial Administrator</td>
                      <td class="p-2.5 text-emerald-300">Rendah (2/5)</td>
                      <td class="p-2.5 text-rose-400">Kritis (5/5)</td>
                      <td class="p-2.5"><span class="px-1.5 py-0.5 rounded bg-emerald-500/20 text-emerald-300 font-bold">TERMITIGASI</span></td>
                      <td class="p-2.5 text-slate-400">Wajib MFA TOTP, IP Pinning & Audit Trail (IA-2)</td>
                    </tr>
                    <tr class="hover:bg-[#111c35]/40">
                      <td class="p-2.5 font-bold text-white">Kerusakan Fisik Server & Bencana Alam</td>
                      <td class="p-2.5 text-emerald-300">Sangat Rendah (1/5)</td>
                      <td class="p-2.5 text-rose-400">Kritis (5/5)</td>
                      <td class="p-2.5"><span class="px-1.5 py-0.5 rounded bg-emerald-500/20 text-emerald-300 font-bold">TERMITIGASI</span></td>
                      <td class="p-2.5 text-slate-400">Disaster Recovery RTO 30m & Backup Dingin (CP-9)</td>
                    </tr>
                  </tbody>
                </table>
              </div>
            </div>
          </div>

          <!-- SUB 3.4: SYSTEM & SERVICES ACQUISITION (SA) -->
          <div v-if="activeMgmtSub === 'sa'" class="space-y-4 animate-in fade-in duration-100">
            <div class="p-4 rounded-xl bg-[#0c1222] border border-[#1e293b]">
              <div class="flex items-center justify-between mb-3">
                <div class="flex items-center gap-2">
                  <Layers class="w-5 h-5 text-sky-400" />
                  <h3 class="font-display font-bold text-sm uppercase text-white">
                    System and Services Acquisition (SA): Keamanan Rantai Pasok Vendor
                  </h3>
                </div>
                <span class="px-2 py-0.5 rounded text-[10px] font-mono bg-sky-500/20 text-sky-300 border border-sky-500/40">
                  NIST SA-4 / SA-9 / SA-11
                </span>
              </div>
              <p class="text-xs text-slate-300 mb-4">
                Memastikan aspek keamanan dan kepatuhan SLA sudah diperhitungkan sejak tahap pengadaan, pembelian, atau pengembangan sistem oleh vendor pihak ketiga.
              </p>

              <!-- Vendor Registry Table -->
              <div class="rounded-lg border border-[#1e293b] overflow-hidden bg-[#060913]">
                <table class="w-full text-left text-xs font-mono">
                  <thead class="bg-[#111c35] text-slate-300 uppercase text-[10px]">
                    <tr>
                      <th class="p-2.5">Penyedia / Vendor</th>
                      <th class="p-2.5">Layanan Disuplai</th>
                      <th class="p-2.5">Target SLA</th>
                      <th class="p-2.5">Audit Keamanan</th>
                      <th class="p-2.5">Status Persetujuan</th>
                    </tr>
                  </thead>
                  <tbody class="divide-y divide-[#1e293b]/60 text-[11px]">
                    <tr class="hover:bg-[#111c35]/40">
                      <td class="p-2.5 font-bold text-white">Diskominfo Kota Bandung</td>
                      <td class="p-2.5 text-slate-400">Jaringan Fiber Optic & Intranet Pemkot</td>
                      <td class="p-2.5 text-sky-400">99.9% Uptime</td>
                      <td class="p-2.5 text-emerald-300">ISO 27001 Lulus</td>
                      <td class="p-2.5 text-emerald-400 font-bold">APPROVED (SA-4)</td>
                    </tr>
                    <tr class="hover:bg-[#111c35]/40">
                      <td class="p-2.5 font-bold text-white">Dishub Kota Bandung</td>
                      <td class="p-2.5 text-slate-400">Tiang & Kamera Lapangan ATCS</td>
                      <td class="p-2.5 text-sky-400">99.5% Uptime</td>
                      <td class="p-2.5 text-emerald-300">Inspeksi Lapangan Q4</td>
                      <td class="p-2.5 text-emerald-400 font-bold">APPROVED (SA-4)</td>
                    </tr>
                    <tr class="hover:bg-[#111c35]/40">
                      <td class="p-2.5 font-bold text-white">Ultralytics Inc. (YOLOv8)</td>
                      <td class="p-2.5 text-slate-400">AI Computer Vision Model Engine</td>
                      <td class="p-2.5 text-sky-400">Inference &lt; 20ms</td>
                      <td class="p-2.5 text-emerald-300">SBOM & Hash Valid</td>
                      <td class="p-2.5 text-emerald-400 font-bold">APPROVED (SA-11)</td>
                    </tr>
                  </tbody>
                </table>
              </div>
            </div>
          </div>
        </div>
      </div>

      <!-- MODAL FOOTER -->
      <div class="px-4 py-3 bg-[#060913] border-t-2 border-[#1e293b] flex items-center justify-between text-xs font-mono text-slate-400">
        <div class="flex items-center gap-2">
          <span class="w-2 h-2 rounded-full bg-emerald-400 animate-pulse"></span>
          <span>Seluruh 17 Kontrol Keamanan Aktif &amp; Terpantau Realtime</span>
        </div>
        <button
          type="button"
          class="px-4 py-1.5 rounded bg-[#111c35] hover:bg-[#1e293b] text-slate-200 font-display font-bold uppercase border border-[#1e293b] transition-colors"
          @click="closeModal"
        >
          Tutup Panel
        </button>
      </div>
    </div>
  </div>
</template>
