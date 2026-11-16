  import { defineStore } from 'pinia'
import { ref, computed, watch } from 'vue'
import type {
  CCTVItem,
  CCTVDatasetResponse,
  TrafficAnalysis,
  ViewMode,
  CategoryTab
} from '@/types/cctv'
import type { SecurityRole, UserSession, SecurityStatusSummary } from '@/types/security'

const FAVORITES_STORAGE_KEY = 'bandung_cctv_spider_favorites_v2'
const BOXES_STORAGE_KEY = 'bandung_cctv_spider_show_boxes_v1'
const AUTO_SCAN_STORAGE_KEY = 'bandung_cctv_spider_auto_scan_v1'

export const QUICK_LOCATION_CHIPS = [
  'Alun-Alun',
  'Braga',
  'Dago',
  'Asia Afrika',
  'Borma',
  'Laswi',
  'Pasteur'
] as const

export function inferVendor(url: string, dinas: string): string {
  const upperUrl = (url || '').toUpperCase()
  if (upperUrl.includes('/DAHUA/')) return 'DAHUA'
  if (upperUrl.includes('/HIKSVISION/') || upperUrl.includes('/HIKVISION/')) return 'HIKVISION'
  if (upperUrl.includes('/HUAWEI/')) return 'HUAWEI'
  if (upperUrl.includes('/DISHUB/')) return 'DISHUB'
  if (upperUrl.includes('/DPKP3/')) return 'DPKP3'
  if (upperUrl.includes('/DPU/')) return 'DSDABM'
  return (dinas && dinas !== 'as' ? dinas : 'DISKOMINFO').toUpperCase()
}

export function normalizeUrl(rawUrl: string): string {
  const trimmed = (rawUrl || '').trim()
  if (trimmed.startsWith('https:/') && !trimmed.startsWith('https://')) {
    return trimmed.replace('https:/', 'https://')
  }
  if (trimmed.startsWith('http:/') && !trimmed.startsWith('http://')) {
    return trimmed.replace('http:/', 'http://')
  }
  return trimmed
}

