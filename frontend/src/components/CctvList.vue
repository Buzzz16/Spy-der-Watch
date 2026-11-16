<script setup lang="ts">
import { ref, onMounted, onBeforeUnmount } from 'vue'
import {
  Search,
  X,
  Star,
  MapPin,
  CircleDot,
  Play,
  Sliders,
  Video,
  VideoOff,
  Sparkles,
  RefreshCw,
  Car,
  Bike,
  ChevronDown,
  ChevronUp,
  PanelRightClose
} from 'lucide-vue-next'
import { useCctvStore, QUICK_LOCATION_CHIPS } from '@/stores/cctvStore'
import SpiderOrnaments from '@/components/SpiderOrnaments.vue'
import type { CategoryTab, CCTVItem } from '@/types/cctv'

const store = useCctvStore()
const searchInputRef = ref<HTMLInputElement | null>(null)
const isChipsCollapsed = ref<boolean>(false)

// Keyboard shortcut '/' to focus search input
function handleGlobalKeydown(e: KeyboardEvent) {
  if (
    e.key === '/' &&
    document.activeElement !== searchInputRef.value &&
    !['INPUT', 'TEXTAREA', 'SELECT'].includes((document.activeElement as HTMLElement)?.tagName || '')
  ) {
    e.preventDefault()
    searchInputRef.value?.focus()
  } else if (e.key === 'Escape' && document.activeElement === searchInputRef.value) {
    searchInputRef.value?.blur()
  }
}

function setTab(tab: CategoryTab) {
  store.activeTab = tab
}

function onSelectCamera(cam: CCTVItem) {
  store.selectCamera(cam, true)
  // On mobile or when in full list mode, immediately switch to video view
  if (store.viewMode === 'list') {
    store.viewMode = 'video'
  }
}

function getTrafficBadgeClasses(status?: string) {
  if (status === 'Kosong') return 'bg-emerald-500 text-slate-950 border-black'
  if (status === 'Normal') return 'bg-amber-400 text-slate-950 border-black'
  if (status === 'Macet') return 'bg-rose-600 text-white border-black'
  return 'bg-slate-800 text-slate-300 border-slate-700'
}

function getTrafficDotClasses(status?: string) {
  if (status === 'Kosong') return 'bg-emerald-950'
  if (status === 'Normal') return 'bg-amber-950'
  if (status === 'Macet') return 'bg-white'
  return 'bg-slate-400'
}

onMounted(() => {
  window.addEventListener('keydown', handleGlobalKeydown)
})

onBeforeUnmount(() => {
  window.removeEventListener('keydown', handleGlobalKeydown)
})
</script>

