<script setup lang="ts">
import { ref, onMounted, onBeforeUnmount, watch } from 'vue'
import L from 'leaflet'
import 'leaflet.markercluster'
import {
  Crosshair,
  Layers,
  Camera,
  VideoOff,
  Star,
  Radio,
  Compass,
  Maximize2,
  Minimize2
} from 'lucide-vue-next'
import { useCctvStore } from '@/stores/cctvStore'
import type { CCTVItem } from '@/types/cctv'

const store = useCctvStore()
const mapContainerRef = ref<HTMLDivElement | null>(null)
const isTacticalRadarMode = ref<boolean>(true)

let mapInstance: L.Map | null = null
let tileLayerInstance: L.TileLayer | null = null
let markerClusterGroup: L.MarkerClusterGroup | null = null
const markerMap = new Map<number, L.Marker>()

// Pure SVG paths matching Lucide icons (Camera, VideoOff, Star, Play, MapPin) for Leaflet divIcon & Popup
const SVG_CAMERA = `<svg xmlns="http://www.w3.org/2000/svg" width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.4" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M14.5 4h-5L7 7H4a2 2 0 0 0-2 2v9a2 2 0 0 0 2 2h16a2 2 0 0 0 2-2V9a2 2 0 0 0-2-2h-3l-2.5-3z"/><circle cx="12" cy="13" r="3"/></svg>`

const SVG_VIDEO_OFF = `<svg xmlns="http://www.w3.org/2000/svg" width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.4" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M10.66 6H14a2 2 0 0 1 2 2v2.5l5.248-3.062A.5.5 0 0 1 22 7.87v8.196"/><path d="M16 16a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2h2"/><path d="m2 2 20 20"/></svg>`

const SVG_STAR = `<svg xmlns="http://www.w3.org/2000/svg" width="15" height="15" viewBox="0 0 24 24" fill="currentColor" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><polygon points="12 2 15.09 8.26 22 9.27 17 14.14 18.18 21.02 12 17.77 5.82 21.02 7 14.14 2 9.27 8.91 8.26 12 2"/></svg>`

const SVG_PLAY = `<svg xmlns="http://www.w3.org/2000/svg" width="14" height="14" viewBox="0 0 24 24" fill="currentColor" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><polygon points="6 3 20 12 6 21 6 3"/></svg>`

function createCameraDivIcon(cam: CCTVItem): L.DivIcon {
  const isPlaying = store.activeCameraId === cam.id
  const isFav = store.isFavorite(cam.id)
  const isOnline = cam.status === 'ONLINE'

  // Determine badge style per specification:
  // - Favorited camera: Amber circular badge with <Star /> SVG
  // - Online camera: Green circular badge with <Camera /> SVG
  // - Offline camera: Red circular badge with <VideoOff /> SVG
  // - Currently playing camera: Blue pulse ring around the badge
  let badgeBg = 'bg-emerald-500 text-slate-950'
  let iconSvg = SVG_CAMERA

  if (isFav) {
    badgeBg = 'bg-amber-400 text-slate-950'
    iconSvg = SVG_STAR
  } else if (!isOnline) {
    badgeBg = 'bg-rose-600 text-white'
    iconSvg = SVG_VIDEO_OFF
  }

  const pulseRingHtml = isPlaying
    ? `<span class="spider-pulse-ring absolute -inset-2 rounded-full border-2 border-[#38bdf8] bg-[#38bdf8]/30 pointer-events-none"></span>
       <span class="absolute -inset-1 rounded-full border-2 border-[#38bdf8] pointer-events-none"></span>`
    : ''

  const activeScaleClass = isPlaying ? 'ring-2 ring-[#38bdf8] z-30' : ''

  const html = `
    <div class="relative flex items-center justify-center w-8 h-8">
      ${pulseRingHtml}
      <div class="relative flex items-center justify-center w-8 h-8 rounded-full border-2 border-black shadow-[2px_2px_0px_#000000] ${badgeBg} ${activeScaleClass}">
        ${iconSvg}
      </div>
    </div>
  `

  return L.divIcon({
    html,
    className: 'bg-transparent border-0',
    iconSize: [32, 32],
    iconAnchor: [16, 16],
    popupAnchor: [0, -18]
  })
}

