<script setup lang="ts">
import { ref, watch, onMounted, onBeforeUnmount, computed } from 'vue'
import Hls from 'hls.js'
import {
  Sparkles,
  Star,
  MapPin,
  RefreshCw,
  VideoOff,
  Radio,
  AlertCircle,
  Car,
  Bike,
  Bus,
  Truck,
  Maximize2,
  Minimize2,
  ChevronDown,
  ChevronUp,
  Volume2,
  VolumeX,
  Activity,
  Eye,
  EyeOff,
  Circle,
  Square,
  Download,
  CheckCircle2,
  Film,
  Clock,
  X,
  ShieldCheck,
  Copy,
  Check
} from 'lucide-vue-next'
import { useCctvStore } from '@/stores/cctvStore'
import SpiderOrnaments from '@/components/SpiderOrnaments.vue'
import type { TrafficAnalysis } from '@/types/cctv'

const store = useCctvStore()

const isPlayerMinimized = ref<boolean>(false)
const videoRef = ref<HTMLVideoElement | null>(null)
const playerContainerRef = ref<HTMLDivElement | null>(null)
const isBuffering = ref<boolean>(false)
const streamError = ref<string | null>(null)
const isMuted = ref<boolean>(true)
let hlsInstance: Hls | null = null

// Offscreen frame capture canvas for YOLO 10 FPS tracking
let offscreenCanvas: HTMLCanvasElement | null = null
let offscreenCtx: CanvasRenderingContext2D | null = null

// WebSocket & tracking loop state (10 FPS / per 0.1s)
let trackingWs: WebSocket | null = null
let isTrackingLoopRunning = false
let trackingFrameTimeout: ReturnType<typeof setTimeout> | null = null
let isFrameInFlight = false

// =========================================================================
// Recording Feature State (MediaRecorder + Canvas Stream Composite)
// =========================================================================
export type RecordMode = 'clean' | 'hud'
const currentRecordMode = ref<RecordMode>('clean')
const showRecordMenu = ref<boolean>(false)

const isRecording = ref<boolean>(false)
const recordingDurationSec = ref<number>(0)
let recordingTimer: ReturnType<typeof setInterval> | null = null
let mediaRecorderInstance: MediaRecorder | null = null
let recordedChunks: Blob[] = []
let recordCanvas: HTMLCanvasElement | null = null
let recordCtx: CanvasRenderingContext2D | null = null
let recordRafId: number | null = null
let recordStream: MediaStream | null = null

// Recording completed modal state
const showRecordSuccessModal = ref<boolean>(false)
const recordedBlobUrl = ref<string | null>(null)
const recordedBlob = ref<Blob | null>(null)
const recordFilename = ref<string>('')
const recordSizeFormatted = ref<string>('')
const recordedSha256 = ref<string>('')
const isCopiedHash = ref<boolean>(false)

async function computeBlobSha256(blob: Blob): Promise<string> {
  const buffer = await blob.arrayBuffer()
  const hashBuffer = await crypto.subtle.digest('SHA-256', buffer)
  const hashArray = Array.from(new Uint8Array(hashBuffer))
  return hashArray.map((b) => b.toString(16).padStart(2, '0')).join('')
}

async function copySha256() {
  if (!recordedSha256.value) return
  try {
    await navigator.clipboard.writeText(recordedSha256.value)
    isCopiedHash.value = true
    setTimeout(() => {
      isCopiedHash.value = false
    }, 2000)
  } catch (e) {
    console.error('Failed to copy hash:', e)
  }
}

const camera = computed(() => store.activeCamera)
const isFavorited = computed(() => (camera.value ? store.isFavorite(camera.value.id) : false))
const formattedIndex = computed(() =>
  camera.value ? `#${String(camera.value.id).padStart(3, '0')}` : '#000'
)

const activeDetections = computed(() => {
  if (store.currentAnalysis?.camera_id !== camera.value?.id) return []
  return store.currentAnalysis?.detections || []
})

const statusBadgeClasses = computed(() => {
  if (!camera.value || camera.value.status === 'OFFLINE') {
    return 'bg-rose-600 text-white border-black'
  }
  return 'bg-emerald-500 text-slate-950 border-black'
})

