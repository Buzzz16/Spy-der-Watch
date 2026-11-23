<script setup lang="ts">
import { onMounted } from 'vue'
import {
  LayoutGrid,
  Video,
  Map as MapIcon,
  Radio,
  Star,
  Sparkles,
  ListFilter,
  PanelRightClose,
  PanelRightOpen,
  FlaskConical,
  ShieldCheck
} from 'lucide-vue-next'
import { useCctvStore } from '@/stores/cctvStore'
import VideoPlayer from '@/components/VideoPlayer.vue'
import MapView from '@/components/MapView.vue'
import CctvList from '@/components/CctvList.vue'
import TrafficAnalysisModal from '@/components/TrafficAnalysisModal.vue'
import ModelAccuracyTestModal from '@/components/ModelAccuracyTestModal.vue'
import SecurityGovernanceModal from '@/components/SecurityGovernanceModal.vue'
import SpiderOrnaments from '@/components/SpiderOrnaments.vue'
import SpiderMascot from '@/components/SpiderMascot.vue'
import type { ViewMode } from '@/types/cctv'

const store = useCctvStore()

function setViewMode(mode: ViewMode) {
  store.viewMode = mode
}

onMounted(() => {
  store.fetchCameras()
})
</script>

<template>
  <div class="relative flex flex-col h-dvh w-screen overflow-hidden bg-halftone-dark text-slate-100">
    <!-- Spider-Web Decorative Corner Overlay (Top-Right) -->
    <div class="absolute top-0 right-0 z-30 pointer-events-none">
      <SpiderOrnaments type="web-corner" :size="80" class="opacity-25" />
    </div>

    <!-- Top Command Navbar (Spider-Man Tactical Tracker Theme) -->
    <header
      class="relative shrink-0 flex flex-wrap items-center justify-between gap-2.5 px-3 sm:px-4 py-2 bg-[#0b1120] border-b-2 border-black shadow-comic z-20"
    >
      <!-- Brand Identity with Spider-Man Logo -->
      <div class="flex items-center gap-2.5">
        <div
          class="flex items-center justify-center w-9 h-9 sm:w-10 sm:h-10 rounded-lg bg-[#e11d48] border-2 border-black shadow-comic-sm text-white shrink-0 hover:scale-105 transition-transform"
        >
          <SpiderOrnaments type="logo" :size="28" />
        </div>
        <div>
          <div class="flex items-center gap-1.5">
            <h1
              class="font-display font-extrabold text-sm sm:text-base tracking-wider uppercase text-white leading-none flex items-center gap-1"
            >
              <span>SPIDER-WATCH</span>
              <span class="text-[#38bdf8]">//</span>
              <span class="hidden xs:inline">BANDUNG CCTV AI</span>
              <span class="xs:hidden">CCTV</span>
            </h1>
            <span
              class="hidden md:inline-flex items-center gap-1 px-1.5 py-0.5 text-[9px] font-mono font-bold uppercase bg-[#f59e0b] text-slate-950 border border-black rounded shadow-comic-sm"
              title="Menggunakan Model AI Terlatih: best.pt"
            >
              <Sparkles class="w-2.5 h-2.5" aria-hidden="true" />
              YOLOv8 &bull; best.pt
            </span>
          </div>
          <!-- Clean & concise status info (no technical URL spam) -->
          <p class="text-[11px] font-mono text-slate-300 tabular-nums mt-0.5 flex items-center gap-1.5">
            <span class="inline-flex items-center gap-1 text-emerald-400 font-semibold">
              <span class="w-1.5 h-1.5 rounded-full bg-emerald-400 animate-pulse" />
              {{ store.onlineCount }} Online
            </span>
            <span class="text-slate-600">&bull;</span>
            <span class="text-rose-400">{{ store.offlineCount }} Offline</span>
            <template v-if="store.favoriteCount > 0">
              <span class="text-slate-600">&bull;</span>
              <span class="text-amber-400 font-semibold">{{ store.favoriteCount }} Favorit</span>
            </template>
          </p>
        </div>
      </div>

      <!-- CENTER: TEST AKURASI AI & KONTROL KEAMANAN SIBER -->
      <div class="flex items-center justify-center gap-2">
        <button
          type="button"
          class="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg bg-[#e11d48] hover:bg-[#f43f5e] active:scale-95 text-white font-display font-bold text-xs uppercase tracking-wider border-2 border-black shadow-comic-sm transition-all focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#f59e0b]"
          title="Uji Akurasi Model AI dengan Mengunggah Gambar atau Video Kustom"
          @click="store.isTestModalOpen = true"
        >
          <FlaskConical class="w-4 h-4 text-amber-300 animate-pulse" aria-hidden="true" />
          <span>Test Akurasi AI</span>
          <span class="hidden xl:inline-block px-1.5 py-0.2 rounded bg-black/40 text-[10px] font-mono text-amber-300">
            Upload Uji
          </span>
        </button>

        <!-- KONTROL KEAMANAN SIBER NIST / ISO -->
        <button
          type="button"
          class="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg bg-[#0284c7] hover:bg-[#0369a1] active:scale-95 text-white font-display font-bold text-xs uppercase tracking-wider border-2 border-black shadow-comic-sm transition-all focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#38bdf8]"
          title="Buka Pusat Tata Kelola Keamanan Siber (NIST SP 800-53 / ISO 27001)"
          @click="store.isSecurityModalOpen = true"
        >
          <ShieldCheck class="w-4 h-4 text-emerald-300" aria-hidden="true" />
          <span>Kontrol Keamanan</span>
          <span class="hidden md:inline-block px-1.5 py-0.2 rounded bg-black/40 text-[10px] font-mono text-emerald-300 font-bold">
            96%
          </span>
        </button>
      </div>

      <!-- Segmented View Mode Switcher + Minimize/Maximize Controls -->
      <div class="flex items-center gap-1.5 sm:gap-2">
        <div
          class="inline-flex items-center p-0.5 sm:p-1 rounded-lg bg-[#060913] border-2 border-black shadow-comic-sm"
          role="group"
          aria-label="Pengatur Mode Tampilan Layar"
        >
          <!-- Split Mode -->
          <button
            type="button"
            :aria-pressed="store.viewMode === 'split'"
            class="inline-flex items-center gap-1 px-2 sm:px-2.5 py-1.5 rounded-md font-display font-bold text-xs uppercase tracking-wider transition-colors duration-150 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#f59e0b]"
            :class="
              store.viewMode === 'split'
                ? 'bg-[#e11d48] text-white border border-black shadow-comic-sm'
                : 'text-slate-300 hover:text-white hover:bg-[#111c35]'
            "
            title="Tampilkan Video & Peta bersamaan"
            @click="setViewMode('split')"
          >
            <LayoutGrid class="w-3.5 h-3.5" aria-hidden="true" />
            <span class="hidden sm:inline">Split</span>
          </button>

          <!-- Video Focus -->
          <button
            type="button"
            :aria-pressed="store.viewMode === 'video'"
            class="inline-flex items-center gap-1 px-2 sm:px-2.5 py-1.5 rounded-md font-display font-bold text-xs uppercase tracking-wider transition-colors duration-150 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#f59e0b]"
            :class="
              store.viewMode === 'video'
                ? 'bg-[#f59e0b] text-slate-950 border border-black shadow-comic-sm'
                : 'text-slate-300 hover:text-white hover:bg-[#111c35]'
            "
            title="Layar Penuh Fokus Pemutar Video"
            @click="setViewMode('video')"
          >
            <Video class="w-3.5 h-3.5" aria-hidden="true" />
            <span class="hidden sm:inline">Video</span>
          </button>

          <!-- Map Focus -->
          <button
            type="button"
            :aria-pressed="store.viewMode === 'map'"
            class="inline-flex items-center gap-1 px-2 sm:px-2.5 py-1.5 rounded-md font-display font-bold text-xs uppercase tracking-wider transition-colors duration-150 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#f59e0b]"
            :class="
              store.viewMode === 'map'
                ? 'bg-[#38bdf8] text-slate-950 border border-black shadow-comic-sm'
                : 'text-slate-300 hover:text-white hover:bg-[#111c35]'
            "
            title="Layar Penuh Fokus Peta Bandung"
            @click="setViewMode('map')"
          >
            <MapIcon class="w-3.5 h-3.5" aria-hidden="true" />
            <span class="hidden sm:inline">Peta</span>
          </button>

          <!-- List View Mode (Mobile-friendly direct tab) -->
          <button
            type="button"
            :aria-pressed="store.viewMode === 'list'"
            class="inline-flex items-center gap-1 px-2 sm:px-2.5 py-1.5 rounded-md font-display font-bold text-xs uppercase tracking-wider transition-colors duration-150 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#f59e0b]"
            :class="
              store.viewMode === 'list'
                ? 'bg-[#10b981] text-slate-950 border border-black shadow-comic-sm'
                : 'text-slate-300 hover:text-white hover:bg-[#111c35]'
            "
            title="Daftar 436 Kamera CCTV"
            @click="setViewMode('list')"
          >
            <ListFilter class="w-3.5 h-3.5" aria-hidden="true" />
            <span class="hidden sm:inline">Daftar</span>
          </button>
        </div>

        <!-- Sidebar Collapse / Expand Toggle Button (Desktop & Tablet) -->
        <button
          type="button"
          class="hidden lg:inline-flex items-center gap-1.5 px-2.5 py-1.5 rounded-lg bg-[#060913] hover:bg-[#111c35] text-slate-200 hover:text-white border-2 border-black shadow-comic-sm font-display font-bold text-xs uppercase tracking-wider transition-colors"
          :title="store.isSidebarCollapsed ? 'Buka Panel Daftar CCTV' : 'Ciutkan / Minimalkan Panel Daftar'"
          @click="store.toggleSidebar()"
        >
          <PanelRightOpen v-if="store.isSidebarCollapsed" class="w-4 h-4 text-[#38bdf8]" />
          <PanelRightClose v-else class="w-4 h-4 text-slate-400" />
          <span class="hidden xl:inline">{{ store.isSidebarCollapsed ? 'Buka Panel' : 'Minimalkan' }}</span>
        </button>
      </div>
    </header>

    <!-- Main Dashboard Grid Workspace -->
    <main
      class="flex-1 min-h-0 grid gap-3 p-2 sm:p-3 overflow-hidden transition-all duration-200"
      :class="[
        store.isSidebarCollapsed || store.viewMode === 'list'
          ? 'grid-cols-1'
          : 'grid-cols-1 lg:grid-cols-[1fr_360px] xl:grid-cols-[1fr_400px]'
      ]"
    >
      <!-- Primary Stage: Video Player & OpenStreetMap (Visible when not in full-screen list mode) -->
      <div
        v-show="store.viewMode !== 'list'"
        class="flex flex-col min-h-0 gap-3 h-full overflow-hidden"
      >
        <!-- SPLIT MODE: Video on top, Map on bottom -->
        <template v-if="store.viewMode === 'split'">
          <div class="shrink-0 transition-all duration-200">
            <VideoPlayer />
          </div>
          <div class="flex-1 min-h-[220px]">
            <MapView />
          </div>
        </template>

        <!-- VIDEO FOCUS MODE: Full Height Video Player -->
        <template v-else-if="store.viewMode === 'video'">
          <div class="flex-1 h-full min-h-0 overflow-y-auto flex flex-col justify-center">
            <VideoPlayer />
          </div>
        </template>

        <!-- MAP FOCUS MODE: 100% Full-Height OpenStreetMap -->
        <template v-else-if="store.viewMode === 'map'">
          <div class="flex-1 h-full min-h-[300px]">
            <MapView />
          </div>
        </template>
      </div>

      <!-- Right Sidebar Catalog: Search, Location Chips, Tabs & 436 Camera List -->
      <div
        v-show="store.viewMode === 'list' || (!store.isSidebarCollapsed && store.viewMode !== 'video' && store.viewMode !== 'map')"
        class="h-full min-h-0 transition-all duration-200"
        :class="store.viewMode === 'list' ? 'col-span-full' : ''"
      >
        <CctvList />
      </div>
    </main>

    <!-- Floating Restore Panel Button when Sidebar is Collapsed on Desktop -->
    <button
      v-if="store.isSidebarCollapsed && store.viewMode !== 'list'"
      type="button"
      class="hidden lg:flex fixed right-4 bottom-5 z-30 items-center gap-2 px-3 py-2 rounded-lg bg-[#0b1120] hover:bg-[#111c35] text-[#38bdf8] border-2 border-black shadow-comic font-display font-bold text-xs uppercase tracking-wider transition-transform hover:scale-105 active:scale-95"
      @click="store.toggleSidebar()"
    >
      <PanelRightOpen class="w-4 h-4" />
      <span>Buka Daftar CCTV ({{ store.totalCount }})</span>
    </button>

    <!-- Interactive Floating Chibi Spider-Man Mascot Companion -->
    <SpiderMascot />

    <!-- YOLOv8 Traffic Analysis Modal -->
    <TrafficAnalysisModal />

    <!-- AI Model Accuracy & Custom Upload Test Modal -->
    <ModelAccuracyTestModal />

    <!-- Cyber Security Governance & Controls Center Modal (NIST SP 800-53 / ISO 27001) -->
    <SecurityGovernanceModal />
  </div>
</template>
