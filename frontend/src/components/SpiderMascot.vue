<script setup lang="ts">
import { ref, computed } from 'vue'
import { Sparkles, X, ChevronUp, Radio } from 'lucide-vue-next'
import { useCctvStore } from '@/stores/cctvStore'

const store = useCctvStore()

const isMinimized = ref<boolean>(typeof window !== 'undefined' && window.innerWidth < 768)
const showSpeechBubble = ref<boolean>(typeof window !== 'undefined' && window.innerWidth >= 768)
const speechIndex = ref<number>(0)
const isThwipPopping = ref<boolean>(false)

const spideyQuotes = [
  'Dengan 436 CCTV Bandung, tanggung jawab pemantauan kita sangat besar! 🕷️',
  'THWIP! AI melacak mobil & motor per 0,1 detik secara dinamis!',
  'Bintang ★ CCTV favoritmu agar dipindai bersamaan di background!',
  'Bisa rekam durasi CCTV langsung ke komputermu dengan tombol Rekam!',
  'Kotak AI bisa disembunyikan kapan saja lewat tombol Kotak AI: ON/OFF.',
  'Area ramai? Tenang, Spidey bisa berayun lewat jalur atas gedung!',
  'Spider-Sense Spidey memantau kondisi Kosong, Normal, hingga Macet!'
]

const currentQuote = computed(() => spideyQuotes[speechIndex.value % spideyQuotes.length])

// Spider sense alert if any favorite camera or active camera is Macet
const isSpiderSenseAlert = computed(() => {
  if (store.currentAnalysis?.status === 'Macet') return true
  return store.favoriteCongestionStats.macet > 0
})

function nextQuote() {
  speechIndex.value++
  isThwipPopping.value = true
  setTimeout(() => {
    isThwipPopping.value = false
  }, 700)
}

function toggleMinimize() {
  isMinimized.value = !isMinimized.value
}
</script>