const congestionBadgeClasses = computed(() => {
  const status = store.currentAnalysis?.status
  if (status === 'Kosong') return 'bg-emerald-500 text-slate-950 border-black'
  if (status === 'Normal') return 'bg-amber-400 text-slate-950 border-black'
  if (status === 'Macet') return 'bg-rose-600 text-white border-black'
  return 'bg-slate-800 text-slate-200 border-slate-600'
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

function formatDuration(sec: number): string {
  const m = Math.floor(sec / 60)
    .toString()
    .padStart(2, '0')
  const s = (sec % 60).toString().padStart(2, '0')
  return `${m}:${s}`
}

function formatFileSize(bytes: number): string {
  if (bytes < 1024) return `${bytes} B`
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`
  return `${(bytes / (1024 * 1024)).toFixed(2)} MB`
}

function destroyHls() {
  if (hlsInstance) {
    hlsInstance.destroy()
    hlsInstance = null
  }
}

function loadStream() {
  destroyHls()
  streamError.value = null

  const cam = camera.value
  const videoEl = videoRef.value
  if (!cam || !videoEl) return

  if (cam.status === 'OFFLINE') {
    isBuffering.value = false
    return
  }

  isBuffering.value = true
  const proxiedUrl = store.getProxiedStreamUrl(cam.url)

  if (Hls.isSupported()) {
    hlsInstance = new Hls({
      enableWorker: true,
      lowLatencyMode: true,
      backBufferLength: 30,
      manifestLoadingTimeOut: 10000,
      manifestLoadingMaxRetry: 2,
      levelLoadingTimeOut: 10000,
      fragLoadingTimeOut: 12000
    })

    hlsInstance.loadSource(proxiedUrl)
    hlsInstance.attachMedia(videoEl)

    hlsInstance.on(Hls.Events.MANIFEST_PARSED, () => {
      isBuffering.value = false
      videoEl.muted = isMuted.value
      videoEl.play().catch(() => {})
      scheduleNextRealtimeFrame(150)
    })

    hlsInstance.on(Hls.Events.ERROR, (_event, data) => {
      if (data.fatal) {
        switch (data.type) {
          case Hls.ErrorTypes.NETWORK_ERROR:
            isBuffering.value = false
            streamError.value =
              'Stream HLS tidak dapat dijangkau. Pastikan backend proxy FastAPI aktif di port 8000.'
            hlsInstance?.destroy()
            hlsInstance = null
            break
          case Hls.ErrorTypes.MEDIA_ERROR:
            hlsInstance?.recoverMediaError()
            break
          default:
            isBuffering.value = false
            streamError.value = 'Gagal memuat stream video dari server Pelindung Bandung.'
            destroyHls()
            break
        }
      }
    })
  } else if (videoEl.canPlayType('application/vnd.apple.mpegurl')) {
    videoEl.src = proxiedUrl
    videoEl.addEventListener(
      'loadedmetadata',
      () => {
        isBuffering.value = false
        videoEl.play().catch(() => {})
        scheduleNextRealtimeFrame(150)
      },
      { once: true }
    )
    videoEl.addEventListener(
      'error',
      () => {
        isBuffering.value = false
        streamError.value = 'Browser gagal memutar stream HLS.'
      },
      { once: true }
    )
  } else {
    isBuffering.value = false
    streamError.value = 'Browser ini tidak mendukung pemutaran HLS.'
  }
}

function reloadStream() {
  loadStream()
}

function toggleMute() {
  isMuted.value = !isMuted.value
  if (videoRef.value) {
    videoRef.value.muted = isMuted.value
  }
}

function toggleFullscreen() {
  const el = playerContainerRef.value
  if (!el) return
  if (!document.fullscreenElement) {
    el.requestFullscreen().catch(() => {})
  } else {
    document.exitFullscreen().catch(() => {})
  }
}

// =========================================================================
// Real-time per-0.1s (10 FPS) Object Tracking Pipeline
// =========================================================================

function initOffscreenCanvas() {
  if (!offscreenCanvas) {
    offscreenCanvas = document.createElement('canvas')
    offscreenCanvas.width = 640
    offscreenCanvas.height = 360
    offscreenCtx = offscreenCanvas.getContext('2d', { willReadFrequently: true })
  }
}

function connectTrackingWebSocket() {
  if (trackingWs && (trackingWs.readyState === WebSocket.OPEN || trackingWs.readyState === WebSocket.CONNECTING)) {
    return
  }

  try {
    const protocol = window.location.protocol === 'https:' ? 'wss:' : 'ws:'
    const host = window.location.hostname || 'localhost'
    const wsUrl = `${protocol}//${host}:8000/api/ws/realtime-track`

    trackingWs = new WebSocket(wsUrl)
    trackingWs.binaryType = 'arraybuffer'

    trackingWs.onopen = () => {
      scheduleNextRealtimeFrame(100)
    }

    trackingWs.onmessage = (event) => {
      try {
        const data: TrafficAnalysis = JSON.parse(event.data)
        handleTrackingResult(data)
      } catch {
        // Ignore json error
      } finally {
        isFrameInFlight = false
        scheduleNextRealtimeFrame(90)
      }
    }

    trackingWs.onerror = () => {
      isFrameInFlight = false
    }

    trackingWs.onclose = () => {
      trackingWs = null
      isFrameInFlight = false
      if (isTrackingLoopRunning) {
        setTimeout(connectTrackingWebSocket, 2000)
      }
    }
  } catch {
    trackingWs = null
  }
}

function handleTrackingResult(data: TrafficAnalysis) {
  const cam = camera.value
  if (!cam) return

  const enriched: TrafficAnalysis = {
    ...data,
    camera_id: cam.id,
    camera_name: cam.name
  }
  store.currentAnalysis = enriched
  store.analysisHistory[cam.id] = enriched
}

function scheduleNextRealtimeFrame(delayMs = 100) {
  if (trackingFrameTimeout) {
    clearTimeout(trackingFrameTimeout)
    trackingFrameTimeout = null
  }
  if (!isTrackingLoopRunning || !store.isAutoScanActive) return

  trackingFrameTimeout = setTimeout(() => {
    captureAndSendVideoFrame()
  }, delayMs)
}

function captureAndSendVideoFrame() {
  if (!isTrackingLoopRunning || !store.isAutoScanActive || isFrameInFlight) return

  const video = videoRef.value
  if (!video || video.paused || video.ended || video.readyState < 2 || camera.value?.status !== 'ONLINE') {
    scheduleNextRealtimeFrame(250)
    return
  }

  initOffscreenCanvas()
  if (!offscreenCanvas || !offscreenCtx) return

  try {
    offscreenCtx.drawImage(video, 0, 0, offscreenCanvas.width, offscreenCanvas.height)
    isFrameInFlight = true

    offscreenCanvas.toBlob(
      (blob) => {
        if (!blob) {
          isFrameInFlight = false
          scheduleNextRealtimeFrame(150)
          return
        }

        if (trackingWs && trackingWs.readyState === WebSocket.OPEN) {
          blob.arrayBuffer().then((buffer) => {
            if (trackingWs && trackingWs.readyState === WebSocket.OPEN) {
              trackingWs.send(buffer)
            } else {
              isFrameInFlight = false
              scheduleNextRealtimeFrame(200)
            }
          })
        } else {
          sendFrameViaHttp(blob)
        }
      },
      'image/jpeg',
      0.65
    )
  } catch {
    isFrameInFlight = false
    scheduleNextRealtimeFrame(1000)
  }
}

async function sendFrameViaHttp(blob: Blob) {
  try {
    const apiBase = import.meta.env.VITE_API_BASE_URL || ''
    const res = await fetch(`${apiBase}/api/track-frame`, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/octet-stream'
      },
      body: blob
    })

    if (res.ok) {
      const data: TrafficAnalysis = await res.json()
      handleTrackingResult(data)
    }
  } catch {
    // Ignore network error
  } finally {
    isFrameInFlight = false
    scheduleNextRealtimeFrame(100)
  }
}

function startRealtimeTracking() {
  if (isTrackingLoopRunning) return
  isTrackingLoopRunning = true
  connectTrackingWebSocket()
  scheduleNextRealtimeFrame(150)
}

function stopRealtimeTracking() {
  isTrackingLoopRunning = false
  if (trackingFrameTimeout) {
    clearTimeout(trackingFrameTimeout)
    trackingFrameTimeout = null
  }
  if (trackingWs) {
    trackingWs.close()
    trackingWs = null
  }
}

// =========================================================================
// CCTV Recording Feature (Record from start to finish + save video file)
// =========================================================================

function selectRecordModeAndStart(mode: RecordMode) {
  currentRecordMode.value = mode
  showRecordMenu.value = false
  startRecording(mode)
}

