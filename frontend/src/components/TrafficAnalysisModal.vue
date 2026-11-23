<script setup lang="ts">
import { computed, onMounted, onBeforeUnmount } from 'vue'
import {
  X,
  Sparkles,
  RefreshCw,
  AlertCircle,
  Car,
  Bike,
  Bus,
  Truck,
  CheckCircle2,
  Clock,
  Scan,
  SlidersHorizontal
} from 'lucide-vue-next'
import { useCctvStore } from '@/stores/cctvStore'
import SpiderOrnaments from '@/components/SpiderOrnaments.vue'

const store = useCctvStore()

const analysis = computed(() => store.currentAnalysis)

const statusBannerConfig = computed(() => {
  const status = analysis.value?.status
  if (status === 'Kosong') {
    return {
      label: 'KOSONG // LANCAR JAYA',
      desc: '0–5 kendaraan terdeteksi pada frame saat ini. Arus lalu lintas sangat lengang.',
      classes: 'bg-emerald-500 text-slate-950 border-black'
    }
  }
  if (status === 'Normal') {
    return {
      label: 'NORMAL // ARUS TERKENDALI',
      desc: '6–15 kendaraan terdeteksi pada frame saat ini. Kepadatan lalu lintas dalam batas wajar.',
      classes: 'bg-amber-400 text-slate-950 border-black'
    }
  }
  return {
    label: 'MACET // KEPADATAN TINGGI',
    desc: 'Lebih dari 15 kendaraan terdeteksi pada frame saat ini. Disarankan mencari jalur alternatif.',
    classes: 'bg-rose-600 text-white border-black'
  }
})

function closeModal() {
  store.isAnalysisModalOpen = false
}

function handleKeydown(e: KeyboardEvent) {
  if (e.key === 'Escape' && store.isAnalysisModalOpen) {
    closeModal()
  }
}

onMounted(() => {
  window.addEventListener('keydown', handleKeydown)
})

onBeforeUnmount(() => {
  window.removeEventListener('keydown', handleKeydown)
})
</script>