function buildPopupContent(cam: CCTVItem): HTMLElement {
  const container = document.createElement('div')
  container.className = 'p-3.5 bg-[#0b1120] text-slate-100 font-sans select-none'

  const isOnline = cam.status === 'ONLINE'
  const isFav = store.isFavorite(cam.id)
  const indexStr = `#${String(cam.id).padStart(3, '0')}`
  const latStr = Number(cam.lat).toFixed(5)
  const lngStr = Number(cam.lng).toFixed(5)

  const statusClasses = isOnline
    ? 'bg-emerald-500 text-slate-950 border-black'
    : 'bg-rose-600 text-white border-black'

  container.innerHTML = `
    <div class="flex items-center justify-between gap-2 mb-2 pb-2 border-b border-[#1e293b]">
      <span class="px-1.5 py-0.5 text-[11px] font-mono font-bold tabular-nums bg-[#e11d48] text-white border border-black">
        ${indexStr}
      </span>
      <div class="flex items-center gap-1.5">
        <span class="px-1.5 py-0.5 text-[10px] font-mono font-semibold uppercase bg-[#060913] text-[#38bdf8] border border-[#38bdf8]/50 rounded">
          ${cam.vendor || cam.dinas}
        </span>
        <span class="px-2 py-0.5 text-[10px] font-bold uppercase border rounded ${statusClasses}">
          ${cam.status}
        </span>
      </div>
    </div>
    <h4 class="font-display font-bold text-sm text-white uppercase leading-snug mb-1.5">
      ${cam.name}
    </h4>
    <p class="text-[11px] font-mono text-slate-300 tabular-nums mb-3">
      GPS: ${latStr}, ${lngStr}
    </p>
    <div class="flex items-center gap-2">
      <button
        type="button"
        data-action="play"
        class="flex-1 inline-flex items-center justify-center gap-1.5 px-3 py-1.5 rounded bg-[#e11d48] hover:bg-[#f43f5e] text-white font-display font-bold text-xs uppercase tracking-wider border-2 border-black shadow-[2px_2px_0px_#000000] transition-colors"
      >
        ${SVG_PLAY}
        <span>Putar Stream</span>
      </button>
      <button
        type="button"
        data-action="fav"
        class="inline-flex items-center justify-center gap-1 px-2.5 py-1.5 rounded font-display font-bold text-xs uppercase border-2 border-black shadow-[2px_2px_0px_#000000] transition-colors ${
          isFav ? 'bg-[#f59e0b] text-slate-950' : 'bg-[#111c35] text-slate-200 hover:bg-[#1e293b]'
        }"
      >
        ${SVG_STAR}
        <span>Favorit</span>
      </button>
    </div>
  `

  const playBtn = container.querySelector('[data-action="play"]')
  const favBtn = container.querySelector('[data-action="fav"]')

  playBtn?.addEventListener('click', () => {
    store.selectCamera(cam, false)
    if (store.viewMode === 'map') {
      store.viewMode = 'split'
    }
    mapInstance?.closePopup()
  })

  favBtn?.addEventListener('click', () => {
    store.toggleFavorite(cam.id)
    const marker = markerMap.get(cam.id)
    if (marker) {
      marker.setIcon(createCameraDivIcon(cam))
      marker.setPopupContent(buildPopupContent(cam))
    }
  })

  return container
}

function renderMarkers() {
  if (!mapInstance || !markerClusterGroup) return

  markerClusterGroup.clearLayers()
  markerMap.clear()

  for (const cam of store.cameras) {
    const lat = Number(cam.lat)
    const lng = Number(cam.lng)
    if (!Number.isFinite(lat) || !Number.isFinite(lng)) continue

    const marker = L.marker([lat, lng], {
      icon: createCameraDivIcon(cam),
      title: cam.name
    })

    marker.bindPopup(() => buildPopupContent(cam), {
      maxWidth: 300,
      minWidth: 260
    })

    marker.on('click', () => {
      store.activeCameraId = cam.id
    })

    markerMap.set(cam.id, marker)
    markerClusterGroup.addLayer(marker)
  }
}

function refreshMarkerIcons() {
  for (const cam of store.cameras) {
    const marker = markerMap.get(cam.id)
    if (marker) {
      marker.setIcon(createCameraDivIcon(cam))
    }
  }
}

function toggleTileStyle() {
  isTacticalRadarMode.value = !isTacticalRadarMode.value
  const pane = mapInstance?.getPane('tilePane')
  if (pane) {
    if (isTacticalRadarMode.value) {
      pane.classList.add('spider-osm-tiles')
    } else {
      pane.classList.remove('spider-osm-tiles')
    }
  }
}

function initMap() {
  if (!mapContainerRef.value || mapInstance) return

  // Center on Kota Bandung (lat: -6.9175, lng: 107.6191, zoom 13)
  mapInstance = L.map(mapContainerRef.value, {
    center: [-6.9175, 107.6191],
    zoom: 13,
    zoomControl: false
  })

  L.control.zoom({ position: 'bottomright' }).addTo(mapInstance)

  // Standard OpenStreetMap Tiles
  tileLayerInstance = L.tileLayer('https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png', {
    maxZoom: 19,
    attribution: '&copy; <a href="https://www.openstreetmap.org/copyright" target="_blank" rel="noopener">OpenStreetMap</a> contributors'
  }).addTo(mapInstance)

  const tilePane = mapInstance.getPane('tilePane')
  if (tilePane && isTacticalRadarMode.value) {
    tilePane.classList.add('spider-osm-tiles')
  }

  // Configure MarkerClusterGroup with pure CSS/SVG circular cluster icons
  markerClusterGroup = L.markerClusterGroup({
    showCoverageOnHover: false,
    maxClusterRadius: 46,
    spiderfyOnMaxZoom: true,
    iconCreateFunction: (cluster) => {
      const count = cluster.getChildCount()
      let sizeClass = 'w-9 h-9 text-xs bg-[#0284c7]'
      if (count >= 50) {
        sizeClass = 'w-12 h-12 text-sm bg-[#e11d48]'
      } else if (count >= 15) {
        sizeClass = 'w-10 h-10 text-xs bg-[#f59e0b] !text-slate-950'
      }

      return L.divIcon({
        html: `<div class="spider-cluster-icon ${sizeClass}"><span>${count}</span></div>`,
        className: 'bg-transparent border-0',
        iconSize: [44, 44]
      })
    }
  })

  mapInstance.addLayer(markerClusterGroup)
  renderMarkers()
}