function startRecording(mode?: RecordMode) {
  if (mode) {
    currentRecordMode.value = mode
  }
  showRecordMenu.value = false

  const video = videoRef.value
  if (!video || video.readyState < 2 || camera.value?.status !== 'ONLINE') {
    alert('Video CCTV belum siap diputar. Tunggu hingga siaran online aktif.')
    return
  }

  // Set up high-definition recording canvas
  const canvasWidth = video.videoWidth || 1280
  const canvasHeight = video.videoHeight || 720

  recordCanvas = document.createElement('canvas')
  recordCanvas.width = canvasWidth
  recordCanvas.height = canvasHeight
  recordCtx = recordCanvas.getContext('2d')

  // Render loop that composites video frame (+ AI boxes + tactical CCTV HUD watermark if in 'hud' mode)
  function drawRecordLoop() {
    if (!isRecording.value || !recordCanvas || !recordCtx || !videoRef.value) return

    const v = videoRef.value
    const ctx = recordCtx
    const w = recordCanvas.width
    const h = recordCanvas.height

    // 1. Draw raw video frame (Pure CCTV video)
    try {
      ctx.drawImage(v, 0, 0, w, h)
    } catch {
      // ignore frame grab error
    }

    // 2. Only if in 'hud' mode: Overlay dynamic AI prediction bounding boxes & tactical date watermark
    if (currentRecordMode.value === 'hud') {
      if (store.showBoundingBoxes && activeDetections.value.length > 0) {
        ctx.lineWidth = 3
        ctx.font = 'bold 16px "SF Mono", Monaco, Consolas, monospace'

        for (const det of activeDetections.value) {
          const x1 = det.bbox_normalized[0] * w
          const y1 = det.bbox_normalized[1] * h
          const boxW = (det.bbox_normalized[2] - det.bbox_normalized[0]) * w
          const boxH = (det.bbox_normalized[3] - det.bbox_normalized[1]) * h

          let strokeColor = '#38bdf8'
          let fillColor = '#0284c7'
          if (det.class_name === 'motorcycle') {
            strokeColor = '#f59e0b'
            fillColor = '#d97706'
          } else if (det.class_name === 'bus') {
            strokeColor = '#10b981'
            fillColor = '#059669'
          } else if (det.class_name === 'truck') {
            strokeColor = '#f43f5e'
            fillColor = '#e11d48'
          }

          ctx.strokeStyle = strokeColor
          ctx.strokeRect(x1, y1, boxW, boxH)

          // Label pill
          const labelText = `${det.label} ${(det.confidence * 100).toFixed(0)}%${det.track_id ? ` #${det.track_id}` : ''}`
          const textMetrics = ctx.measureText(labelText)
          const textW = textMetrics.width + 12
          const textH = 22

          ctx.fillStyle = fillColor
          ctx.fillRect(x1, Math.max(0, y1 - textH), textW, textH)

          ctx.fillStyle = '#ffffff'
          ctx.fillText(labelText, x1 + 6, Math.max(16, y1 - 5))
        }
      }

      // 3. Tactical Spider-Watch Watermark & Timestamp Bar
      ctx.fillStyle = 'rgba(0, 0, 0, 0.75)'
      ctx.fillRect(0, h - 34, w, 34)

      ctx.fillStyle = '#e11d48'
      ctx.beginPath()
      ctx.arc(20, h - 17, 6, 0, Math.PI * 2)
      ctx.fill()

      ctx.fillStyle = '#ffffff'
      ctx.font = 'bold 13px "SF Mono", Monaco, Consolas, monospace'
      const camName = camera.value?.name || 'CCTV BANDUNG'
      const nowStr = new Date().toLocaleString('id-ID')
      const recHudText = `REC // ${camName} // ${nowStr} // DENSITY: ${store.currentAnalysis?.status || 'NORMAL'}`
      ctx.fillText(recHudText, 34, h - 12)
    }

    recordRafId = requestAnimationFrame(drawRecordLoop)
  }

  try {
    // Capture stream from canvas at smooth 25 FPS
    const canvasStream = (recordCanvas as any).captureStream
      ? (recordCanvas as any).captureStream(25)
      : (video as any).captureStream()

    recordStream = canvasStream

    // Pick best supported MIME type
    const mimeTypes = [
      'video/webm;codecs=vp9',
      'video/webm;codecs=vp8',
      'video/webm',
      'video/mp4'
    ]
    const selectedMime = mimeTypes.find((t) => MediaRecorder.isTypeSupported(t)) || 'video/webm'

    mediaRecorderInstance = new MediaRecorder(canvasStream, {
      mimeType: selectedMime,
      videoBitsPerSecond: 2500000 // 2.5 Mbps crisp video
    })

    recordedChunks = []
    mediaRecorderInstance.ondataavailable = (event) => {
      if (event.data && event.data.size > 0) {
        recordedChunks.push(event.data)
      }
    }

    mediaRecorderInstance.onstop = () => {
      finishRecording(selectedMime)
    }

    mediaRecorderInstance.start(250) // collect slice every 250ms
    isRecording.value = true
    recordingDurationSec.value = 0

    // Live timer
    recordingTimer = setInterval(() => {
      recordingDurationSec.value++
    }, 1000)

    // Start drawing loop
    drawRecordLoop()
  } catch (err) {
    console.error('Recording initialization error:', err)
    alert('Browser tidak dapat memulai rekaman video dari stream ini.')
    stopRecording()
  }
}

function stopRecording() {
  if (!isRecording.value) return
  isRecording.value = false

  if (recordingTimer) {
    clearInterval(recordingTimer)
    recordingTimer = null
  }

  if (recordRafId) {
    cancelAnimationFrame(recordRafId)
    recordRafId = null
  }

  if (mediaRecorderInstance && mediaRecorderInstance.state !== 'inactive') {
    mediaRecorderInstance.stop()
  }

  if (recordStream) {
    recordStream.getTracks().forEach((t) => t.stop())
    recordStream = null
  }
}

async function finishRecording(mimeType: string) {
  if (recordedChunks.length === 0) return

  const blob = new Blob(recordedChunks, { type: mimeType })
  recordedBlob.value = blob

  if (recordedBlobUrl.value) {
    URL.revokeObjectURL(recordedBlobUrl.value)
  }
  recordedBlobUrl.value = URL.createObjectURL(blob)

  const ext = mimeType.includes('mp4') ? 'mp4' : 'webm'
  const timeStr = new Date()
    .toISOString()
    .replace(/[:.]/g, '-')
    .slice(0, 19)
  const cleanName = (camera.value?.name || 'CCTV')
    .replace(/[^a-zA-Z0-9_-]/g, '_')
    .slice(0, 35)

  const modePrefix = currentRecordMode.value === 'clean' ? 'MURNI' : 'AI_HUD'
  recordFilename.value = `REKAMAN_${modePrefix}_${cleanName}_${timeStr}.${ext}`
  recordSizeFormatted.value = formatFileSize(blob.size)

  // Compute SHA-256 hash for Media Protection (MP) & Audit Trail (AU)
  try {
    const hash = await computeBlobSha256(blob)
    recordedSha256.value = hash
    store.logSecurityEvent('MEDIA_PROTECT_RECORDING', {
      filename: recordFilename.value,
      camera_id: camera.value?.id,
      camera_name: camera.value?.name,
      record_mode: currentRecordMode.value,
      size_bytes: blob.size,
      sha256: hash
    }, 'SUCCESS')
  } catch (err) {
    console.warn('Failed to compute recording SHA256:', err)
  }

  // Auto trigger download
  downloadRecordedVideo()

  // Open modal notification
  showRecordSuccessModal.value = true
}

