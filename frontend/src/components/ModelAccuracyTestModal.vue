<script setup lang="ts">
import { ref, computed, watch, onMounted, onBeforeUnmount } from 'vue'
import {
  X,
  Upload,
  Image as ImageIcon,
  Film,
  Sparkles,
  RefreshCw,
  Play,
  Pause,
  Sliders,
  Car,
  Bike,
  Bus,
  Truck,
  Eye,
  EyeOff,
  Camera,
  CheckCircle2,
  AlertCircle,
  FileCheck,
  RotateCcw
} from 'lucide-vue-next'
import { useCctvStore } from '@/stores/cctvStore'
import SpiderOrnaments from '@/components/SpiderOrnaments.vue'
import type { DetectionBox, TrafficAnalysis } from '@/types/cctv'

const store = useCctvStore()

const fileInputRef = ref<HTMLInputElement | null>(null)
const uploadedFile = ref<File | null>(null)
const mediaType = ref<'none' | 'image' | 'video'>('none')
const mediaUrl = ref<string | null>(null)

// Video player & tracking state
const videoRef = ref<HTMLVideoElement | null>(null)
const isVideoPlaying = ref<boolean>(false)
const videoDuration = ref<number>(0)
const videoCurrentTime = ref<number>(0)
let videoTrackingTimer: ReturnType<typeof setInterval> | null = null
let isFrameProcessing = false

// Image detection state
const imageElementRef = ref<HTMLImageElement | null>(null)
const isImageLoading = ref<boolean>(false)

// YOLO Detection Results
const isAnalyzing = ref<boolean>(false)
const analysisResult = ref<TrafficAnalysis | null>(null)
const inferenceTimeMs = ref<number>(0)

// Test & Model Settings
const confidenceThreshold = ref<number>(0.15)
const showBoxes = ref<boolean>(true)
const showLabels = ref<boolean>(true)
const selectedClassFilter = ref<string>('all')

const offscreenCanvas = document.createElement('canvas')
const offscreenCtx = offscreenCanvas.getContext('2d')

const filteredDetections = computed(() => {
  if (!analysisResult.value?.detections) return []
  return analysisResult.value.detections.filter((d) => {
    if (selectedClassFilter.value !== 'all' && d.class_name !== selectedClassFilter.value) {
      return false
    }
    return d.confidence >= confidenceThreshold.value
  })
})

const filteredBreakdown = computed(() => {
  const bd = { motorcycle: 0, car: 0, bus: 0, truck: 0 }
  for (const d of filteredDetections.value) {
    if (d.class_name in bd) {
      bd[d.class_name as keyof typeof bd]++
    }
  }
  return bd
})

function getBoxBorderClass(className: string) {
  switch (className) {
    case 'motorcycle':
      return 'border-amber-400 bg-amber-400/15 shadow-[0_0_8px_rgba(245,158,11,0.6)]'
    case 'car':
      return 'border-[#38bdf8] bg-[#38bdf8]/15 shadow-[0_0_8px_rgba(56,189,248,0.6)]'
    case 'bus':
      return 'border-emerald-400 bg-emerald-400/15 shadow-[0_0_8px_rgba(52,211,153,0.6)]'
    case 'truck':
      return 'border-rose-500 bg-rose-500/15 shadow-[0_0_8px_rgba(244,63,94,0.6)]'
    default:
      return 'border-white bg-white/10'
  }
}

function getBoxLabelClass(className: string) {
  switch (className) {
    case 'motorcycle':
      return 'bg-amber-400 text-slate-950 border-black'
    case 'car':
      return 'bg-[#38bdf8] text-slate-950 border-black'
    case 'bus':
      return 'bg-emerald-400 text-slate-950 border-black'
    case 'truck':
      return 'bg-rose-600 text-white border-black'
    default:
      return 'bg-slate-900 text-white border-slate-700'
  }
}

function triggerFileInput() {
  fileInputRef.value?.click()
}