<template>
  <div
    v-if="store.isAnalysisModalOpen"
    class="fixed inset-0 z-50 flex items-center justify-center p-4 bg-black/80 backdrop-blur-sm"
    role="dialog"
    aria-modal="true"
    aria-labelledby="yolov8-modal-title"
    @click.self="closeModal"
  >
    <div
      class="comic-panel w-full max-w-xl rounded-xl overflow-hidden bg-[#0b1120] border-2 border-[#38bdf8] shadow-comic-lg text-slate-100 max-h-[90vh] flex flex-col"
    >
      <!-- Modal Header -->
      <div
        class="relative shrink-0 flex items-center justify-between px-4 py-3 bg-[#155e95] border-b-2 border-black"
      >
        <!-- Decorative Web Corner -->
        <SpiderOrnaments
          type="web-corner"
          :size="60"
          class="absolute top-0 right-12 pointer-events-none opacity-30"
        />

        <div class="flex items-center gap-2.5">
          <SpiderOrnaments type="logo" :size="32" />
          <div>
            <h2
              id="yolov8-modal-title"
              class="font-display font-bold text-base uppercase tracking-wider text-white"
            >
              YOLOv8 Traffic Intelligence
            </h2>
            <p class="text-[11px] font-mono text-amber-200 truncate max-w-xs sm:max-w-sm">
              {{ store.activeCamera?.name || 'CCTV Bandung' }}
            </p>
          </div>
        </div>

        <button
          type="button"
          aria-label="Tutup dialog analisis lalu lintas"
          class="p-1.5 rounded bg-[#060913] hover:bg-[#e11d48] text-slate-200 hover:text-white border-2 border-black transition-colors duration-150 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#f59e0b]"
          @click="closeModal"
        >
          <X class="w-4 h-4" aria-hidden="true" />
        </button>
      </div>

      <!-- Modal Body (Scrollable) -->
      <div class="p-5 space-y-4 overflow-y-auto flex-1">
        <!-- Loading State -->
        <div
          v-if="store.isAnalyzing"
          class="py-8 flex flex-col items-center justify-center text-center"
          aria-live="polite"
        >
          <RefreshCw class="w-10 h-10 text-[#f59e0b] animate-spin mb-3" aria-hidden="true" />
          <h3 class="font-display font-bold text-base uppercase text-white">
            Mengambil Frame Snapshot &amp; Menjalankan YOLOv8...
          </h3>
          <p class="text-xs font-mono text-slate-300 mt-1 max-w-sm">
            Deteksi kelas kendaraan COCO (Motor, Mobil, Bus, Truk) dengan peningkatan recall kendaraan roda dua &amp; kontras rendah.
          </p>
        </div>

        <!-- Error State -->
        <div
          v-else-if="store.analysisError"
          class="p-4 rounded-lg bg-rose-950/80 border-2 border-rose-500 text-rose-100 space-y-3"
          role="alert"
        >
          <div class="flex items-start gap-2.5">
            <AlertCircle class="w-5 h-5 text-rose-400 shrink-0 mt-0.5" aria-hidden="true" />
            <div>
              <h3 class="font-display font-bold text-sm uppercase">
                Gagal Menganalisis Snapshot Stream
              </h3>
              <p class="text-xs text-rose-200 mt-1 leading-relaxed">
                {{ store.analysisError }}
              </p>
            </div>
          </div>
          <button
            type="button"
            class="inline-flex items-center gap-1.5 px-3 py-1.5 rounded bg-[#f59e0b] text-slate-950 font-display font-bold text-xs uppercase border-2 border-black shadow-comic-sm"
            @click="store.analyzeActiveCameraTraffic()"
          >
            <RefreshCw class="w-3.5 h-3.5" aria-hidden="true" />
            Coba Analisis Ulang
          </button>
        </div>

        <!-- Success Result State -->
        <template v-else-if="analysis">
          <!-- Status Banner -->
          <div
            class="p-3.5 rounded-lg border-2 shadow-comic flex items-start justify-between gap-3"
            :class="statusBannerConfig.classes"
          >
            <div class="space-y-1">
              <div class="flex items-center gap-1.5 font-display font-extrabold text-base uppercase tracking-wider">
                <CheckCircle2 class="w-5 h-5 shrink-0" aria-hidden="true" />
                <span>{{ statusBannerConfig.label }}</span>
              </div>
              <p class="text-xs font-medium leading-relaxed opacity-95">
                {{ statusBannerConfig.desc }}
              </p>
            </div>
            <div
              class="px-3 py-1.5 rounded bg-black/90 text-white border border-white/20 text-center shrink-0"
            >
              <span class="block text-[10px] font-mono uppercase text-slate-300">TOTAL</span>
              <span class="font-mono font-bold text-xl tabular-nums text-[#f59e0b]">
                {{ analysis.total_vehicles }}
              </span>
            </div>
          </div>

          <!-- Chibi Spider-Man Reaction & Comic Speech Card -->
          <div
            class="p-2.5 rounded-lg bg-[#060913] border-2 border-black shadow-comic-sm flex items-center gap-3"
          >
            <div class="shrink-0 p-1 rounded-full bg-[#e11d48] border border-black shadow-comic-sm animate-spidey-bob">
              <SpiderOrnaments type="logo" :size="26" />
            </div>
            <div class="text-xs font-mono leading-tight">
              <span class="text-amber-400 font-bold block mb-0.5">CHIBI SPIDEY TIKET MONITOR:</span>
              <p v-if="analysis.status === 'Kosong'" class="text-emerald-300">
                "Jalanan lengang banget kawan! Asyik dan aman buat meluncur tanpa hambatan!" 🕸️
              </p>
              <p v-else-if="analysis.status === 'Normal'" class="text-amber-200">
                "Kepadatan lalu lintas terpantau wajar dan terkendali. Tetap tertib berkendara!" 🕷️
              </p>
              <p v-else class="text-rose-300 animate-pulse font-semibold">
                "⚡ SPIDER-SENSE TINGLING! Terdeteksi antrean padat, yuk ambil rute alternatif!" ⚡
              </p>
            </div>
          </div>

          <!-- 4 Vehicle Class Cards (Mobil, Motor, Bus, Truk) -->
          <div class="grid grid-cols-2 sm:grid-cols-4 gap-2.5">
            <div class="p-3 rounded-lg bg-[#060913] border-2 border-[#1e293b] flex flex-col justify-between">
              <div class="flex items-center justify-between text-slate-300 mb-1">
                <span class="text-[11px] font-mono uppercase">Mobil</span>
                <Car class="w-4 h-4 text-[#38bdf8]" aria-hidden="true" />
              </div>
              <p class="font-mono font-bold text-2xl tabular-nums text-white">
                {{ analysis.breakdown.car }}
              </p>
              <span class="text-[10px] font-mono text-slate-400">COCO ID: 2</span>
            </div>

            <div class="p-3 rounded-lg bg-[#060913] border-2 border-amber-500/50 flex flex-col justify-between bg-amber-950/20">
              <div class="flex items-center justify-between text-amber-300 mb-1">
                <span class="text-[11px] font-mono uppercase font-bold">Motor</span>
                <Bike class="w-4 h-4 text-amber-400" aria-hidden="true" />
              </div>
              <p class="font-mono font-bold text-2xl tabular-nums text-amber-300">
                {{ analysis.breakdown.motorcycle }}
              </p>
              <span class="text-[10px] font-mono text-amber-400/80">COCO ID: 1 &amp; 3 (Tinggi Recall)</span>
            </div>

            <div class="p-3 rounded-lg bg-[#060913] border-2 border-[#1e293b] flex flex-col justify-between">
              <div class="flex items-center justify-between text-slate-300 mb-1">
                <span class="text-[11px] font-mono uppercase">Bus</span>
                <Bus class="w-4 h-4 text-emerald-400" aria-hidden="true" />
              </div>
              <p class="font-mono font-bold text-2xl tabular-nums text-white">
                {{ analysis.breakdown.bus }}
              </p>
              <span class="text-[10px] font-mono text-slate-400">COCO ID: 5</span>
            </div>

            <div class="p-3 rounded-lg bg-[#060913] border-2 border-[#1e293b] flex flex-col justify-between">
              <div class="flex items-center justify-between text-slate-300 mb-1">
                <span class="text-[11px] font-mono uppercase">Truk</span>
                <Truck class="w-4 h-4 text-rose-400" aria-hidden="true" />
              </div>
              <p class="font-mono font-bold text-2xl tabular-nums text-white">
                {{ analysis.breakdown.truck }}
              </p>
              <span class="text-[10px] font-mono text-slate-400">COCO ID: 7</span>
            </div>
          </div>

          <!-- Line-Crossing Traffic Flow Section (from Vehicle-Detection-System) -->
          <div
            v-if="analysis.counting_line"
            class="p-3 rounded-lg bg-gradient-to-br from-[#060913] to-[#111c35] border border-amber-500/40 shadow-comic-sm"
          >
            <div class="flex items-center justify-between text-xs font-mono mb-2">
              <span class="flex items-center gap-1.5 text-amber-300 font-bold uppercase">
                <SlidersHorizontal class="w-4 h-4 text-amber-400" />
                Arus Garis Hitung Otomatis (Line-Crossing)
              </span>
              <span class="text-[10px] text-amber-400 font-mono">
                Posisi: {{ Math.round(analysis.counting_line.line_y * 100) }}%
              </span>
            </div>
            <div class="grid grid-cols-3 gap-2 text-center font-mono">
              <div class="p-2 rounded bg-[#060913] border border-[#1e293b]">
                <div class="text-[10px] uppercase text-slate-400">Total Melintas</div>
                <div class="text-xl font-bold text-white tabular-nums">
                  {{ analysis.counting_line.total_crossed }}
                </div>
              </div>
              <div class="p-2 rounded bg-[#060913] border border-[#1e293b]">
                <div class="text-[10px] uppercase text-emerald-400">Arah A (Masuk)</div>
                <div class="text-xl font-bold text-emerald-300 tabular-nums">
                  {{ analysis.counting_line.dir_a_count }}
                </div>
              </div>
              <div class="p-2 rounded bg-[#060913] border border-[#1e293b]">
                <div class="text-[10px] uppercase text-sky-400">Arah B (Keluar)</div>
                <div class="text-xl font-bold text-sky-300 tabular-nums">
                  {{ analysis.counting_line.dir_b_count }}
                </div>
              </div>
            </div>
          </div>

          <!-- Detections List Preview (with Confidence scores 0-1) -->
          <div
            v-if="analysis.detections && analysis.detections.length > 0"
            class="space-y-2 p-3 rounded-lg bg-[#060913] border border-[#1e293b]"
          >
            <div class="flex items-center justify-between text-xs font-mono">
              <span class="flex items-center gap-1.5 text-slate-200 font-bold uppercase">
                <Scan class="w-3.5 h-3.5 text-[#38bdf8]" />
                Objek Terdeteksi ({{ analysis.detections.length }} Kotak Prediksi)
              </span>
              <span class="text-[10px] text-slate-400">Koordinat Bounding Box Normalisasi 0-1</span>
            </div>

            <div class="max-h-36 overflow-y-auto divide-y divide-[#1e293b]/60 text-xs font-mono">
              <div
                v-for="(det, idx) in analysis.detections"
                :key="idx"
                class="py-1.5 flex items-center justify-between gap-2"
              >
                <div class="flex items-center gap-2">
                  <span
                    class="px-1.5 py-0.5 rounded text-[10px] font-bold uppercase border"
                    :class="
                      det.class_name === 'motorcycle'
                        ? 'bg-amber-400 text-slate-950 border-black'
                        : det.class_name === 'car'
                        ? 'bg-[#38bdf8] text-slate-950 border-black'
                        : det.class_name === 'bus'
                        ? 'bg-emerald-400 text-slate-950 border-black'
                        : 'bg-rose-500 text-white border-black'
                    "
                  >
                    {{ det.label }}
                  </span>
                  <span class="text-slate-300">
                    Box: [{{ det.bbox_normalized.map((n) => n.toFixed(2)).join(', ') }}]
                  </span>
                </div>
                <span class="font-bold tabular-nums text-amber-300">
                  Akurasi: {{ (det.confidence * 100).toFixed(0) }}% ({{ det.confidence.toFixed(2) }})
                </span>
              </div>
            </div>
          </div>

          <!-- Timestamp & Model Metadata -->
          <div
            class="flex flex-wrap items-center justify-between gap-2 pt-2 border-t border-[#1e293b] text-xs font-mono text-slate-300"
          >
            <span class="inline-flex items-center gap-1.5 tabular-nums">
              <Clock class="w-3.5 h-3.5 text-[#38bdf8]" aria-hidden="true" />
              <span>Waktu Analisis: {{ analysis.analyzed_at }}</span>
            </span>
            <span class="px-2 py-0.5 rounded bg-[#111c35] text-[#f59e0b] border border-[#1e293b]">
              YOLOv8n + Enhanced Motorcycle Recall
            </span>
          </div>
        </template>
      </div>

      <!-- Modal Footer -->
      <div
        class="shrink-0 flex items-center justify-end gap-2.5 px-4 py-3 bg-[#060913] border-t-2 border-[#1e293b]"
      >
        <button
          type="button"
          :disabled="store.isAnalyzing"
          class="inline-flex items-center gap-1.5 px-3.5 py-1.5 rounded bg-[#e11d48] hover:bg-[#f43f5e] text-white font-display font-bold text-xs uppercase border-2 border-black shadow-comic-sm disabled:opacity-50 transition-colors duration-150 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#f59e0b]"
          @click="store.analyzeActiveCameraTraffic()"
        >
          <RefreshCw class="w-3.5 h-3.5" :class="store.isAnalyzing ? 'animate-spin' : ''" aria-hidden="true" />
          <span>Scan Frame Baru</span>
        </button>
        <button
          type="button"
          class="px-3.5 py-1.5 rounded bg-[#111c35] hover:bg-[#1e293b] text-slate-200 font-display font-bold text-xs uppercase border-2 border-[#1e293b] transition-colors duration-150 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#f59e0b]"
          @click="closeModal"
        >
          Tutup
        </button>
      </div>
    </div>
  </div>
</template>