function downloadRecordedVideo() {
  if (!recordedBlobUrl.value) return
  const a = document.createElement('a')
  a.href = recordedBlobUrl.value
  a.download = recordFilename.value
  document.body.appendChild(a)
  a.click()
  document.body.removeChild(a)
}

function closeRecordSuccessModal() {
  showRecordSuccessModal.value = false
}

watch(
  () => store.isAutoScanActive,
  (active) => {
    if (active) {
      startRealtimeTracking()
    } else {
      if (trackingFrameTimeout) {
        clearTimeout(trackingFrameTimeout)
        trackingFrameTimeout = null
      }
    }
  }
)

watch(
  () => camera.value?.id,
  () => {
    // If recording was active, stop and save current camera footage first
    if (isRecording.value) {
      stopRecording()
    }
    loadStream()
    // Reset tracker for new camera location
    if (trackingWs && trackingWs.readyState === WebSocket.OPEN) {
      trackingWs.send('reset')
    }
    scheduleNextRealtimeFrame(300)
  }
)

function handleDocumentClick(e: MouseEvent) {
  const target = e.target as HTMLElement
  if (!target.closest('.record-menu-container')) {
    showRecordMenu.value = false
  }
}

onMounted(() => {
  loadStream()
  startRealtimeTracking()
  window.addEventListener('click', handleDocumentClick)
})

onBeforeUnmount(() => {
  window.removeEventListener('click', handleDocumentClick)
  if (isRecording.value) {
    stopRecording()
  }
  if (recordedBlobUrl.value) {
    URL.revokeObjectURL(recordedBlobUrl.value)
  }
  destroyHls()
  stopRealtimeTracking()
})
</script>