function handleFileSelect(e: Event) {
  const target = e.target as HTMLInputElement
  const file = target.files?.[0]
  if (file) {
    loadTestFile(file)
  }
}

function handleFileDrop(e: DragEvent) {
  e.preventDefault()
  const file = e.dataTransfer?.files?.[0]
  if (file) {
    loadTestFile(file)
  }
}

function loadTestFile(file: File) {
  stopVideoTracking()
  if (mediaUrl.value) {
    URL.revokeObjectURL(mediaUrl.value)
  }

  uploadedFile.value = file
  mediaUrl.value = URL.createObjectURL(file)
  analysisResult.value = null

  if (file.type.startsWith('image/')) {
    mediaType.value = 'image'
  } else if (file.type.startsWith('video/')) {
    mediaType.value = 'video'
  } else {
    alert('Format berkas tidak didukung. Harap pilih gambar (JPG, PNG, WebP) atau video (MP4, WebM).')
    mediaType.value = 'none'
  }
}

// Analyze a static image frame
async function analyzeImageFile() {
  if (!imageElementRef.value || mediaType.value !== 'image') return

  isAnalyzing.value = true
  const img = imageElementRef.value
  const startTime = performance.now()

  try {
    offscreenCanvas.width = img.naturalWidth || 1280
    offscreenCanvas.height = img.naturalHeight || 720
    offscreenCtx?.drawImage(img, 0, 0, offscreenCanvas.width, offscreenCanvas.height)

    const blob = await new Promise<Blob | null>((resolve) =>
      offscreenCanvas.toBlob(resolve, 'image/jpeg', 0.9)
    )
    if (!blob) throw new Error('Gagal mengekstrak frame gambar')

    const res = await fetch(`/api/track-frame?conf=${confidenceThreshold.value}&reset=true`, {
      method: 'POST',
      headers: { 'Content-Type': 'image/jpeg' },
      body: blob
    })

    if (!res.ok) throw new Error(`Server error: ${res.statusText}`)
    const data: TrafficAnalysis = await res.json()
    analysisResult.value = data
    inferenceTimeMs.value = Math.round(performance.now() - startTime)
  } catch (err: any) {
    console.error('Image analysis error:', err)
    alert(`Gagal menganalisis gambar: ${err.message}`)
  } finally {
    isAnalyzing.value = false
  }
}

// Analyze current video frame during playback
async function processCurrentVideoFrame() {
  const v = videoRef.value
  if (!v || v.paused || v.ended || isFrameProcessing) return

  isFrameProcessing = true
  const startTime = performance.now()

  try {
    offscreenCanvas.width = v.videoWidth || 640
    offscreenCanvas.height = v.videoHeight || 360
    offscreenCtx?.drawImage(v, 0, 0, offscreenCanvas.width, offscreenCanvas.height)

    const blob = await new Promise<Blob | null>((resolve) =>
      offscreenCanvas.toBlob(resolve, 'image/jpeg', 0.8)
    )
    if (blob) {
      const res = await fetch(`/api/track-frame?conf=${confidenceThreshold.value}&reset=false`, {
        method: 'POST',
        headers: { 'Content-Type': 'image/jpeg' },
        body: blob
      })
      if (res.ok) {
        const data: TrafficAnalysis = await res.json()
        analysisResult.value = data
        inferenceTimeMs.value = Math.round(performance.now() - startTime)
      }
    }
  } catch {
    // ignore frame drop in video loop
  } finally {
    isFrameProcessing = false
  }
}

function startVideoTracking() {
  if (videoTrackingTimer) clearInterval(videoTrackingTimer)
  videoTrackingTimer = setInterval(() => {
    processCurrentVideoFrame()
  }, 120) // ~8-10 FPS tracking loop
}

function stopVideoTracking() {
  if (videoTrackingTimer) {
    clearInterval(videoTrackingTimer)
    videoTrackingTimer = null
  }
  isFrameProcessing = false
}