export const useCctvStore = defineStore('cctv', () => {
  // Core state
  const cameras = ref<CCTVItem[]>([])
  const activeCameraId = ref<number>(1)
  const favoriteIds = ref<Set<number>>(new Set())
  const searchQuery = ref<string>('')
  const activeLocationChip = ref<string>('')
  const activeTab = ref<CategoryTab>('all')
  const viewMode = ref<ViewMode>('split')
  const isSidebarCollapsed = ref<boolean>(false)

  function toggleSidebar() {
    isSidebarCollapsed.value = !isSidebarCollapsed.value
  }
  const isLoading = ref<boolean>(false)
  const loadError = ref<string | null>(null)
  const generatedAt = ref<string>('')

  // Map fly-to trigger state
  const mapFlyTarget = ref<{ lat: number; lng: number; zoom?: number; timestamp: number } | null>(null)

  // YOLOv8 Realtime & Background Traffic Analysis state
  const isAnalyzing = ref<boolean>(false)
  const analysisError = ref<string | null>(null)
  const currentAnalysis = ref<TrafficAnalysis | null>(null)
  const isAnalysisModalOpen = ref<boolean>(false)
  const isTestModalOpen = ref<boolean>(false)
  const isSecurityModalOpen = ref<boolean>(false)
  const currentUserRole = ref<SecurityRole>('admin')
  const currentUserSession = ref<UserSession | null>({
    token: 'SEC-DEMO-ADMIN-SESSION',
    user_id: 'USR-001',
    username: 'admin',
    full_name: 'Chief Security Officer (Admin)',
    role: 'admin',
    clearance: 'Top Secret (Level 4)',
    department: 'Diskominfo / Cyber Security Operations',
    permissions: [
      'cctv:view', 'cctv:scan', 'cctv:record', 'admin:config',
      'admin:backup', 'admin:restore', 'admin:maintenance',
      'audit:read', 'audit:export', 'security:manage'
    ],
    created_at: new Date().toISOString(),
    expires_at: Date.now() + 28800000,
    ip_address: '127.0.0.1'
  })
  const analysisHistory = ref<Record<number, TrafficAnalysis>>({})

  // Real-time active camera auto-scan toggle (default true)
  const isAutoScanActive = ref<boolean>(
    localStorage.getItem(AUTO_SCAN_STORAGE_KEY) !== 'false'
  )
  const isScanningActiveCamera = ref<boolean>(false)

  // Bounding box visual toggle (default true)
  const showBoundingBoxes = ref<boolean>(
    localStorage.getItem(BOXES_STORAGE_KEY) !== 'false'
  )

  // Background scanning for favorited CCTV streams
  const isBackgroundScanActive = ref<boolean>(true)
  const isScanningFavorites = ref<boolean>(false)
  const favoriteScanningIds = ref<Set<number>>(new Set())

  // Internal timers
  let activeScanTimer: ReturnType<typeof setTimeout> | null = null
  let favoriteScanTimer: ReturnType<typeof setTimeout> | null = null

  // Persistence helpers
  function loadFavoritesFromStorage() {
    try {
      const raw = localStorage.getItem(FAVORITES_STORAGE_KEY)
      if (raw) {
        const parsed: number[] = JSON.parse(raw)
        if (Array.isArray(parsed)) {
          favoriteIds.value = new Set(parsed)
        }
      }
    } catch {
      favoriteIds.value = new Set()
    }
  }

  function saveFavoritesToStorage() {
    try {
      localStorage.setItem(FAVORITES_STORAGE_KEY, JSON.stringify(Array.from(favoriteIds.value)))
    } catch {
      // Ignore storage quota errors
    }
  }

  function toggleBoundingBoxes() {
    showBoundingBoxes.value = !showBoundingBoxes.value
    try {
      localStorage.setItem(BOXES_STORAGE_KEY, String(showBoundingBoxes.value))
    } catch {
      // Ignore storage error
    }
  }

  function toggleAutoScan() {
    isAutoScanActive.value = !isAutoScanActive.value
    try {
      localStorage.setItem(AUTO_SCAN_STORAGE_KEY, String(isAutoScanActive.value))
    } catch {
      // Ignore storage error
    }
    if (isAutoScanActive.value) {
      triggerActiveCameraScan(true)
    } else if (activeScanTimer) {
      clearTimeout(activeScanTimer)
      activeScanTimer = null
    }
  }

  function toggleFavorite(cameraId: number) {
    const next = new Set(favoriteIds.value)
    if (next.has(cameraId)) {
      next.delete(cameraId)
    } else {
      next.add(cameraId)
      // Immediately trigger background scan for new favorite
      setTimeout(() => {
        scanFavoritesBatch()
      }, 300)
    }
    favoriteIds.value = next
    saveFavoritesToStorage()
  }

  function isFavorite(cameraId: number): boolean {
    return favoriteIds.value.has(cameraId)
  }

  // Computed getters
  const activeCamera = computed<CCTVItem | null>(() => {
    if (!cameras.value.length) return null
    return cameras.value.find((c) => c.id === activeCameraId.value) || cameras.value[0]
  })

  const totalCount = computed(() => cameras.value.length)
  const onlineCount = computed(() => cameras.value.filter((c) => c.status === 'ONLINE').length)
  const offlineCount = computed(() => cameras.value.filter((c) => c.status === 'OFFLINE').length)
  const favoriteCount = computed(() => favoriteIds.value.size)

  const favoriteCongestionStats = computed(() => {
    let kosong = 0
    let normal = 0
    let macet = 0
    let unscanned = 0

    for (const id of favoriteIds.value) {
      const data = analysisHistory.value[id]
      if (!data || !data.status || data.error) {
        unscanned++
      } else if (data.status === 'Kosong') {
        kosong++
      } else if (data.status === 'Normal') {
        normal++
      } else if (data.status === 'Macet') {
        macet++
      }
    }

    return { kosong, normal, macet, unscanned, total: favoriteIds.value.size }
  })

  const filteredCameras = computed<CCTVItem[]>(() => {
    const q = searchQuery.value.trim().toLowerCase()
    const chip = activeLocationChip.value.trim().toLowerCase()

    return cameras.value.filter((cam) => {
      // Category tab filter
      if (activeTab.value === 'favorites' && !favoriteIds.value.has(cam.id)) return false
      if (activeTab.value === 'online' && cam.status !== 'ONLINE') return false
      if (activeTab.value === 'offline' && cam.status !== 'OFFLINE') return false

      // Quick location chip filter
      if (chip && !cam.name.toLowerCase().includes(chip)) return false

      // Search query filter
      if (q) {
        const nameMatch = cam.name.toLowerCase().includes(q)
        const vendorMatch = (cam.vendor || '').toLowerCase().includes(q)
        const dinasMatch = (cam.dinas || '').toLowerCase().includes(q)
        const idMatch = `#${String(cam.id).padStart(3, '0')}`.includes(q) || String(cam.id) === q
        if (!nameMatch && !vendorMatch && !dinasMatch && !idMatch) return false
      }

      return true
    })
  })

  function normalizeCameraList(rawList: CCTVItem[]): CCTVItem[] {
    return rawList.map((item) => {
      const cleanUrl = normalizeUrl(item.url)
      const parsedLat = parseFloat(String(item.lat).trim())
      const parsedLng = parseFloat(String(item.lng).trim())
      return {
        ...item,
        url: cleanUrl,
        lat: Number.isFinite(parsedLat) ? parsedLat : -6.9175,
        lng: Number.isFinite(parsedLng) ? parsedLng : 107.6191,
        vendor: item.vendor || inferVendor(cleanUrl, item.dinas)
      }
    })
  }

  async function fetchCameras() {
    isLoading.value = true
    loadError.value = null
    try {
      let payload: CCTVDatasetResponse | null = null
      try {
        const res = await fetch('/api/cctv')
        if (res.ok) {
          payload = await res.json()
        }
      } catch {
        // Fallback to static JSON in public/
      }

      if (!payload) {
        const fallbackRes = await fetch('/cctv_bandung.json')
        if (!fallbackRes.ok) {
          throw new Error(`HTTP ${fallbackRes.status} loading cctv_bandung.json`)
        }
        payload = await fallbackRes.json()
      }

      if (payload && Array.isArray(payload.data)) {
        cameras.value = normalizeCameraList(payload.data)
        generatedAt.value = payload.generated_at || new Date().toISOString()
        const firstOnline = cameras.value.find((c) => c.status === 'ONLINE')
        if (firstOnline) {
          activeCameraId.value = firstOnline.id
        } else if (cameras.value[0]) {
          activeCameraId.value = cameras.value[0].id
        }

        // Start background workers
        startAutoScanLoops()
      }
    } catch (err: unknown) {
      loadError.value = err instanceof Error ? err.message : 'Gagal memuat daftar CCTV Bandung'
    } finally {
      isLoading.value = false
    }
  }

  function selectCamera(camera: CCTVItem, flyToMap = true) {
    activeCameraId.value = camera.id
    analysisError.value = null
    currentAnalysis.value = analysisHistory.value[camera.id] || null
    if (flyToMap) {
      flyToCamera(camera)
    }

    // Immediately trigger realtime scan on the new active camera
    if (isAutoScanActive.value && camera.status === 'ONLINE') {
      if (activeScanTimer) {
        clearTimeout(activeScanTimer)
        activeScanTimer = null
      }
      setTimeout(() => {
        triggerActiveCameraScan(true)
      }, 250)
    }
  }

  function flyToCamera(camera: CCTVItem, zoom = 16) {
    const lat = Number(camera.lat)
    const lng = Number(camera.lng)
    if (Number.isFinite(lat) && Number.isFinite(lng)) {
      mapFlyTarget.value = {
        lat,
        lng,
        zoom,
        timestamp: Date.now()
      }
    }
  }

  function resetMapCenter() {
    mapFlyTarget.value = {
      lat: -6.9175,
      lng: 107.6191,
      zoom: 13,
      timestamp: Date.now()
    }
  }

  function toggleLocationChip(chip: string) {
    if (activeLocationChip.value === chip) {
      activeLocationChip.value = ''
    } else {
      activeLocationChip.value = chip
    }
  }

  function clearFilters() {
    searchQuery.value = ''
    activeLocationChip.value = ''
    activeTab.value = 'all'
  }

  function getProxiedStreamUrl(rawUrl: string): string {
    const clean = normalizeUrl(rawUrl)
    const apiBase = import.meta.env.VITE_API_BASE_URL || ''
    return `${apiBase}/api/proxy?url=${encodeURIComponent(clean)}`
  }

  /**
   * Realtime YOLOv8 scanning of the active camera.
   * If silent=true, runs in background without opening modal.
   * If silent=false, opens modal with loading indicator.
   */
  async function triggerActiveCameraScan(silent = false): Promise<TrafficAnalysis | null> {
    const cam = activeCamera.value
    if (!cam || cam.status === 'OFFLINE' || isScanningActiveCamera.value) {
      scheduleNextActiveScan()
      return null
    }

    isScanningActiveCamera.value = true
    if (!silent) {
      isAnalyzing.value = true
      analysisError.value = null
      isAnalysisModalOpen.value = true
    }

    try {
      const apiBase = import.meta.env.VITE_API_BASE_URL || ''
      const res = await fetch(`${apiBase}/api/analyze-traffic`, {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json'
        },
        body: JSON.stringify({
          stream_url: cam.url
        })
      })

      if (!res.ok) {
        const errBody = await res.json().catch(() => ({}))
        throw new Error(errBody.detail || `Server merespons status HTTP ${res.status}`)
      }

      const data: TrafficAnalysis = await res.json()
      const enriched: TrafficAnalysis = {
        ...data,
        camera_id: cam.id,
        camera_name: cam.name
      }
      currentAnalysis.value = enriched
      analysisHistory.value[cam.id] = enriched
      return enriched
    } catch (err: unknown) {
      if (!silent) {
        analysisError.value =
          err instanceof Error
            ? err.message
            : 'Gagal menganalisis kepadatan lalu lintas melalui YOLOv8.'
      }
      return null
    } finally {
      isScanningActiveCamera.value = false
      if (!silent) {
        isAnalyzing.value = false
      }
      scheduleNextActiveScan()
    }
  }

  function scheduleNextActiveScan() {
    if (activeScanTimer) {
      clearTimeout(activeScanTimer)
      activeScanTimer = null
    }
    if (!isAutoScanActive.value) return

    // Re-scan active camera every 3.5 seconds
    activeScanTimer = setTimeout(() => {
      triggerActiveCameraScan(true)
    }, 3500)
  }

  /**
   * Concurrent background scanning of all favorited CCTV streams.
   * Updates analysisHistory for each favorite camera so the right sidebar shows live status.
   */
  async function scanFavoritesBatch() {
    if (isScanningFavorites.value || favoriteIds.value.size === 0) {
      scheduleNextFavoriteScan()
      return
    }

    const favCams = cameras.value.filter(
      (c) => favoriteIds.value.has(c.id) && c.status === 'ONLINE'
    )
    if (favCams.length === 0) {
      scheduleNextFavoriteScan()
      return
    }

    isScanningFavorites.value = true
    favoriteScanningIds.value = new Set(favCams.map((c) => c.id))

    try {
      const apiBase = import.meta.env.VITE_API_BASE_URL || ''
      const res = await fetch(`${apiBase}/api/analyze-batch`, {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json'
        },
        body: JSON.stringify({
          cameras: favCams.map((c) => ({ id: c.id, stream_url: c.url }))
        })
      })

      if (res.ok) {
        const body = await res.json()
        const resultsMap: Record<string, TrafficAnalysis> = body.results || {}

        for (const [camIdStr, analysisData] of Object.entries(resultsMap)) {
          const camId = Number(camIdStr)
          const matchedCam = cameras.value.find((c) => c.id === camId)
          if (matchedCam && !analysisData.error) {
            const enriched: TrafficAnalysis = {
              ...analysisData,
              camera_id: camId,
              camera_name: matchedCam.name
            }
            analysisHistory.value[camId] = enriched

            if (activeCameraId.value === camId) {
              currentAnalysis.value = enriched
            }
          }
        }
      }
    } catch {
      // Ignore background network errors
    } finally {
      isScanningFavorites.value = false
      favoriteScanningIds.value.clear()
      scheduleNextFavoriteScan()
    }
  }

  function scheduleNextFavoriteScan() {
    if (favoriteScanTimer) {
      clearTimeout(favoriteScanTimer)
      favoriteScanTimer = null
    }
    if (!isBackgroundScanActive.value) return

    // Periodically scan favorite streams every 8 seconds
    favoriteScanTimer = setTimeout(() => {
      scanFavoritesBatch()
    }, 8000)
  }

  function startAutoScanLoops() {
    // Initial active scan
    if (isAutoScanActive.value) {
      triggerActiveCameraScan(true)
    }
    // Initial favorite batch scan
    if (favoriteIds.value.size > 0) {
      setTimeout(() => {
        scanFavoritesBatch()
      }, 1500)
    } else {
      scheduleNextFavoriteScan()
    }
  }

  // User-facing analyze button wrapper (opens modal)
  async function analyzeActiveCameraTraffic(): Promise<TrafficAnalysis | null> {
    return triggerActiveCameraScan(false)
  }

  // Security & Audit helper functions
  async function logSecurityEvent(action: string, details: Record<string, any> = {}, status: 'SUCCESS' | 'FAILURE' | 'WARNING' = 'SUCCESS') {
    try {
      await fetch('/api/security/audit-logs/log-custom', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          user: currentUserSession.value?.username || 'anonymous',
          role: currentUserRole.value,
          action,
          status,
          details
        })
      })
    } catch (e) {
      console.warn('[AuditLog] Failed to send audit event:', e)
    }
  }

  function switchUserRole(role: SecurityRole) {
    currentUserRole.value = role
    if (role === 'admin') {
      currentUserSession.value = {
        token: 'SEC-TOKEN-ADMIN-' + Math.random().toString(36).substring(2, 9),
        user_id: 'USR-001',
        username: 'admin',
        full_name: 'Chief Information Security Officer (Admin)',
        role: 'admin',
        clearance: 'Top Secret (Level 4)',
        department: 'Diskominfo / CSIRT Bandung',
        permissions: [
          'cctv:view', 'cctv:scan', 'cctv:record', 'admin:config',
          'admin:backup', 'admin:restore', 'admin:maintenance',
          'audit:read', 'audit:export', 'security:manage'
        ],
        created_at: new Date().toISOString(),
        expires_at: Date.now() + 28800000,
        ip_address: '127.0.0.1'
      }
    } else if (role === 'operator') {
      currentUserSession.value = {
        token: 'SEC-TOKEN-OP-' + Math.random().toString(36).substring(2, 9),
        user_id: 'USR-002',
        username: 'operator1',
        full_name: 'Traffic Surveillance Operator (Dishub)',
        role: 'operator',
        clearance: 'Secret (Level 3)',
        department: 'Dinas Perhubungan Bandung',
        permissions: ['cctv:view', 'cctv:scan', 'cctv:record'],
        created_at: new Date().toISOString(),
        expires_at: Date.now() + 28800000,
        ip_address: '192.168.10.45'
      }
    } else if (role === 'auditor') {
      currentUserSession.value = {
        token: 'SEC-TOKEN-AUDIT-' + Math.random().toString(36).substring(2, 9),
        user_id: 'USR-003',
        username: 'auditor',
        full_name: 'Cyber Security Compliance Auditor (BSSN/Inspektorat)',
        role: 'auditor',
        clearance: 'Confidential (Level 2)',
        department: 'Badan Siber dan Sandi Negara (BSSN)',
        permissions: ['cctv:view', 'audit:read', 'audit:export'],
        created_at: new Date().toISOString(),
        expires_at: Date.now() + 28800000,
        ip_address: '10.0.8.21'
      }
    } else {
      currentUserSession.value = {
        token: 'SEC-TOKEN-GUEST-' + Math.random().toString(36).substring(2, 9),
        user_id: 'USR-004',
        username: 'publik',
        full_name: 'Masyarakat Umum / Publik (Guest)',
        role: 'guest',
        clearance: 'Unclassified (Level 1)',
        department: 'Publik Kota Bandung',
        permissions: ['cctv:view'],
        created_at: new Date().toISOString(),
        expires_at: Date.now() + 28800000,
        ip_address: '180.252.12.9'
      }
    }
    logSecurityEvent('SWITCH_ROLE', { target_role: role, clearance: currentUserSession.value.clearance }, 'SUCCESS')
  }

  // Initialize favorites from localStorage immediately
  loadFavoritesFromStorage()

  return {
    cameras,
    activeCameraId,
    activeCamera,
    favoriteIds,
    searchQuery,
    activeLocationChip,
    activeTab,
    viewMode,
    isSidebarCollapsed,
    toggleSidebar,
    isLoading,
    loadError,
    generatedAt,
    mapFlyTarget,
    isAnalyzing,
    analysisError,
    currentAnalysis,
    isAnalysisModalOpen,
    isTestModalOpen,
    isSecurityModalOpen,
    currentUserRole,
    currentUserSession,
    switchUserRole,
    logSecurityEvent,
    analysisHistory,
    isAutoScanActive,
    isScanningActiveCamera,
    showBoundingBoxes,
    isBackgroundScanActive,
    isScanningFavorites,
    favoriteScanningIds,
    favoriteCongestionStats,
    totalCount,
    onlineCount,
    offlineCount,
    favoriteCount,
    filteredCameras,
    fetchCameras,
    selectCamera,
    flyToCamera,
    resetMapCenter,
    toggleFavorite,
    isFavorite,
    toggleBoundingBoxes,
    toggleAutoScan,
    toggleLocationChip,
    clearFilters,
    getProxiedStreamUrl,
    analyzeActiveCameraTraffic,
    triggerActiveCameraScan,
    scanFavoritesBatch
  }
})