<template>
  <section
    ref="playerContainerRef"
    aria-label="Pemutar Live Stream CCTV Bandung"
    class="relative comic-panel flex flex-col rounded-lg overflow-hidden bg-[#0b1120] border-2 border-[#1e293b]"
  >
    <!-- Peeking Chibi Spider-Man Ornament Over Player Header -->
    <div class="absolute -top-7 right-40 pointer-events-none hidden md:block z-30">
      <SpiderOrnaments type="peeking-chibi" :size="44" />
    </div>

    <!-- Top Info Bar (Spider-Man Sighting Header with Minimize / Maximize) -->
    <div
      class="flex flex-wrap items-center justify-between gap-2 px-3 py-2 bg-[#111c35] border-b-2 border-black"
    >
      <div class="flex items-center gap-2 min-w-0">
        <span
          class="px-1.5 py-0.5 text-xs font-mono font-bold tabular-nums bg-[#e11d48] text-white border-2 border-black shadow-comic-sm shrink-0"
        >
          {{ formattedIndex }}
        </span>
        <h2
          class="font-display font-bold text-xs sm:text-sm tracking-wide text-white uppercase truncate max-w-[200px] sm:max-w-md"
          :title="camera?.name"
        >
          {{ camera?.name || 'MEMUAT KAMERA...' }}
        </h2>
      </div>

      <!-- Controls & Status Badges: Minimize, Focus, Tracking Pulse & Status -->
      <div class="flex items-center gap-1.5 shrink-0">
        <!-- Minimize / Restore Player Viewport Button -->
        <button
          type="button"
          class="inline-flex items-center gap-1 px-2 py-0.5 rounded text-[11px] font-display font-bold uppercase bg-[#060913] hover:bg-slate-800 text-slate-300 hover:text-white border border-[#1e293b] shadow-comic-sm transition-colors"
          :title="isPlayerMinimized ? 'Perbesar Layar Video' : 'Minimalkan Video (Fokus Peta)'"
          @click="isPlayerMinimized = !isPlayerMinimized"
        >
          <ChevronDown v-if="isPlayerMinimized" class="w-3.5 h-3.5 text-[#38bdf8]" />
          <ChevronUp v-else class="w-3.5 h-3.5 text-slate-400" />
          <span class="hidden sm:inline">{{ isPlayerMinimized ? 'Perbesar' : 'Perkecil' }}</span>
        </button>

        <!-- Focus Video / Split Toggle Button -->
        <button
          type="button"
          class="inline-flex items-center gap-1 px-2 py-0.5 rounded text-[11px] font-display font-bold uppercase bg-[#060913] hover:bg-slate-800 text-slate-300 hover:text-white border border-[#1e293b] shadow-comic-sm transition-colors"
          :title="store.viewMode === 'video' ? 'Kembali ke Tampilan Split' : 'Fokus Layar Penuh Video'"
          @click="store.viewMode = store.viewMode === 'video' ? 'split' : 'video'"
        >
          <Maximize2 v-if="store.viewMode !== 'video'" class="w-3.5 h-3.5 text-amber-400" />
          <Minimize2 v-else class="w-3.5 h-3.5 text-amber-400" />
          <span class="hidden sm:inline">{{ store.viewMode === 'video' ? 'Split' : 'Layar Penuh' }}</span>
        </button>

        <!-- Status Badge -->
        <span
          class="inline-flex items-center gap-1 px-2 py-0.5 text-[10px] font-display font-bold uppercase border rounded shadow-comic-sm"
          :class="statusBadgeClasses"
        >
          <Radio
            v-if="camera?.status === 'ONLINE'"
            class="w-3 h-3 animate-pulse"
            aria-hidden="true"
          />
          <VideoOff v-else class="w-3 h-3" aria-hidden="true" />
          <span>{{ camera?.status || 'OFFLINE' }}</span>
        </span>
      </div>
    </div>

    <!-- Collapsible Body (Viewport & Action Controls) -->
    <div v-show="!isPlayerMinimized" class="flex flex-col">
      <!-- 16:9 Responsive Video Viewport -->
      <div class="relative w-full aspect-video bg-[#060913] overflow-hidden select-none">
        <!-- Decorative Spider-Web Corner Accent -->
        <SpiderOrnaments
          type="web-corner"
          :size="60"
          class="absolute top-0 right-0 pointer-events-none z-10 opacity-30"
        />

        <!-- Native HTML5 Video Element with CORS support -->
        <video
          v-show="camera?.status === 'ONLINE' && !streamError"
          ref="videoRef"
          class="w-full h-full object-contain bg-black"
          playsinline
          muted
          autoplay
          controls
          crossorigin="anonymous"
        ></video>

        <!-- Active Recording HUD Indicator Overlay -->
        <div
          v-if="isRecording"
          class="absolute top-2 left-2 z-30 flex items-center gap-1.5 px-2.5 py-1 rounded bg-rose-950/90 text-white border-2 border-rose-500 shadow-comic animate-pulse"
          role="status"
          aria-live="polite"
        >
          <span class="w-2.5 h-2.5 rounded-full bg-rose-500 animate-ping" />
          <span class="font-display font-extrabold text-[11px] uppercase tracking-wider text-rose-200">
            MEREKAM ({{ currentRecordMode === 'clean' ? 'MURNI' : 'AI HUD' }}):
          </span>
          <span class="font-mono font-bold text-xs text-white tabular-nums">
            {{ formatDuration(recordingDurationSec) }}
          </span>
        </div>

        <!-- Realtime Dynamic Object Tracking Bounding Box Overlay -->
        <div
          v-if="
            store.showBoundingBoxes &&
            activeDetections.length > 0 &&
            camera?.status === 'ONLINE' &&
            !streamError
          "
          class="absolute inset-0 pointer-events-none z-10 overflow-hidden"
        >
          <div
            v-for="(det, idx) in activeDetections"
            :key="det.track_id ? `track-${det.track_id}` : `${det.class_name}-${idx}`"
            class="absolute border-2 transition-all duration-100 ease-linear"
            :class="getBoxBorderClass(det.class_name)"
            :style="{
              left: `${det.bbox_normalized[0] * 100}%`,
              top: `${det.bbox_normalized[1] * 100}%`,
              width: `${(det.bbox_normalized[2] - det.bbox_normalized[0]) * 100}%`,
              height: `${(det.bbox_normalized[3] - det.bbox_normalized[1]) * 100}%`
            }"
          >
            <!-- Label pill -->
            <span
              class="absolute -top-5 left-0 px-1 py-0.2 text-[9px] font-mono font-extrabold uppercase rounded-t border border-b-0 whitespace-nowrap shadow-comic-sm leading-none"
              :class="getBoxLabelClass(det.class_name)"
            >
              {{ det.label }} {{ det.confidence.toFixed(2) }}{{ det.track_id ? ` #${det.track_id}` : '' }}
            </span>
          </div>
        </div>

        <!-- Instant AI Traffic Badge Overlay (when analyzed) -->
        <div
          v-if="store.currentAnalysis && store.currentAnalysis.camera_id === camera?.id"
          class="absolute top-2 right-2 z-20 flex items-center gap-1.5 px-2.5 py-1 rounded border-2 shadow-comic cursor-pointer transition-transform hover:scale-105 active:scale-95"
          :class="congestionBadgeClasses"
          role="status"
          aria-live="polite"
          title="Klik untuk membuka detail lengkap analisis lalu lintas"
          @click="store.isAnalysisModalOpen = true"
        >
          <Sparkles class="w-3.5 h-3.5 shrink-0" aria-hidden="true" />
          <div class="text-[11px] font-mono font-bold tabular-nums leading-tight">
            <span class="uppercase font-display tracking-wider">
              {{ store.currentAnalysis.status }}
            </span>
            <span class="ml-1 opacity-90">
              ({{ store.currentAnalysis.total_vehicles }})
            </span>
          </div>
        </div>

        <!-- Loading / Buffering Overlay -->
        <div
          v-if="isBuffering && camera?.status === 'ONLINE' && !streamError"
          class="absolute inset-0 flex flex-col items-center justify-center bg-[#060913]/85 z-10 p-4 text-center"
          aria-live="polite"
        >
          <RefreshCw class="w-7 h-7 text-[#38bdf8] animate-spin mb-2" aria-hidden="true" />
          <p class="font-display font-bold text-xs sm:text-sm uppercase tracking-wider text-white">
            Menghubungkan ke CCTV Bandung...
          </p>
        </div>

        <!-- OFFLINE Camera Clean Overlay -->
        <div
          v-if="camera?.status === 'OFFLINE'"
          class="absolute inset-0 flex flex-col items-center justify-center bg-halftone-dark p-4 text-center z-10"
        >
          <div
            class="w-12 h-12 rounded-full bg-rose-950/90 border-2 border-rose-500 shadow-comic flex items-center justify-center mb-2"
          >
            <VideoOff class="w-6 h-6 text-rose-400" aria-hidden="true" />
          </div>
          <div
            class="px-2 py-0.5 bg-[#e11d48] text-white font-display font-bold text-[10px] uppercase border border-black shadow-comic-sm mb-1"
          >
            KAMERA OFFLINE
          </div>
          <h3 class="font-display font-bold text-xs sm:text-sm text-white uppercase max-w-sm">
            {{ camera.name }}
          </h3>
          <p class="text-xs text-slate-400 max-w-xs mt-1">
            Siaran titik ini sedang tidak aktif di server Dinas Kota Bandung.
          </p>
          <button
            type="button"
            class="mt-3 inline-flex items-center gap-1.5 px-3 py-1 rounded bg-[#111c35] hover:bg-[#1e293b] text-xs font-display font-bold uppercase text-[#38bdf8] border border-[#38bdf8] shadow-comic-sm transition-colors"
            @click="reloadStream"
          >
            <RefreshCw class="w-3.5 h-3.5" aria-hidden="true" />
            Coba Ulang
          </button>
        </div>

        <!-- Network / Proxy Stream Error Overlay -->
        <div
          v-else-if="streamError"
          class="absolute inset-0 flex flex-col items-center justify-center bg-halftone-dark p-4 text-center z-10"
          role="alert"
        >
          <div
            class="w-12 h-12 rounded-full bg-amber-950/90 border-2 border-amber-400 shadow-comic flex items-center justify-center mb-2"
          >
            <AlertCircle class="w-6 h-6 text-amber-400" aria-hidden="true" />
          </div>
          <h3 class="font-display font-bold text-xs sm:text-sm text-white uppercase">
            Transmisi Terputus
          </h3>
          <p class="text-xs text-slate-400 max-w-xs mt-1 truncate">
            {{ streamError }}
          </p>
          <div class="mt-3 flex items-center justify-center gap-2">
            <button
              type="button"
              class="inline-flex items-center gap-1 px-3 py-1 rounded bg-[#f59e0b] hover:bg-[#fbbf24] text-slate-950 font-display font-bold text-xs uppercase border border-black shadow-comic-sm transition-colors"
              @click="reloadStream"
            >
              <RefreshCw class="w-3.5 h-3.5" aria-hidden="true" />
              Muat Ulang
            </button>
          </div>
        </div>
      </div>

      <!-- Bottom Action & CCTV Video Control Bar -->
      <div
        class="flex flex-wrap items-center justify-between gap-1.5 px-2.5 sm:px-3 py-2 bg-[#0b1120] border-t-2 border-[#1e293b]"
      >
        <!-- Left Controls: Toggle Bounding Box, Toggle Auto-Scan & Detail AI -->
        <div class="flex flex-wrap items-center gap-1 sm:gap-1.5">
          <!-- Bounding Box Toggle Button -->
          <button
            type="button"
            :aria-pressed="store.showBoundingBoxes"
            class="inline-flex items-center gap-1 px-2 sm:px-2.5 py-1 rounded-md font-display font-bold text-xs uppercase tracking-wider border transition-colors"
            :class="
              store.showBoundingBoxes
                ? 'bg-[#38bdf8] text-slate-950 border-black shadow-comic-sm'
                : 'bg-[#111c35] text-slate-300 border-[#1e293b] hover:border-slate-500 hover:text-white'
            "
            title="Tampilkan / Sembunyikan Kotak AI 0-1"
            @click="store.toggleBoundingBoxes()"
          >
            <Eye v-if="store.showBoundingBoxes" class="w-3.5 h-3.5 text-slate-950" aria-hidden="true" />
            <EyeOff v-else class="w-3.5 h-3.5 text-slate-400" aria-hidden="true" />
            <span>Kotak AI</span>
          </button>

          <!-- Realtime Auto-Tracking Toggle Button -->
          <button
            type="button"
            :aria-pressed="store.isAutoScanActive"
            class="inline-flex items-center gap-1 px-2 sm:px-2.5 py-1 rounded-md font-display font-bold text-xs uppercase tracking-wider border transition-colors"
            :class="
              store.isAutoScanActive
                ? 'bg-[#111c35] text-emerald-400 border-emerald-500/60 shadow-comic-sm'
                : 'bg-[#111c35] text-slate-400 border-[#1e293b] hover:text-slate-200'
            "
            title="Pindai AI per 0.1s otomatis"
            @click="store.toggleAutoScan()"
          >
            <span
              class="w-2 h-2 rounded-full"
              :class="store.isAutoScanActive ? 'bg-emerald-400 animate-pulse' : 'bg-slate-600'"
              aria-hidden="true"
            />
            <span>Auto Scan</span>
          </button>

          <!-- Manual Analyze / Modal Opener -->
          <button
            type="button"
            :disabled="store.isAnalyzing || !camera"
            class="inline-flex items-center gap-1 px-2 sm:px-2.5 py-1 rounded-md font-display font-bold text-xs uppercase tracking-wider bg-[#e11d48] hover:bg-[#f43f5e] text-white border border-black shadow-comic-sm disabled:opacity-50 transition-colors"
            title="Rincian analisis lalu lintas"
            @click="store.analyzeActiveCameraTraffic()"
          >
            <RefreshCw
              v-if="store.isAnalyzing"
              class="w-3 h-3 animate-spin"
              aria-hidden="true"
            />
            <Sparkles v-else class="w-3 h-3" aria-hidden="true" />
            <span>Detail</span>
          </button>

          <!-- Quick breakdown pills if available -->
          <div
            v-if="store.currentAnalysis && store.currentAnalysis.camera_id === camera?.id"
            class="hidden 2xl:flex items-center gap-1 px-2 py-0.5 rounded bg-[#111c35] border border-[#1e293b] text-xs font-mono tabular-nums text-slate-200"
          >
            <span class="inline-flex items-center gap-1 px-1 py-0.2 rounded bg-[#060913]" title="Mobil">
              <Car class="w-3 h-3 text-[#38bdf8]" />
              {{ store.currentAnalysis.breakdown.car }}
            </span>
            <span class="inline-flex items-center gap-1 px-1 py-0.2 rounded bg-[#060913]" title="Motor">
              <Bike class="w-3 h-3 text-[#f59e0b]" />
              {{ store.currentAnalysis.breakdown.motorcycle }}
            </span>
          </div>
        </div>

        <!-- Right Utility Buttons: RECORD CCTV, Favorite, Locate, Reload, Mute, Fullscreen -->
        <div class="flex items-center gap-1">
          <!-- RECORD CCTV SPLIT BUTTON (Mode Murni Default vs Versi AI + HUD) -->
          <div v-if="!isRecording" class="relative inline-flex items-center record-menu-container">
            <button
              type="button"
              :disabled="camera?.status !== 'ONLINE'"
              class="inline-flex items-center gap-1 px-2 sm:px-2.5 py-1 rounded-l-md font-display font-bold text-xs uppercase tracking-wider bg-rose-600 hover:bg-rose-500 text-white border border-black shadow-comic-sm disabled:opacity-50 transition-all"
              :title="`Rekam CCTV: ${currentRecordMode === 'clean' ? 'Versi Murni (Bersih)' : 'Versi AI + HUD'}`"
              @click="startRecording(currentRecordMode)"
            >
              <Circle class="w-3 h-3 fill-current text-white animate-pulse" aria-hidden="true" />
              <span>Rekam ({{ currentRecordMode === 'clean' ? 'Murni' : 'AI HUD' }})</span>
            </button>

            <button
              type="button"
              :disabled="camera?.status !== 'ONLINE'"
              class="px-1.5 py-1 rounded-r-md bg-rose-700 hover:bg-rose-600 text-white border border-l-0 border-black shadow-comic-sm disabled:opacity-50 transition-colors"
              title="Pilih Versi Rekaman (Murni atau AI HUD)"
              @click.stop="showRecordMenu = !showRecordMenu"
            >
              <ChevronDown class="w-3.5 h-3.5" />
            </button>

            <!-- Dropdown Menu Popover -->
            <div
              v-if="showRecordMenu"
              class="absolute bottom-full right-0 mb-2 w-64 p-2 rounded-lg bg-[#0b1120] border-2 border-black shadow-comic text-xs z-50 animate-in fade-in zoom-in-95"
              @click.stop
            >
              <div class="px-2 py-1 text-[10px] font-mono font-bold text-slate-400 uppercase border-b border-[#1e293b] mb-1.5 flex items-center justify-between">
                <span>Pilih Versi Rekaman:</span>
                <button type="button" class="text-slate-400 hover:text-white" @click="showRecordMenu = false">
                  <X class="w-3.5 h-3.5" />
                </button>
              </div>

              <!-- Option 1: Clean / Default Murni -->
              <button
                type="button"
                class="w-full flex items-start gap-2 p-2 rounded-md text-left transition-colors"
                :class="
                  currentRecordMode === 'clean'
                    ? 'bg-[#111c35] text-white border border-[#38bdf8]'
                    : 'hover:bg-slate-800 text-slate-200'
                "
                @click="selectRecordModeAndStart('clean')"
              >
                <div class="w-2.5 h-2.5 rounded-full mt-1 shrink-0" :class="currentRecordMode === 'clean' ? 'bg-[#38bdf8] ring-2 ring-[#38bdf8]/40' : 'bg-slate-600'" />
                <div>
                  <div class="font-display font-bold uppercase text-[11px] text-emerald-400">
                    1. Versi Murni (Default)
                  </div>
                  <div class="text-[10px] text-slate-300 leading-tight mt-0.5">
                    Video siaran CCTV bersih tanpa kotak AI, tanpa tanggal/jam &amp; tanpa watermark apapun.
                  </div>
                </div>
              </button>

              <!-- Option 2: AI + HUD Overlay -->
              <button
                type="button"
                class="w-full flex items-start gap-2 p-2 rounded-md text-left transition-colors mt-1.5"
                :class="
                  currentRecordMode === 'hud'
                    ? 'bg-[#111c35] text-white border border-[#f59e0b]'
                    : 'hover:bg-slate-800 text-slate-200'
                "
                @click="selectRecordModeAndStart('hud')"
              >
                <div class="w-2.5 h-2.5 rounded-full mt-1 shrink-0" :class="currentRecordMode === 'hud' ? 'bg-[#f59e0b] ring-2 ring-[#f59e0b]/40' : 'bg-slate-600'" />
                <div>
                  <div class="font-display font-bold uppercase text-[11px] text-amber-300">
                    2. Versi AI + Tactical HUD
                  </div>
                  <div class="text-[10px] text-slate-300 leading-tight mt-0.5">
                    Lengkap dengan kotak prediksi objek YOLOv8 &amp; watermark waktu/status kemacetan.
                  </div>
                </div>
              </button>
            </div>
          </div>

          <button
            v-else
            type="button"
            class="inline-flex items-center gap-1 px-2.5 py-1 rounded-md font-display font-bold text-xs uppercase tracking-wider bg-black text-rose-400 border border-rose-500 shadow-comic transition-all animate-pulse"
            :title="`Hentikan dan simpan rekaman (${currentRecordMode === 'clean' ? 'Murni' : 'AI HUD'})`"
            @click="stopRecording"
          >
            <Square class="w-3 h-3 fill-current text-rose-500" />
            <span>Stop ({{ formatDuration(recordingDurationSec) }}) • {{ currentRecordMode === 'clean' ? 'Murni' : 'AI HUD' }}</span>
          </button>

          <!-- Favorite Toggle Button -->
          <button
            type="button"
            :aria-label="isFavorited ? 'Hapus dari Favorit' : 'Tambahkan ke Favorit'"
            :aria-pressed="isFavorited"
            class="inline-flex items-center gap-1 px-2 py-1 rounded-md text-xs font-display font-bold uppercase border transition-colors"
            :class="
              isFavorited
                ? 'bg-[#f59e0b] text-slate-950 hover:bg-[#fbbf24] border-black shadow-comic-sm'
                : 'bg-[#111c35] text-slate-200 hover:bg-[#1e293b] border-[#1e293b]'
            "
            title="Favoritkan CCTV"
            @click="camera && store.toggleFavorite(camera.id)"
          >
            <Star
              class="w-3.5 h-3.5"
              :class="isFavorited ? 'fill-slate-950 text-slate-950' : 'text-amber-400'"
              aria-hidden="true"
            />
            <span class="hidden md:inline">{{ isFavorited ? 'Favorit' : 'Favorit' }}</span>
          </button>

          <!-- Locate on Map Button -->
          <button
            type="button"
            aria-label="Tunjukkan Lokasi Kamera di Peta"
            class="inline-flex items-center gap-1 px-2 py-1 rounded-md text-xs font-display font-bold uppercase bg-[#111c35] hover:bg-[#1e293b] text-[#38bdf8] border border-[#1e293b] transition-colors"
            title="Lihat Titik di Peta"
            @click="camera && store.flyToCamera(camera, 17)"
          >
            <MapPin class="w-3.5 h-3.5" aria-hidden="true" />
            <span class="hidden md:inline">Peta</span>
          </button>

          <!-- Reload Stream Button -->
          <button
            type="button"
            aria-label="Muat Ulang Stream"
            class="p-1.5 rounded-md bg-[#111c35] hover:bg-[#1e293b] text-slate-200 border border-[#1e293b] transition-colors"
            title="Muat Ulang Stream"
            @click="reloadStream"
          >
            <RefreshCw class="w-3.5 h-3.5" aria-hidden="true" />
          </button>

          <!-- Mute Toggle Button -->
          <button
            type="button"
            :aria-label="isMuted ? 'Aktifkan Suara' : 'Bisukan Suara'"
            class="p-1.5 rounded-md bg-[#111c35] hover:bg-[#1e293b] text-slate-200 border border-[#1e293b] transition-colors"
            title="Bisu / Aktifkan Suara"
            @click="toggleMute"
          >
            <VolumeX v-if="isMuted" class="w-3.5 h-3.5 text-slate-400" aria-hidden="true" />
            <Volume2 v-else class="w-3.5 h-3.5 text-emerald-400" aria-hidden="true" />
          </button>

          <!-- Fullscreen Video Element Button -->
          <button
            type="button"
            aria-label="Layar Penuh"
            class="p-1.5 rounded-md bg-[#111c35] hover:bg-[#1e293b] text-slate-200 border border-[#1e293b] transition-colors"
            title="Layar Penuh Layar"
            @click="toggleFullscreen"
          >
            <Maximize2 class="w-3.5 h-3.5" aria-hidden="true" />
          </button>
        </div>
      </div>
    </div>

    <!-- Recording Saved Success Modal Dialog -->
    <div
      v-if="showRecordSuccessModal"
      class="fixed inset-0 z-50 flex items-center justify-center p-4 bg-black/80 backdrop-blur-sm"
      role="dialog"
      aria-modal="true"
      aria-labelledby="record-modal-title"
      @click.self="closeRecordSuccessModal"
    >
      <div
        class="comic-panel w-full max-w-lg rounded-xl overflow-hidden bg-[#0b1120] border-2 border-[#38bdf8] shadow-comic-lg text-slate-100 flex flex-col animate-in fade-in zoom-in-95 duration-150"
      >
        <!-- Modal Header -->
        <div class="flex items-center justify-between px-4 py-3 bg-[#0284c7] border-b-2 border-black">
          <div class="flex items-center gap-2">
            <span class="p-1.5 rounded bg-emerald-400 text-slate-950 border-2 border-black shadow-comic-sm">
              <CheckCircle2 class="w-4 h-4" aria-hidden="true" />
            </span>
            <h2 id="record-modal-title" class="font-display font-bold text-base uppercase tracking-wider text-white">
              Rekaman CCTV Berhasil Disimpan!
            </h2>
          </div>
          <button
            type="button"
            aria-label="Tutup dialog"
            class="p-1 rounded bg-[#060913] hover:bg-rose-600 text-white border border-black transition-colors"
            @click="closeRecordSuccessModal"
          >
            <X class="w-4 h-4" aria-hidden="true" />
          </button>
        </div>

        <!-- Modal Body: Video Playback & Metadata -->
        <div class="p-4 space-y-3.5">
          <p class="text-xs text-slate-300">
            Berkas rekaman video CCTV telah otomatis diunduh ke folder <span class="font-bold text-amber-300 font-mono">Downloads</span> Anda.
          </p>

          <!-- Playback Video Preview -->
          <div class="rounded-lg overflow-hidden border-2 border-black bg-black aspect-video flex items-center justify-center">
            <video
              v-if="recordedBlobUrl"
              :src="recordedBlobUrl"
              controls
              autoplay
              class="w-full h-full object-contain"
            ></video>
          </div>

          <!-- Metadata Summary Cards (Durasi, Ukuran, Versi, Kamera) -->
          <div class="grid grid-cols-2 sm:grid-cols-4 gap-2 text-center text-xs font-mono">
            <div class="p-2 rounded bg-[#060913] border border-[#1e293b]">
              <span class="block text-[10px] text-slate-400 uppercase">Durasi</span>
              <span class="font-bold text-emerald-400 text-sm">
                {{ formatDuration(recordingDurationSec) }}
              </span>
            </div>
            <div class="p-2 rounded bg-[#060913] border border-[#1e293b]">
              <span class="block text-[10px] text-slate-400 uppercase">Ukuran</span>
              <span class="font-bold text-sky-400 text-sm">
                {{ recordSizeFormatted }}
              </span>
            </div>
            <div class="p-2 rounded bg-[#060913] border border-[#1e293b]">
              <span class="block text-[10px] text-slate-400 uppercase">Versi Rekaman</span>
              <span
                class="font-bold text-xs uppercase block truncate mt-0.5"
                :class="currentRecordMode === 'clean' ? 'text-emerald-300' : 'text-amber-300'"
              >
                {{ currentRecordMode === 'clean' ? 'Murni (Clean)' : 'AI + HUD' }}
              </span>
            </div>
            <div class="p-2 rounded bg-[#060913] border border-[#1e293b]">
              <span class="block text-[10px] text-slate-400 uppercase">Kamera</span>
              <span class="font-bold text-amber-300 text-xs truncate block mt-0.5" :title="camera?.name">
                {{ formattedIndex }}
              </span>
            </div>
          </div>

          <!-- Filename Info -->
          <div class="px-2.5 py-1.5 rounded bg-[#060913] border border-[#1e293b] text-[11px] font-mono text-slate-300 flex items-center gap-2 truncate">
            <Film class="w-4 h-4 text-amber-400 shrink-0" aria-hidden="true" />
            <span class="truncate">{{ recordFilename }}</span>
          </div>

          <!-- Cryptographic SHA-256 Hash Seal & Media Protection (MP) -->
          <div v-if="recordedSha256" class="p-2.5 rounded-lg bg-[#060913] border border-emerald-500/30 text-xs">
            <div class="flex items-center justify-between mb-1.5">
              <span class="flex items-center gap-1.5 font-bold text-emerald-400 font-mono text-[11px] uppercase">
                <ShieldCheck class="w-3.5 h-3.5" />
                Segel Keaslian Media (MP-3 / AU-9)
              </span>
              <button
                type="button"
                class="inline-flex items-center gap-1 px-2 py-0.5 rounded text-[10px] font-mono font-bold bg-[#111c35] hover:bg-[#1e293b] text-sky-300 border border-[#38bdf8]/40 transition-colors"
                title="Salin Hash SHA-256"
                @click="copySha256"
              >
                <component :is="isCopiedHash ? Check : Copy" class="w-3 h-3" />
                <span>{{ isCopiedHash ? 'Disalin!' : 'Salin Hash' }}</span>
              </button>
            </div>
            <div class="p-1.5 rounded bg-black/60 font-mono text-[10px] text-emerald-300/90 break-all select-all border border-[#1e293b]">
              {{ recordedSha256 }}
            </div>
            <div class="flex items-center justify-between mt-2 pt-1.5 border-t border-[#1e293b]/60 text-[10px] text-slate-400">
              <span>Tercatat dalam immutable audit log</span>
              <button
                type="button"
                class="text-sky-400 hover:text-sky-300 underline font-semibold"
                @click="closeRecordSuccessModal(); store.isSecurityModalOpen = true"
              >
                Buka Verifikasi di Kontrol Keamanann &rarr;
              </button>
            </div>
          </div>
        </div>

        <!-- Modal Footer Actions -->
        <div class="flex items-center justify-end gap-2 px-4 py-3 bg-[#060913] border-t-2 border-[#1e293b]">
          <button
            type="button"
            class="inline-flex items-center gap-1.5 px-3.5 py-1.5 rounded bg-[#38bdf8] hover:bg-[#0284c7] text-slate-950 hover:text-white font-display font-bold text-xs uppercase border-2 border-black shadow-comic-sm transition-colors"
            @click="downloadRecordedVideo"
          >
            <Download class="w-3.5 h-3.5" aria-hidden="true" />
            <span>Unduh Ulang</span>
          </button>
          <button
            type="button"
            class="px-3.5 py-1.5 rounded bg-[#111c35] hover:bg-[#1e293b] text-slate-200 font-display font-bold text-xs uppercase border-2 border-[#1e293b] transition-colors"
            @click="closeRecordSuccessModal"
          >
            Tutup
          </button>
        </div>
      </div>
    </div>
  </section>
</template>