function toggleVideoPlay() {
  const v = videoRef.value
  if (!v) return
  if (v.paused) {
    v.play()
    isVideoPlaying.value = true
    startVideoTracking()
  } else {
    v.pause()
    isVideoPlaying.value = false
    stopVideoTracking()
  }
}

function onVideoTimeUpdate() {
  if (videoRef.value) {
    videoCurrentTime.value = videoRef.value.currentTime
    videoDuration.value = videoRef.value.duration || 0
  }
}

function onVideoSeek(e: Event) {
  const target = e.target as HTMLInputElement
  if (videoRef.value) {
    videoRef.value.currentTime = Number(target.value)
    // Run single detection on scrubbed frame
    setTimeout(() => {
      processCurrentVideoFrame()
    }, 50)
  }
}

// Sample CCTV Snapshot Test
async function grabActiveCctvSnapshot() {
  stopVideoTracking()
  if (mediaUrl.value) URL.revokeObjectURL(mediaUrl.value)

  const activeCam = store.activeCamera
  if (!activeCam) return

  isAnalyzing.value = true
  mediaType.value = 'image'
  uploadedFile.value = new File([], `Snapshot_${activeCam.name}.jpg`, { type: 'image/jpeg' })

  try {
    const res = await fetch('/api/analyze-traffic', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        camera_id: activeCam.id,
        camera_name: activeCam.name,
        stream_url: activeCam.url
      })
    })

    if (!res.ok) throw new Error('Snapshot gagal diambil dari CCTV.')
    const data: TrafficAnalysis = await res.json()
    analysisResult.value = data

    // Also set proxy frame to display
    const proxiedStream = store.getProxiedStreamUrl(activeCam.url)
    mediaUrl.value = proxiedStream
  } catch (err: any) {
    alert(`Snapshot CCTV gagal: ${err.message}`)
  } finally {
    isAnalyzing.value = false
  }
}

function formatDuration(sec: number): string {
  if (isNaN(sec)) return '00:00'
  const m = Math.floor(sec / 60)
    .toString()
    .padStart(2, '0')
  const s = Math.floor(sec % 60)
    .toString()
    .padStart(2, '0')
  return `${m}:${s}`
}