<template>
  <!-- Floating Chibi Spidey Interactive Mascot -->
  <aside
    aria-label="Maskot Asisten Chibi Spider-Man"
    class="fixed bottom-3 right-3 z-40 flex flex-col items-end select-none pointer-events-none"
  >
    <!-- Comic Speech Bubble -->
    <div
      v-if="!isMinimized && showSpeechBubble"
      class="pointer-events-auto max-w-[260px] sm:max-w-[300px] mb-2 p-3 rounded-xl bg-[#0b1120] text-slate-100 border-2 border-black shadow-comic text-xs font-mono relative transition-all duration-200"
      :class="isSpiderSenseAlert ? 'border-amber-400 bg-amber-950/90' : 'bg-[#0b1120]'"
    >
      <!-- Speech Arrow pointing down to Spidey -->
      <div
        class="absolute -bottom-2 right-8 w-3 h-3 bg-[#0b1120] border-r-2 border-b-2 border-black rotate-45"
        :class="isSpiderSenseAlert ? 'bg-amber-950 border-amber-400' : 'bg-[#0b1120] border-black'"
      />

      <!-- Close Speech Bubble Button -->
      <button
        type="button"
        aria-label="Tutup pesan Spidey"
        class="absolute -top-2 -right-2 w-5 h-5 rounded-full bg-[#e11d48] text-white border border-black flex items-center justify-center hover:scale-110 transition-transform"
        @click="showSpeechBubble = false"
      >
        <X class="w-3 h-3" />
      </button>

      <!-- Spider Sense Alert Header if active -->
      <div
        v-if="isSpiderSenseAlert"
        class="flex items-center gap-1.5 text-amber-300 font-display font-bold uppercase text-[10px] mb-1 animate-pulse"
      >
        <Radio class="w-3.5 h-3.5 text-rose-500 animate-ping" />
        <span>⚡ SPIDER-SENSE: KEMACETAN TERDETEKSI!</span>
      </div>

      <!-- Spidey Quote Text -->
      <p class="text-slate-200 text-xs leading-relaxed font-sans cursor-pointer" @click="nextQuote">
        {{ currentQuote }}
      </p>

      <!-- Hint to Click -->
      <div class="mt-2 flex items-center justify-between text-[10px] text-slate-400 font-mono">
        <span class="text-[#38bdf8] hover:underline cursor-pointer" @click="nextQuote">
          💬 Klik Spidey untuk obrolan lain
        </span>
        <span class="text-amber-400 font-bold">#SpideyBandung</span>
      </div>
    </div>

    <!-- Comic "THWIP!" Web Shoot Effect Pop -->
    <div
      v-if="isThwipPopping"
      class="pointer-events-none mb-1 mr-4 px-2.5 py-0.5 rounded bg-[#f59e0b] text-slate-950 font-display font-extrabold text-sm uppercase border-2 border-black shadow-comic-sm animate-thwip z-50"
    >
      🕸️ THWIP!!
    </div>

    <!-- Chibi Spider-Man Character / Minimized Toggle Badge -->
    <div class="pointer-events-auto flex items-center gap-1.5">
      <!-- Minimized Spidey Coin Badge -->
      <button
        v-if="isMinimized"
        type="button"
        aria-label="Buka Asisten Chibi Spider-Man"
        class="group flex items-center gap-2 px-3 py-1.5 rounded-full bg-[#e11d48] hover:bg-[#f43f5e] text-white border-2 border-black shadow-comic transition-transform hover:scale-105 active:scale-95"
        @click="toggleMinimize"
      >
        <span class="w-5 h-5 flex items-center justify-center font-display font-bold">🕷️</span>
        <span class="font-display font-bold text-xs uppercase tracking-wider">Chibi Spidey</span>
        <ChevronUp class="w-3.5 h-3.5 group-hover:-translate-y-0.5 transition-transform" />
      </button>

      <!-- Full Chibi Spidey Figure -->
      <div v-else class="relative group cursor-pointer" @click="nextQuote">
        <!-- Spider-Sense Tingling Energy Ring (when traffic is macet) -->
        <div
          v-if="isSpiderSenseAlert"
          class="absolute -top-3 left-1/2 -translate-x-1/2 flex items-center justify-center animate-spider-tingle pointer-events-none"
        >
          <span class="text-base">⚡🕷️⚡</span>
        </div>

        <!-- Full Cute Chibi Spider-Man SVG Character -->
        <div
          class="animate-spidey-bob transition-transform group-hover:scale-110 active:scale-95 drop-shadow-[0_6px_10px_rgba(0,0,0,0.7)]"
          title="Klik aku untuk tips Spider-Watch!"
        >
          <svg
            width="72"
            height="84"
            viewBox="0 0 100 115"
            fill="none"
            xmlns="http://www.w3.org/2000/svg"
          >
            <!-- Web Strand coming from hand -->
            <path d="M78 68L95 40" stroke="#FFFFFF" stroke-width="2" stroke-dasharray="3 2" />
            <circle cx="95" cy="40" r="3" fill="#38BDF8" />

            <!-- Chibi Feet / Boots -->
            <ellipse cx="38" cy="108" rx="10" ry="6" fill="#E11D48" stroke="#000000" stroke-width="3" />
            <ellipse cx="62" cy="108" rx="10" ry="6" fill="#E11D48" stroke="#000000" stroke-width="3" />

            <!-- Cute Legs (Blue Superhero Tights) -->
            <path d="M38 88V106" stroke="#0284C7" stroke-width="12" stroke-linecap="round" />
            <path d="M62 88V106" stroke="#0284C7" stroke-width="12" stroke-linecap="round" />

            <!-- Chibi Body / Torso (Red with Blue Sides) -->
            <rect x="30" y="66" width="40" height="26" rx="10" fill="#E11D48" stroke="#000000" stroke-width="3.5" />
            <path d="M30 72C30 80 34 88 38 92H30V72Z" fill="#0284C7" />
            <path d="M70 72C70 80 66 88 62 92H70V72Z" fill="#0284C7" />

            <!-- Chest Spider Emblem -->
            <ellipse cx="50" cy="78" rx="3.5" ry="5" fill="#000000" />
            <path d="M44 73L50 78L56 73M43 82L50 80L57 82" stroke="#000000" stroke-width="1.8" />

            <!-- Left Arm (Waving cute hand) -->
            <path d="M30 72L18 64L14 56" stroke="#E11D48" stroke-width="8" stroke-linecap="round" stroke-linejoin="round" />
            <circle cx="13" cy="54" r="5" fill="#E11D48" stroke="#000000" stroke-width="2" />

            <!-- Right Arm (Web shooter pose) -->
            <path d="M70 72L80 70L86 64" stroke="#E11D48" stroke-width="8" stroke-linecap="round" stroke-linejoin="round" />
            <circle cx="86" cy="64" r="5" fill="#E11D48" stroke="#000000" stroke-width="2" />

            <!-- BIG CUTE CHIBI HEAD -->
            <circle cx="50" cy="40" r="34" fill="#E11D48" stroke="#000000" stroke-width="4" />

            <!-- Mask Web Grid Pattern -->
            <path d="M50 6V74" stroke="#000000" stroke-width="2.2" />
            <path d="M16 40H84" stroke="#000000" stroke-width="2.2" />
            <path d="M26 16L74 64" stroke="#000000" stroke-width="1.8" />
            <path d="M74 16L26 64" stroke="#000000" stroke-width="1.8" />

            <!-- Web Concentric Arcs on Mask -->
            <circle cx="50" cy="40" r="14" fill="none" stroke="#000000" stroke-width="1.8" />
            <circle cx="50" cy="40" r="25" fill="none" stroke="#000000" stroke-width="1.8" />

            <!-- Huge Expressive Chibi Eyes (Kawaii Spider Mask Style) -->
            <!-- Left Eye -->
            <path
              d="M26 38C29 26 42 27 46 38C44 49 32 52 26 38Z"
              fill="#FFFFFF"
              stroke="#000000"
              stroke-width="3.5"
            />
            <ellipse cx="36" cy="38" rx="3.5" ry="5" fill="#38BDF8" />
            <circle cx="34" cy="36" r="2" fill="#FFFFFF" />

            <!-- Right Eye -->
            <path
              d="M74 38C71 26 58 27 54 38C56 49 68 52 74 38Z"
              fill="#FFFFFF"
              stroke="#000000"
              stroke-width="3.5"
            />
            <ellipse cx="64" cy="38" rx="3.5" ry="5" fill="#38BDF8" />
            <circle cx="62" cy="36" r="2" fill="#FFFFFF" />
          </svg>
        </div>

        <!-- Minimize Button -->
        <button
          type="button"
          aria-label="Sembunyikan asisten Spidey"
          class="absolute -top-1 -right-1 w-5 h-5 rounded-full bg-[#111c35] hover:bg-[#e11d48] text-slate-300 hover:text-white border border-black flex items-center justify-center opacity-0 group-hover:opacity-100 transition-opacity"
          title="Kecilkan Spidey"
          @click.stop="toggleMinimize"
        >
          <X class="w-3 h-3" />
        </button>
      </div>
    </div>
  </aside>
</template>