<template>
  <aside
    aria-label="Katalog 436 Kamera CCTV Bandung"
    class="comic-panel flex flex-col h-full bg-[#0b1120] border-2 border-[#1e293b] rounded-lg overflow-hidden select-none"
  >
    <!-- Top Catalog Header & Search Bar -->
    <div class="relative p-2.5 sm:p-3 bg-[#111c35] border-b-2 border-black space-y-2">
      <!-- Decorative Web Corner Accent -->
      <SpiderOrnaments
        type="web-corner"
        :size="45"
        class="absolute top-0 right-0 pointer-events-none opacity-20"
      />

      <!-- Title + Action buttons (Minimize & Close) -->
      <div class="flex items-center justify-between">
        <div class="flex items-center gap-2">
          <Sliders class="w-4 h-4 text-[#f59e0b]" aria-hidden="true" />
          <h2 class="font-display font-bold text-xs sm:text-sm uppercase tracking-wider text-white">
            Daftar CCTV
          </h2>
          <span
            class="px-1.5 py-0.5 text-[10px] font-mono font-bold tabular-nums bg-[#060913] text-[#38bdf8] border border-[#38bdf8]/50 rounded"
          >
            {{ store.filteredCameras.length }} Titik
          </span>
        </div>

        <div class="flex items-center gap-1">
          <!-- Desktop: Minimize Sidebar to full-width player -->
          <button
            type="button"
            class="hidden lg:flex items-center gap-1 p-1 px-1.5 rounded bg-[#060913] hover:bg-slate-800 text-slate-300 hover:text-white border border-[#1e293b] text-[10px] font-mono"
            title="Ciutkan Panel Samping"
            @click="store.toggleSidebar()"
          >
            <PanelRightClose class="w-3.5 h-3.5" />
            <span class="hidden xl:inline">Ciutkan</span>
          </button>

          <!-- Mobile: Close full list and go back to split -->
          <button
            v-if="store.viewMode === 'list'"
            type="button"
            class="lg:hidden flex items-center gap-1 px-2 py-1 rounded bg-[#e11d48] text-white font-display font-bold text-xs uppercase border border-black shadow-comic-sm"
            @click="store.viewMode = 'split'"
          >
            <X class="w-3.5 h-3.5" />
            <span>Tutup</span>
          </button>
        </div>
      </div>

      <!-- Real-time Search Input -->
      <div class="relative">
        <label for="cctv-search-input" class="sr-only">Cari nama jalan atau lokasi CCTV</label>
        <Search
          class="w-3.5 h-3.5 text-slate-400 absolute left-2.5 top-1/2 -translate-y-1/2 pointer-events-none"
          aria-hidden="true"
        />
        <input
          id="cctv-search-input"
          ref="searchInputRef"
          v-model="store.searchQuery"
          type="text"
          spellcheck="false"
          autocomplete="off"
          placeholder="Cari lokasi (Braga, Dago, Pasupati)... [/]"
          class="w-full h-8 sm:h-9 pl-8 pr-12 rounded-md bg-[#060913] text-xs text-white placeholder:text-slate-400 border border-black focus:border-[#38bdf8] focus:outline-none transition-colors"
        />
        <button
          v-if="store.searchQuery"
          type="button"
          aria-label="Bersihkan pencarian"
          class="absolute right-2 top-1/2 -translate-y-1/2 p-1 rounded text-slate-300 hover:text-white"
          @click="store.searchQuery = ''"
        >
          <X class="w-3.5 h-3.5" aria-hidden="true" />
        </button>
        <kbd
          v-else
          class="pointer-events-none absolute right-2 top-1/2 -translate-y-1/2 px-1 py-0.2 text-[9px] font-mono font-bold text-slate-400 bg-[#111c35] border border-slate-700 rounded"
        >
          /
        </kbd>
      </div>

      <!-- Quick Location Filter Chips (Collapsible to save vertical space) -->
      <div class="space-y-1">
        <div class="flex items-center justify-between text-[11px] font-mono text-slate-300">
          <button
            type="button"
            class="inline-flex items-center gap-1 text-slate-300 hover:text-white font-bold"
            @click="isChipsCollapsed = !isChipsCollapsed"
          >
            <span>Filter Cepat</span>
            <ChevronUp v-if="!isChipsCollapsed" class="w-3.5 h-3.5 text-[#38bdf8]" />
            <ChevronDown v-else class="w-3.5 h-3.5 text-[#38bdf8]" />
            <span v-if="store.activeLocationChip" class="text-[#f59e0b] ml-1">
              ({{ store.activeLocationChip }})
            </span>
          </button>

          <button
            v-if="store.activeLocationChip || store.searchQuery || store.activeTab !== 'all'"
            type="button"
            class="text-[#f59e0b] hover:underline font-semibold text-[10px]"
            @click="store.clearFilters()"
          >
            Reset
          </button>
        </div>

        <!-- Collapsible Chip Container -->
        <div
          v-show="!isChipsCollapsed"
          class="flex flex-wrap gap-1 pt-0.5 transition-all duration-150"
          role="group"
          aria-label="Filter lokasi Bandung"
        >
          <button
            v-for="chip in QUICK_LOCATION_CHIPS"
            :key="chip"
            type="button"
            :aria-pressed="store.activeLocationChip === chip"
            class="px-2 py-0.5 rounded text-[10px] font-display font-bold uppercase tracking-wide border transition-colors duration-150 focus-visible:outline-none"
            :class="
              store.activeLocationChip === chip
                ? 'bg-[#e11d48] text-white border-black shadow-comic-sm'
                : 'bg-[#060913] text-slate-300 border-[#1e293b] hover:border-[#38bdf8] hover:text-white'
            "
            @click="store.toggleLocationChip(chip)"
          >
            {{ chip }}
          </button>
        </div>
      </div>

      <!-- 4 Category Tabs with Live Counts -->
      <div
        class="grid grid-cols-4 gap-1 pt-0.5"
        role="tablist"
        aria-label="Filter kategori status CCTV"
      >
        <!-- Semua -->
        <button
          type="button"
          role="tab"
          :aria-selected="store.activeTab === 'all'"
          class="flex items-center justify-center gap-0.5 px-1 py-1 rounded text-[10px] font-display font-bold uppercase border transition-colors tabular-nums"
          :class="
            store.activeTab === 'all'
              ? 'bg-[#38bdf8] text-slate-950 border-black shadow-comic-sm'
              : 'bg-[#060913] text-slate-300 border-[#1e293b] hover:border-slate-600'
          "
          @click="setTab('all')"
        >
          <span>Semua ({{ store.totalCount }})</span>
        </button>

        <!-- Favorit -->
        <button
          type="button"
          role="tab"
          :aria-selected="store.activeTab === 'favorites'"
          class="flex items-center justify-center gap-0.5 px-1 py-1 rounded text-[10px] font-display font-bold uppercase border transition-colors tabular-nums"
          :class="
            store.activeTab === 'favorites'
              ? 'bg-[#f59e0b] text-slate-950 border-black shadow-comic-sm'
              : 'bg-[#060913] text-slate-300 border-[#1e293b] hover:border-slate-600'
          "
          @click="setTab('favorites')"
        >
          <Star
            class="w-3 h-3 shrink-0"
            :class="store.activeTab === 'favorites' ? 'fill-slate-950 text-slate-950' : 'text-amber-400'"
            aria-hidden="true"
          />
          <span>Fav ({{ store.favoriteCount }})</span>
        </button>

        <!-- Online -->
        <button
          type="button"
          role="tab"
          :aria-selected="store.activeTab === 'online'"
          class="flex items-center justify-center gap-0.5 px-1 py-1 rounded text-[10px] font-display font-bold uppercase border transition-colors tabular-nums"
          :class="
            store.activeTab === 'online'
              ? 'bg-emerald-500 text-slate-950 border-black shadow-comic-sm'
              : 'bg-[#060913] text-slate-300 border-[#1e293b] hover:border-slate-600'
          "
          @click="setTab('online')"
        >
          <CircleDot
            class="w-3 h-3 shrink-0"
            :class="store.activeTab === 'online' ? 'text-slate-950' : 'text-emerald-400'"
            aria-hidden="true"
          />
          <span>On ({{ store.onlineCount }})</span>
        </button>

        <!-- Offline -->
        <button
          type="button"
          role="tab"
          :aria-selected="store.activeTab === 'offline'"
          class="flex items-center justify-center gap-0.5 px-1 py-1 rounded text-[10px] font-display font-bold uppercase border transition-colors tabular-nums"
          :class="
            store.activeTab === 'offline'
              ? 'bg-rose-600 text-white border-black shadow-comic-sm'
              : 'bg-[#060913] text-slate-300 border-[#1e293b] hover:border-slate-600'
          "
          @click="setTab('offline')"
        >
          <CircleDot
            class="w-3 h-3 shrink-0"
            :class="store.activeTab === 'offline' ? 'text-white' : 'text-rose-400'"
            aria-hidden="true"
          />
          <span>Off ({{ store.offlineCount }})</span>
        </button>
      </div>
    </div>

    <!-- Background YOLO Scanner Header (Visible only on Favorites Tab) -->
    <div
      v-if="store.activeTab === 'favorites'"
      class="p-2 bg-[#0e172a] border-b-2 border-black space-y-1.5 shrink-0"
    >
      <div class="flex items-center justify-between text-xs font-mono">
        <span class="flex items-center gap-1.5 text-amber-300 font-bold uppercase text-[11px]">
          <Sparkles
            class="w-3.5 h-3.5 text-amber-400"
            :class="store.isScanningFavorites ? 'animate-spin' : ''"
            aria-hidden="true"
          />
          <span>Auto Monitor Favorit</span>
        </span>

        <button
          type="button"
          :disabled="store.isScanningFavorites || store.favoriteCount === 0"
          class="inline-flex items-center gap-1 px-2 py-0.5 rounded text-[10px] font-display font-bold uppercase bg-[#f59e0b] hover:bg-[#fbbf24] text-slate-950 border border-black shadow-comic-sm disabled:opacity-50"
          @click="store.scanFavoritesBatch(true)"
        >
          <RefreshCw
            class="w-3 h-3"
            :class="store.isScanningFavorites ? 'animate-spin' : ''"
            aria-hidden="true"
          />
          <span>{{ store.isScanningFavorites ? 'Memindai...' : 'Scan Semua' }}</span>
        </button>
      </div>

      <!-- Favorite Traffic Condition Stats -->
      <div class="flex flex-wrap items-center gap-1 text-[10px] font-mono tabular-nums">
        <span
          class="px-1.5 py-0.5 rounded bg-emerald-950 text-emerald-300 border border-emerald-500/50"
          title="Kamera kondisi lengang (0-5 kendaraan)"
        >
          Kosong: {{ store.favoriteCongestionStats.kosong }}
        </span>
        <span
          class="px-1.5 py-0.5 rounded bg-amber-950 text-amber-300 border border-amber-500/50"
          title="Kamera kondisi normal (6-15 kendaraan)"
        >
          Normal: {{ store.favoriteCongestionStats.normal }}
        </span>
        <span
          class="px-1.5 py-0.5 rounded bg-rose-950 text-rose-300 border border-rose-500/50"
          title="Kamera kondisi padat/macet (>15 kendaraan)"
        >
          Macet: {{ store.favoriteCongestionStats.macet }}
        </span>
      </div>
    </div>

    <!-- Scrollable Camera List -->
    <div class="flex-1 overflow-y-auto divide-y divide-[#1e293b] bg-[#060913]">
      <!-- Empty State -->
      <div
        v-if="store.filteredCameras.length === 0"
        class="p-6 text-center flex flex-col items-center justify-center"
      >
        <VideoOff class="w-8 h-8 text-slate-500 mb-2" aria-hidden="true" />
        <p class="font-display font-bold text-xs sm:text-sm uppercase text-slate-200">
          {{ store.activeTab === 'favorites' ? 'Belum Ada CCTV Favorit' : 'Tidak Ada Kamera yang Cocok' }}
        </p>
        <p class="text-[11px] text-slate-400 mt-1 max-w-xs">
          {{
            store.activeTab === 'favorites'
              ? 'Tandai CCTV dengan tombol bintang ★ untuk memantau kondisi macet/normal secara otomatis di background!'
              : 'Coba ubah kata kunci pencarian atau reset filter lokasi.'
          }}
        </p>
        <button
          type="button"
          class="mt-3 px-3 py-1 rounded bg-[#e11d48] text-white font-display font-bold text-xs uppercase border border-black shadow-comic-sm"
          @click="store.clearFilters()"
        >
          Tampilkan Semua ({{ store.totalCount }})
        </button>
      </div>

      <!-- Camera List Rows -->
      <article
        v-for="cam in store.filteredCameras"
        :key="cam.id"
        class="group flex items-center justify-between gap-2 px-3 py-2 transition-colors duration-150 cursor-pointer"
        :class="
          store.activeCameraId === cam.id
            ? 'bg-[#111c35] border-l-4 border-l-[#e11d48]'
            : 'hover:bg-[#0b1120]'
        "
        @click="onSelectCamera(cam)"
      >
        <div class="min-w-0 flex-1">
          <div class="flex items-center gap-1.5 mb-0.5">
            <!-- Number Index (#001) -->
            <span
              class="px-1 py-0.2 text-[10px] font-mono font-bold tabular-nums rounded border"
              :class="
                store.activeCameraId === cam.id
                  ? 'bg-[#e11d48] text-white border-black'
                  : 'bg-[#0b1120] text-slate-300 border-[#1e293b]'
              "
            >
              #{{ String(cam.id).padStart(3, '0') }}
            </span>

            <!-- Online / Offline Badge -->
            <span
              class="inline-flex items-center gap-0.5 px-1 py-0.2 text-[9px] font-mono font-bold uppercase rounded border"
              :class="
                cam.status === 'ONLINE'
                  ? 'bg-emerald-950/90 text-emerald-300 border-emerald-500/50'
                  : 'bg-rose-950/90 text-rose-300 border-rose-500/50'
              "
            >
              <Video v-if="cam.status === 'ONLINE'" class="w-2.5 h-2.5" aria-hidden="true" />
              <VideoOff v-else class="w-2.5 h-2.5" aria-hidden="true" />
              {{ cam.status }}
            </span>

            <!-- Vendor Tag -->
            <span
              v-if="cam.vendor || cam.dinas"
              class="px-1 py-0.2 text-[9px] font-mono uppercase text-[#38bdf8] bg-[#0b1120] border border-[#1e293b] rounded truncate max-w-[90px]"
            >
              {{ cam.vendor || cam.dinas }}
            </span>
          </div>

          <!-- Camera Name -->
          <h3
            class="font-display font-bold text-xs uppercase truncate transition-colors"
            :class="store.activeCameraId === cam.id ? 'text-[#f59e0b]' : 'text-slate-100 group-hover:text-white'"
          >
            {{ cam.name }}
          </h3>

          <!-- Real-time / Background Traffic Congestion Pill (Macet / Normal / Kosong) -->
          <div
            v-if="store.analysisHistory[cam.id] && !store.analysisHistory[cam.id].error"
            class="mt-1 flex flex-wrap items-center gap-1 text-[10px] font-mono"
          >
            <!-- Status Badge (Kosong / Normal / Macet) -->
            <span
              class="inline-flex items-center gap-0.5 px-1.5 py-0.2 rounded font-display font-bold text-[9px] uppercase border shadow-comic-sm"
              :class="getTrafficBadgeClasses(store.analysisHistory[cam.id].status)"
            >
              <span
                class="w-1.5 h-1.5 rounded-full"
                :class="getTrafficDotClasses(store.analysisHistory[cam.id].status)"
              />
              {{ store.analysisHistory[cam.id].status }}
            </span>

            <!-- Vehicle Breakdown Summary -->
            <span class="text-slate-300 tabular-nums">
              {{ store.analysisHistory[cam.id].total_vehicles }} Kendaraan
            </span>
            <span
              v-if="store.analysisHistory[cam.id].breakdown?.motorcycle > 0"
              class="inline-flex items-center gap-0.5 text-amber-300 font-semibold"
              title="Sepeda Motor Terdeteksi"
            >
              <Bike class="w-2.5 h-2.5" aria-hidden="true" />
              {{ store.analysisHistory[cam.id].breakdown.motorcycle }}
            </span>
            <span
              v-if="store.analysisHistory[cam.id].breakdown?.car > 0"
              class="inline-flex items-center gap-0.5 text-[#38bdf8]"
              title="Mobil Terdeteksi"
            >
              <Car class="w-2.5 h-2.5" aria-hidden="true" />
              {{ store.analysisHistory[cam.id].breakdown.car }}
            </span>
          </div>

          <!-- Scanning in Progress Indicator -->
          <div
            v-else-if="
              store.favoriteScanningIds.has(cam.id) ||
              (store.isScanningActiveCamera && store.activeCameraId === cam.id)
            "
            class="mt-1 flex items-center gap-1 text-[10px] font-mono text-amber-400 animate-pulse"
          >
            <RefreshCw class="w-2.5 h-2.5 animate-spin" aria-hidden="true" />
            <span>Memindai AI...</span>
          </div>
        </div>

        <!-- Row Action Buttons: Fly Map & Favorite Toggle -->
        <div class="flex items-center gap-1 shrink-0" @click.stop>
          <button
            type="button"
            :aria-label="`Putar ${cam.name}`"
            class="p-1.5 rounded bg-[#0b1120] hover:bg-[#e11d48] text-slate-300 hover:text-white border border-[#1e293b] transition-colors"
            title="Putar Stream"
            @click="onSelectCamera(cam)"
          >
            <Play class="w-3 h-3" aria-hidden="true" />
          </button>

          <button
            type="button"
            :aria-label="`Lihat lokasi ${cam.name} di peta`"
            class="p-1.5 rounded bg-[#0b1120] hover:bg-[#0284c7] text-[#38bdf8] hover:text-white border border-[#1e293b] transition-colors"
            title="Terbang ke Titik Peta"
            @click="store.flyToCamera(cam, 17)"
          >
            <MapPin class="w-3 h-3" aria-hidden="true" />
          </button>

          <button
            type="button"
            :aria-label="
              store.isFavorite(cam.id)
                ? `Hapus ${cam.name} dari favorit`
                : `Simpan ${cam.name} ke favorit`
            "
            :aria-pressed="store.isFavorite(cam.id)"
            class="p-1.5 rounded border transition-colors"
            :class="
              store.isFavorite(cam.id)
                ? 'bg-[#f59e0b] text-slate-950 border-black'
                : 'bg-[#0b1120] text-slate-400 hover:text-amber-400 border-[#1e293b]'
            "
            :title="store.isFavorite(cam.id) ? 'Hapus dari Favorit' : 'Favoritkan untuk Auto AI Scan'"
            @click="store.toggleFavorite(cam.id)"
          >
            <Star
              class="w-3 h-3"
              :class="store.isFavorite(cam.id) ? 'fill-slate-950 text-slate-950' : ''"
              aria-hidden="true"
            />
          </button>
        </div>
      </article>
    </div>
  </aside>
</template>