function formatFileSize(bytes: number): string {
  if (bytes < 1024) return `${bytes} B`
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`
  return `${(bytes / (1024 * 1024)).toFixed(2)} MB`
}

function closeModal() {
  stopVideoTracking()
  if (mediaUrl.value) {
    URL.revokeObjectURL(mediaUrl.value)
    mediaUrl.value = null
  }
  store.isTestModalOpen = false
}

function handleKeydown(e: KeyboardEvent) {
  if (e.key === 'Escape' && store.isTestModalOpen) {
    closeModal()
  }
}

watch(confidenceThreshold, () => {
  if (mediaType.value === 'image' && imageElementRef.value) {
    analyzeImageFile()
  }
})

onMounted(() => {
  window.addEventListener('keydown', handleKeydown)
})

onBeforeUnmount(() => {
  window.removeEventListener('keydown', handleKeydown)
  stopVideoTracking()
  if (mediaUrl.value) {
    URL.revokeObjectURL(mediaUrl.value)
  }
})
</script>

<template>
  <div
    v-if="store.isTestModalOpen"
    class="fixed inset-0 z-50 flex items-center justify-center p-2 sm:p-4 bg-black/85 backdrop-blur-sm select-none"
    role="dialog"
    aria-modal="true"
    aria-labelledby="test-modal-title"
    @click.self="closeModal"
  >
    <!-- Modal Container -->
    <div
      class="comic-panel relative w-full max-w-5xl max-h-[92vh] flex flex-col rounded-xl overflow-hidden bg-[#0b1120] border-2 border-[#38bdf8] shadow-comic-lg text-slate-100 animate-in fade-in zoom-in-95 duration-150"
    >
      <!-- Modal Top Tactical Header -->
      <header
        class="flex items-center justify-between gap-3 px-4 py-3 bg-[#111c35] border-b-2 border-black shrink-0"
      >
        <div class="flex items-center gap-2.5">
          <div
            class="flex items-center justify-center w-8 h-8 rounded-lg bg-[#e11d48] text-white border-2 border-black shadow-comic-sm"
          >
            <Sparkles class="w-4 h-4" />
          </div>
          <div>
            <h2
              id="test-modal-title"
              class="font-display font-extrabold text-sm sm:text-base tracking-wider uppercase text-white flex items-center gap-2 leading-none"
            >
              <span>LAB UJI AKURASI AI // TEST DETEKSI KENDARAAN</span>
            </h2>
            <p class="text-[11px] font-mono text-slate-300 mt-0.5 flex items-center gap-1.5 flex-wrap">
              <span>Uji akurasi YOLOv8 &amp; ByteTrack pada gambar atau video kustom</span>
              <span class="px-1.5 py-0.2 rounded bg-emerald-500/20 text-emerald-300 border border-emerald-500/40 text-[9px] font-bold">
                Model Aktif: best.pt
              </span>
            </p>
          </div>
        </div>

        <button
          type="button"
          aria-label="Tutup Lab Uji Akurasi"
          class="p-1 rounded bg-[#060913] hover:bg-rose-600 text-white border border-black shadow-comic-sm transition-colors"
          @click="closeModal"
        >
          <X class="w-4 h-4" />
        </button>
      </header>

      <!-- Scrollable Main Content -->
      <div class="flex-1 overflow-y-auto p-3 sm:p-4 space-y-3">
        <!-- Hidden Native File Input -->
        <input
          ref="fileInputRef"
          type="file"
          accept="image/*,video/*"
          class="hidden"
          @change="handleFileSelect"
        />

        <!-- Top Control & Action Bar: Upload Buttons, CCTV Snapshot, Confidence Slider -->
        <div
          class="flex flex-wrap items-center justify-between gap-2 p-2.5 rounded-lg bg-[#060913] border-2 border-[#1e293b]"
        >
          <div class="flex flex-wrap items-center gap-2">
            <!-- Upload Button -->
            <button
              type="button"
              class="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-md bg-[#e11d48] hover:bg-[#f43f5e] text-white font-display font-bold text-xs uppercase border-2 border-black shadow-comic-sm transition-transform active:scale-95"
              @click="triggerFileInput"
            >
              <Upload class="w-3.5 h-3.5" />
              <span>Unggah Gambar / Video</span>
            </button>

            <!-- CCTV Snapshot Quick Button -->
            <button
              type="button"
              class="inline-flex items-center gap-1.5 px-2.5 py-1.5 rounded-md bg-[#111c35] hover:bg-[#1e293b] text-[#38bdf8] font-display font-bold text-xs uppercase border border-[#1e293b] shadow-comic-sm transition-colors"
              title="Gunakan cuplikan dari CCTV aktif saat ini untuk pengujian"
              @click="grabActiveCctvSnapshot"
            >
              <Camera class="w-3.5 h-3.5" />
              <span>Snapshot CCTV Aktif</span>
            </button>

            <!-- Active file info pill -->
            <div
              v-if="uploadedFile"
              class="inline-flex items-center gap-1.5 px-2.5 py-1 rounded bg-[#111c35] border border-black text-xs font-mono text-slate-200"
            >
              <ImageIcon v-if="mediaType === 'image'" class="w-3.5 h-3.5 text-emerald-400" />
              <Film v-else-if="mediaType === 'video'" class="w-3.5 h-3.5 text-[#38bdf8]" />
              <span class="max-w-[140px] sm:max-w-xs truncate">{{ uploadedFile.name }}</span>
              <span class="text-slate-500">({{ formatFileSize(uploadedFile.size) }})</span>
            </div>
          </div>

          <!-- Confidence Threshold Slider -->
          <div class="flex items-center gap-2 text-xs font-mono text-slate-300">
            <span class="text-[11px] font-bold text-amber-400">Ambang Keyakinan:</span>
            <input
              v-model.number="confidenceThreshold"
              type="range"
              min="0.05"
              max="0.80"
              step="0.05"
              class="w-24 sm:w-28 accent-[#f59e0b] cursor-pointer"
            />
            <span class="font-bold text-white tabular-nums bg-[#111c35] px-1.5 py-0.5 rounded border border-[#1e293b]">
              {{ Math.round(confidenceThreshold * 100) }}%
            </span>
          </div>
        </div>

        <!-- Empty Upload State if no file selected yet -->
        <div
          v-if="mediaType === 'none'"
          class="flex flex-col items-center justify-center p-8 sm:p-12 border-2 border-dashed border-[#1e293b] rounded-xl bg-[#060913]/60 text-center hover:border-[#38bdf8] transition-colors cursor-pointer"
          @click="triggerFileInput"
          @dragover.prevent
          @drop="handleFileDrop"
        >
          <div
            class="w-14 h-14 rounded-full bg-rose-950/80 border-2 border-rose-500 shadow-comic flex items-center justify-center mb-3"
          >
            <Upload class="w-7 h-7 text-rose-400" />
          </div>
          <h3 class="font-display font-bold text-base sm:text-lg text-white uppercase">
            Tarik &amp; Lepas Berkas Gambar atau Video ke Sini
          </h3>
          <p class="text-xs sm:text-sm text-slate-300 max-w-md mt-1">
            Mendukung gambar (<span class="text-emerald-400 font-mono">JPG, PNG, WebP</span>) atau video rekaman
            lalu lintas (<span class="text-sky-400 font-mono">MP4, WebM, MOV</span>).
          </p>
          <div class="mt-4 flex flex-wrap gap-2 justify-center">
            <button
              type="button"
              class="px-4 py-2 rounded-md bg-[#e11d48] text-white font-display font-bold text-xs uppercase tracking-wider border-2 border-black shadow-comic-sm hover:bg-[#f43f5e]"
            >
              Pilih Berkas Komputer
            </button>
            <button
              type="button"
              class="px-4 py-2 rounded-md bg-[#111c35] text-[#38bdf8] font-display font-bold text-xs uppercase tracking-wider border border-[#38bdf8] shadow-comic-sm hover:bg-[#1e293b]"
              @click.stop="grabActiveCctvSnapshot"
            >
              Gunakan Snapshot CCTV Bandung
            </button>
          </div>
        </div>

        <!-- Workspace Stage: Media Display + Detection Overlay -->
        <div v-else class="grid grid-cols-1 lg:grid-cols-[1fr_320px] gap-3">
          <!-- Left Media Viewer (Image Canvas or HTML5 Video with Bounding Box Overlay) -->
          <div class="flex flex-col gap-2">
            <!-- Viewport Container with 16:9 Aspect Ratio -->
            <div
              class="relative w-full aspect-video bg-black rounded-lg overflow-hidden border-2 border-black shadow-comic flex items-center justify-center"
            >
              <!-- IMAGE DISPLAY -->
              <template v-if="mediaType === 'image'">
                <img
                  ref="imageElementRef"
                  :src="mediaUrl || ''"
                  alt="Uji Gambar CCTV"
                  crossorigin="anonymous"
                  class="w-full h-full object-contain select-none"
                  @load="analyzeImageFile"
                />
              </template>

              <!-- VIDEO DISPLAY -->
              <template v-else-if="mediaType === 'video'">
                <video
                  ref="videoRef"
                  :src="mediaUrl || ''"
                  playsinline
                  crossorigin="anonymous"
                  class="w-full h-full object-contain select-none"
                  @timeupdate="onVideoTimeUpdate"
                  @loadedmetadata="onVideoTimeUpdate"
                  @ended="stopVideoTracking"
                ></video>
              </template>

              <!-- DYNAMIC BOUNDING BOX OVERLAY -->
              <div
                v-if="showBoxes && filteredDetections.length > 0"
                class="absolute inset-0 pointer-events-none z-10 overflow-hidden"
              >
                <div
                  v-for="(det, idx) in filteredDetections"
                  :key="det.track_id ? `test-${det.track_id}` : `det-${idx}`"
                  class="absolute border-2 transition-all duration-75"
                  :class="getBoxBorderClass(det.class_name)"
                  :style="{
                    left: `${det.bbox_normalized[0] * 100}%`,
                    top: `${det.bbox_normalized[1] * 100}%`,
                    width: `${(det.bbox_normalized[2] - det.bbox_normalized[0]) * 100}%`,
                    height: `${(det.bbox_normalized[3] - det.bbox_normalized[1]) * 100}%`
                  }"
                >
                  <span
                    v-if="showLabels"
                    class="absolute -top-5 left-0 px-1 py-0.2 text-[9px] font-mono font-bold uppercase rounded-t border border-b-0 whitespace-nowrap shadow-comic-sm leading-none"
                    :class="getBoxLabelClass(det.class_name)"
                  >
                    {{ det.label }} {{ Math.round(det.confidence * 100) }}%{{
                      det.track_id ? ` #${det.track_id}` : ''
                    }}
                  </span>
                </div>
              </div>

              <!-- Analyzing Spinner Overlay -->
              <div
                v-if="isAnalyzing"
                class="absolute inset-0 bg-black/60 z-20 flex flex-col items-center justify-center p-4 text-center"
              >
                <RefreshCw class="w-8 h-8 text-[#38bdf8] animate-spin mb-2" />
                <p class="font-display font-bold text-xs uppercase text-white tracking-wider">
                  Menjalankan Deteksi AI YOLOv8...
                </p>
              </div>
            </div>

            <!-- Video Playback Bar (Shown only if Video) -->
            <div
              v-if="mediaType === 'video'"
              class="flex items-center gap-2 p-2 rounded-lg bg-[#060913] border border-[#1e293b]"
            >
              <button
                type="button"
                class="p-1.5 rounded bg-[#e11d48] text-white hover:bg-[#f43f5e] transition-colors"
                @click="toggleVideoPlay"
              >
                <Pause v-if="isVideoPlaying" class="w-4 h-4" />
                <Play v-else class="w-4 h-4" />
              </button>

              <span class="text-[11px] font-mono text-slate-300 tabular-nums">
                {{ formatDuration(videoCurrentTime) }} / {{ formatDuration(videoDuration) }}
              </span>

              <!-- Video scrubber range input -->
              <input
                type="range"
                min="0"
                :max="videoDuration || 100"
                step="0.1"
                :value="videoCurrentTime"
                class="flex-1 accent-[#38bdf8] cursor-pointer"
                @input="onVideoSeek"
              />

              <button
                type="button"
                class="p-1 px-2 rounded bg-[#111c35] text-slate-300 hover:text-white border border-[#1e293b] text-xs font-mono"
                title="Pindai Ulang Frame Ini"
                @click="processCurrentVideoFrame"
              >
                <RefreshCw class="w-3.5 h-3.5" />
              </button>
            </div>

            <!-- Visual Toggle Options (Box ON/OFF, Labels ON/OFF) -->
            <div class="flex flex-wrap items-center justify-between gap-2 text-xs font-mono">
              <div class="flex items-center gap-2">
                <button
                  type="button"
                  class="inline-flex items-center gap-1 px-2 py-1 rounded border text-[11px] font-display font-bold uppercase transition-colors"
                  :class="
                    showBoxes
                      ? 'bg-[#38bdf8] text-slate-950 border-black shadow-comic-sm'
                      : 'bg-[#060913] text-slate-400 border-[#1e293b]'
                  "
                  @click="showBoxes = !showBoxes"
                >
                  <Eye v-if="showBoxes" class="w-3.5 h-3.5" />
                  <EyeOff v-else class="w-3.5 h-3.5" />
                  <span>Kotak AI: {{ showBoxes ? 'ON' : 'OFF' }}</span>
                </button>

                <button
                  type="button"
                  class="inline-flex items-center gap-1 px-2 py-1 rounded border text-[11px] font-display font-bold uppercase transition-colors"
                  :class="
                    showLabels
                      ? 'bg-amber-400 text-slate-950 border-black shadow-comic-sm'
                      : 'bg-[#060913] text-slate-400 border-[#1e293b]'
                  "
                  @click="showLabels = !showLabels"
                >
                  <span>Label &amp; Skor: {{ showLabels ? 'ON' : 'OFF' }}</span>
                </button>
              </div>

              <!-- Re-Scan button for image -->
              <button
                v-if="mediaType === 'image'"
                type="button"
                :disabled="isAnalyzing"
                class="inline-flex items-center gap-1 px-2.5 py-1 rounded bg-[#111c35] hover:bg-[#1e293b] text-slate-200 border border-[#1e293b] text-xs font-mono"
                @click="analyzeImageFile"
              >
                <RefreshCw class="w-3 h-3" :class="isAnalyzing ? 'animate-spin' : ''" />
                <span>Pindai Ulang</span>
              </button>
            </div>
          </div>

          <!-- Right Analysis & Accuracy Report Panel -->
          <div class="flex flex-col gap-2.5 bg-[#060913] p-3 rounded-lg border-2 border-[#1e293b]">
            <div class="flex items-center justify-between border-b border-[#1e293b] pb-2">
              <span class="font-display font-bold text-xs uppercase tracking-wider text-white">
                Hasil Deteksi Model
              </span>
              <span
                v-if="inferenceTimeMs > 0"
                class="px-1.5 py-0.5 text-[10px] font-mono text-emerald-400 bg-emerald-950/60 border border-emerald-500/40 rounded"
              >
                ⚡ {{ inferenceTimeMs }} ms
              </span>
            </div>

            <!-- Vehicle Summary Counters -->
            <div class="grid grid-cols-2 gap-1.5 text-xs font-mono">
              <!-- Motorcycle -->
              <button
                type="button"
                class="p-2 rounded border text-left transition-colors"
                :class="
                  selectedClassFilter === 'motorcycle'
                    ? 'bg-amber-950/90 border-amber-400 text-amber-200'
                    : 'bg-[#111c35] border-[#1e293b] text-slate-300 hover:border-slate-500'
                "
                @click="selectedClassFilter = selectedClassFilter === 'motorcycle' ? 'all' : 'motorcycle'"
              >
                <div class="flex items-center justify-between">
                  <span class="text-[10px] font-bold uppercase text-amber-400">Motor</span>
                  <Bike class="w-3.5 h-3.5 text-amber-400" />
                </div>
                <div class="font-extrabold text-base text-white mt-0.5">
                  {{ filteredBreakdown.motorcycle }}
                </div>
              </button>

              <!-- Car -->
              <button
                type="button"
                class="p-2 rounded border text-left transition-colors"
                :class="
                  selectedClassFilter === 'car'
                    ? 'bg-sky-950/90 border-sky-400 text-sky-200'
                    : 'bg-[#111c35] border-[#1e293b] text-slate-300 hover:border-slate-500'
                "
                @click="selectedClassFilter = selectedClassFilter === 'car' ? 'all' : 'car'"
              >
                <div class="flex items-center justify-between">
                  <span class="text-[10px] font-bold uppercase text-sky-400">Mobil</span>
                  <Car class="w-3.5 h-3.5 text-sky-400" />
                </div>
                <div class="font-extrabold text-base text-white mt-0.5">
                  {{ filteredBreakdown.car }}
                </div>
              </button>

              <!-- Bus -->
              <button
                type="button"
                class="p-2 rounded border text-left transition-colors"
                :class="
                  selectedClassFilter === 'bus'
                    ? 'bg-emerald-950/90 border-emerald-400 text-emerald-200'
                    : 'bg-[#111c35] border-[#1e293b] text-slate-300 hover:border-slate-500'
                "
                @click="selectedClassFilter = selectedClassFilter === 'bus' ? 'all' : 'bus'"
              >
                <div class="flex items-center justify-between">
                  <span class="text-[10px] font-bold uppercase text-emerald-400">Bus</span>
                  <Bus class="w-3.5 h-3.5 text-emerald-400" />
                </div>
                <div class="font-extrabold text-base text-white mt-0.5">
                  {{ filteredBreakdown.bus }}
                </div>
              </button>

              <!-- Truck -->
              <button
                type="button"
                class="p-2 rounded border text-left transition-colors"
                :class="
                  selectedClassFilter === 'truck'
                    ? 'bg-rose-950/90 border-rose-400 text-rose-200'
                    : 'bg-[#111c35] border-[#1e293b] text-slate-300 hover:border-slate-500'
                "
                @click="selectedClassFilter = selectedClassFilter === 'truck' ? 'all' : 'truck'"
              >
                <div class="flex items-center justify-between">
                  <span class="text-[10px] font-bold uppercase text-rose-400">Truk</span>
                  <Truck class="w-3.5 h-3.5 text-rose-400" />
                </div>
                <div class="font-extrabold text-base text-white mt-0.5">
                  {{ filteredBreakdown.truck }}
                </div>
              </button>
            </div>

            <!-- Total Detected & Status -->
            <div
              class="flex items-center justify-between p-2 rounded bg-[#111c35] border border-[#1e293b] text-xs font-mono"
            >
              <span class="text-slate-300">Total Terdeteksi:</span>
              <span class="font-extrabold text-sm text-emerald-400 tabular-nums">
                {{ filteredDetections.length }} Kendaraan
              </span>
            </div>

            <!-- List of Detected Objects with Confidence Score -->
            <div class="flex-1 min-h-[140px] max-h-[180px] overflow-y-auto divide-y divide-[#1e293b] border border-[#1e293b] rounded bg-[#060913]">
              <div
                v-if="filteredDetections.length === 0"
                class="p-4 text-center text-xs text-slate-500 font-mono"
              >
                Tidak ada objek terdeteksi pada ambang keyakinan {{ Math.round(confidenceThreshold * 100) }}%.
              </div>
              <div
                v-for="(det, i) in filteredDetections"
                :key="i"
                class="flex items-center justify-between p-1.5 px-2 text-[11px] font-mono hover:bg-[#111c35]"
              >
                <div class="flex items-center gap-1.5">
                  <span
                    class="w-2 h-2 rounded-full"
                    :class="
                      det.class_name === 'motorcycle'
                        ? 'bg-amber-400'
                        : det.class_name === 'bus'
                        ? 'bg-emerald-400'
                        : det.class_name === 'truck'
                        ? 'bg-rose-400'
                        : 'bg-[#38bdf8]'
                    "
                  />
                  <span class="font-bold text-white">{{ det.label }}</span>
                  <span v-if="det.track_id" class="text-slate-400">#{{ det.track_id }}</span>
                </div>
                <span class="font-bold text-amber-300 tabular-nums">
                  {{ (det.confidence * 100).toFixed(0) }}%
                </span>
              </div>
            </div>

            <!-- Model Evaluation Tips for Custom Training -->
            <div class="p-2 rounded bg-[#111c35]/70 border border-[#1e293b] text-[10px] text-slate-300 space-y-1">
              <div class="font-bold text-amber-400 uppercase flex items-center gap-1">
                <Sparkles class="w-3 h-3" />
                <span>Tips Evaluasi Model:</span>
              </div>
              <p class="leading-relaxed">
                Jika motor sering luput pada rekaman malam hari, coba turunkan ambang batas ke
                <span class="font-mono text-amber-300">10-15%</span>. Saat melatih model kustom baru, perbanyak anotasi motor berboncengan dari sudut CCTV tinggi.
              </p>
            </div>
          </div>
        </div>
      </div>
    </div>
  </div>
</template>