watch(
  () => store.cameras.length,
  () => {
    renderMarkers()
  }
)

watch(
  () => [store.activeCameraId, store.favoriteCount],
  () => {
    refreshMarkerIcons()
  }
)

watch(
  () => store.mapFlyTarget,
  (target) => {
    if (!target || !mapInstance) return
    mapInstance.flyTo([target.lat, target.lng], target.zoom || 16, {
      duration: 0.85
    })
    const activeMarker = markerMap.get(store.activeCameraId)
    if (activeMarker && markerClusterGroup) {
      setTimeout(() => {
        activeMarker.openPopup()
      }, 900)
    }
  }
)

watch(
  () => store.viewMode,
  () => {
    setTimeout(() => {
      mapInstance?.invalidateSize()
    }, 180)
  }
)

onMounted(() => {
  initMap()
})

onBeforeUnmount(() => {
  if (mapInstance) {
    mapInstance.remove()
    mapInstance = null
  }
})
</script>

<template>
  <section
    aria-label="Peta Interaktif OpenStreetMap 436 CCTV Bandung"
    class="comic-panel relative flex flex-col w-full h-full min-h-[320px] rounded-lg overflow-hidden bg-[#0b1120] border-2 border-[#1e293b]"
  >
    <!-- Retro Spider-Man Header Bar (Clean & Compact) -->
    <div
      class="flex flex-wrap items-center justify-between gap-1.5 px-3 py-1.5 bg-[#155e95] border-b-2 border-black text-white z-10"
    >
      <div class="flex items-center gap-1.5 min-w-0">
        <span
          class="inline-flex items-center gap-1 px-1.5 py-0.5 text-[10px] font-mono font-bold uppercase bg-[#f59e0b] text-slate-950 border border-black shadow-comic-sm shrink-0"
        >
          <Compass class="w-3 h-3" aria-hidden="true" />
          PETA
        </span>
        <span class="text-xs font-display font-bold uppercase tracking-wider text-amber-200 truncate max-w-[160px] sm:max-w-xs">
          {{ store.activeCamera?.name || 'KOTA BANDUNG' }}
        </span>
      </div>

      <!-- Map Controls: Maximize, Terrain & Center Loc -->
      <div class="flex items-center gap-1 shrink-0">
        <!-- Maximize / Focus Map Button -->
        <button
          type="button"
          class="inline-flex items-center gap-1 px-2 py-0.5 rounded text-[11px] font-display font-bold uppercase bg-[#060913] hover:bg-slate-800 text-slate-200 border border-black shadow-comic-sm transition-colors"
          :title="store.viewMode === 'map' ? 'Kembali ke Tampilan Split' : 'Fokus Layar Penuh Peta'"
          @click="store.viewMode = store.viewMode === 'map' ? 'split' : 'map'"
        >
          <Maximize2 v-if="store.viewMode !== 'map'" class="w-3 h-3 text-[#38bdf8]" />
          <Minimize2 v-else class="w-3 h-3 text-[#38bdf8]" />
          <span class="hidden sm:inline">{{ store.viewMode === 'map' ? 'Split' : 'Layar Penuh' }}</span>
        </button>

        <!-- Toggle Terrain -->
        <button
          type="button"
          class="inline-flex items-center gap-1 px-2 py-0.5 rounded text-[11px] font-display font-bold uppercase bg-[#f59e0b] hover:bg-[#fbbf24] text-slate-950 border border-black shadow-comic-sm transition-colors"
          title="Ubah Gaya Peta (Dark / Standar)"
          @click="toggleTileStyle"
        >
          <Layers class="w-3 h-3" aria-hidden="true" />
          <span class="hidden sm:inline">{{ isTacticalRadarMode ? 'Dark' : 'OSM' }}</span>
        </button>

        <!-- Center Location Button -->
        <button
          type="button"
          class="inline-flex items-center gap-1 px-2 py-0.5 rounded text-[11px] font-display font-bold uppercase bg-emerald-500 hover:bg-emerald-400 text-slate-950 border border-black shadow-comic-sm transition-colors"
          title="Pusatkan Peta ke Kamera Aktif / Bandung"
          @click="store.resetMapCenter()"
        >
          <Crosshair class="w-3 h-3" aria-hidden="true" />
          <span class="hidden sm:inline">Pusatkan</span>
        </button>
      </div>
    </div>

    <!-- Leaflet Map Canvas -->
    <div ref="mapContainerRef" class="flex-1 w-full h-full min-h-[280px] z-0"></div>
  </section>
</template>
