<script setup lang="ts">
// Spider-Man decorative ornaments: Spider Emblem, Spider Web corners, and Hanging Chibi Spidey
defineProps<{
  type?: 'web-corner' | 'logo' | 'hanging-chibi' | 'peeking-chibi'
  size?: number | string
  className?: string
}>()
</script>

<template>
  <!-- 1. SPIDER-MAN ICONIC EMBLEM LOGO -->
  <svg
    v-if="type === 'logo'"
    :width="size || 36"
    :height="size || 36"
    viewBox="0 0 100 100"
    fill="none"
    xmlns="http://www.w3.org/2000/svg"
    class="shrink-0 drop-shadow-[0_2px_4px_rgba(0,0,0,0.6)]"
    :class="className"
  >
    <!-- Outer Shield / Mask Silhouette -->
    <path
      d="M50 5C25 5 10 25 10 52C10 74 35 92 50 96C65 92 90 74 90 52C90 25 75 5 50 5Z"
      fill="#E11D48"
      stroke="#000000"
      stroke-width="4"
    />
    <!-- Web Pattern on Mask -->
    <path d="M50 5V96" stroke="#000000" stroke-width="2.5" />
    <path d="M10 52H90" stroke="#000000" stroke-width="2.5" />
    <path d="M22 25L78 78" stroke="#000000" stroke-width="2" />
    <path d="M78 25L22 78" stroke="#000000" stroke-width="2" />
    <!-- Web Ring 1 -->
    <path
      d="M50 25C38 25 30 36 30 52C30 68 38 78 50 78C62 78 70 68 70 52C70 36 62 25 50 25Z"
      fill="none"
      stroke="#000000"
      stroke-width="2"
    />
    <!-- Web Ring 2 -->
    <path
      d="M50 15C32 15 20 30 20 52C20 74 32 87 50 87C68 87 80 74 80 52C80 30 68 15 50 15Z"
      fill="none"
      stroke="#000000"
      stroke-width="2"
    />
    <!-- Left Iconic Spider Eye -->
    <path
      d="M20 44C24 40 38 42 45 54C43 56 32 63 22 56C19 53 18 47 20 44Z"
      fill="#FFFFFF"
      stroke="#000000"
      stroke-width="3.5"
    />
    <!-- Right Iconic Spider Eye -->
    <path
      d="M80 44C76 40 62 42 55 54C57 56 68 63 78 56C81 53 82 47 80 44Z"
      fill="#FFFFFF"
      stroke="#000000"
      stroke-width="3.5"
    />
    <!-- Eye Inner Highlights -->
    <path d="M25 47C28 45 35 46 39 52" stroke="#38BDF8" stroke-width="1.5" stroke-linecap="round" />
    <path d="M75 47C72 45 65 46 61 52" stroke="#38BDF8" stroke-width="1.5" stroke-linecap="round" />
  </svg>

  <!-- 2. SPIDER WEB CORNER DECORATION -->
  <svg
    v-else-if="type === 'web-corner'"
    :width="size || 60"
    :height="size || 60"
    viewBox="0 0 100 100"
    fill="none"
    xmlns="http://www.w3.org/2000/svg"
    class="pointer-events-none opacity-40 hover:opacity-80 transition-opacity"
    :class="className"
  >
    <!-- Web Radial Strands -->
    <path d="M0 0L100 0" stroke="#38BDF8" stroke-width="1.5" />
    <path d="M0 0L0 100" stroke="#38BDF8" stroke-width="1.5" />
    <path d="M0 0L92 38" stroke="#38BDF8" stroke-width="1.2" />
    <path d="M0 0L70 70" stroke="#38BDF8" stroke-width="1.5" />
    <path d="M0 0L38 92" stroke="#38BDF8" stroke-width="1.2" />
    <!-- Web Arc Strands (Sagging curved concentric threads) -->
    <path d="M25 0Q22 22 0 25" stroke="#38BDF8" stroke-width="1.2" fill="none" />
    <path d="M50 0Q44 44 0 50" stroke="#38BDF8" stroke-width="1.2" fill="none" />
    <path d="M75 0Q66 66 0 75" stroke="#38BDF8" stroke-width="1.2" fill="none" />
    <path d="M100 0Q88 88 0 100" stroke="#38BDF8" stroke-width="1.2" fill="none" />
  </svg>

  <!-- 3. HANGING CHIBI SPIDER-MAN (UPSIDE DOWN ON WEB) -->
  <div
    v-else-if="type === 'hanging-chibi'"
    class="relative inline-flex flex-col items-center animate-web-swing pointer-events-auto cursor-pointer select-none"
    :class="className"
    title="Halo! Aku Chibi Spidey yang menjaga CCTV Bandung!"
  >
    <!-- Web Thread Line -->
    <div class="w-[2px] h-10 bg-gradient-to-b from-white/90 via-sky-300 to-white shadow-[0_0_4px_#38bdf8]" />

    <!-- Cute Upside-Down Chibi Spider-Man SVG -->
    <svg
      :width="size || 48"
      :height="size || 56"
      viewBox="0 0 80 94"
      fill="none"
      xmlns="http://www.w3.org/2000/svg"
      class="filter drop-shadow-[0_4px_6px_rgba(0,0,0,0.7)] hover:scale-110 transition-transform"
    >
      <!-- Feet holding the web thread at top -->
      <ellipse cx="34" cy="6" rx="6" ry="4" fill="#0284C7" stroke="#000000" stroke-width="2" />
      <ellipse cx="46" cy="6" rx="6" ry="4" fill="#0284C7" stroke="#000000" stroke-width="2" />

      <!-- Cute Chibi Legs upside down -->
      <path d="M34 8L36 24" stroke="#0284C7" stroke-width="7" stroke-linecap="round" />
      <path d="M46 8L44 24" stroke="#0284C7" stroke-width="7" stroke-linecap="round" />

      <!-- Red Chibi Boots/Feet accents -->
      <path d="M34 6L33 12" stroke="#E11D48" stroke-width="4" stroke-linecap="round" />
      <path d="M46 6L47 12" stroke="#E11D48" stroke-width="4" stroke-linecap="round" />

      <!-- Chibi Torso (Red & Blue with Spider Emblem) -->
      <rect x="28" y="22" width="24" height="20" rx="8" fill="#E11D48" stroke="#000000" stroke-width="2.5" />
      <!-- Blue Flanks -->
      <path d="M28 26C28 32 30 38 33 42H28V26Z" fill="#0284C7" />
      <path d="M52 26C52 32 50 38 47 42H52V26Z" fill="#0284C7" />
      <!-- Chest Tiny Spider -->
      <ellipse cx="40" cy="32" rx="2.5" ry="3.5" fill="#000000" />
      <path d="M36 29L40 32L44 29M35 34L40 33L45 34" stroke="#000000" stroke-width="1.2" />

      <!-- Cute Bent Arms -->
      <path d="M28 26L20 34L26 40" stroke="#E11D48" stroke-width="5" stroke-linecap="round" stroke-linejoin="round" />
      <path d="M52 26L60 34L54 40" stroke="#E11D48" stroke-width="5" stroke-linecap="round" stroke-linejoin="round" />

      <!-- Big Cute Round Chibi Head (Upside down, so chin up or normal upside down view) -->
      <circle cx="40" cy="64" r="26" fill="#E11D48" stroke="#000000" stroke-width="3" />

      <!-- Web pattern on head -->
      <path d="M40 38V90" stroke="#000000" stroke-width="1.8" />
      <path d="M14 64H66" stroke="#000000" stroke-width="1.8" />
      <path d="M22 46L58 82" stroke="#000000" stroke-width="1.5" />
      <path d="M58 46L22 82" stroke="#000000" stroke-width="1.5" />
      <!-- Web rings on mask -->
      <circle cx="40" cy="64" r="12" fill="none" stroke="#000000" stroke-width="1.5" />
      <circle cx="40" cy="64" r="20" fill="none" stroke="#000000" stroke-width="1.5" />

      <!-- Big Kawaii / Comic Eyes (Upside Down orientation) -->
      <!-- Left Eye -->
      <path
        d="M24 68C26 60 33 58 37 68C36 75 28 77 24 68Z"
        fill="#FFFFFF"
        stroke="#000000"
        stroke-width="2.5"
      />
      <circle cx="31" cy="67" r="2" fill="#38BDF8" />

      <!-- Right Eye -->
      <path
        d="M56 68C54 60 47 58 43 68C44 75 52 77 56 68Z"
        fill="#FFFFFF"
        stroke="#000000"
        stroke-width="2.5"
      />
      <circle cx="49" cy="67" r="2" fill="#38BDF8" />
    </svg>
  </div>

  <!-- 4. PEEKING CHIBI SPIDER-MAN (PEEKS OVER EDGES) -->
  <div
    v-else-if="type === 'peeking-chibi'"
    class="inline-flex flex-col items-center animate-spidey-peek select-none pointer-events-auto cursor-pointer"
    :class="className"
  >
    <svg
      :width="size || 48"
      :height="size || 38"
      viewBox="0 0 80 60"
      fill="none"
      xmlns="http://www.w3.org/2000/svg"
      class="filter drop-shadow-[0_2px_4px_rgba(0,0,0,0.6)]"
    >
      <!-- Big Head Peeking from bottom -->
      <path
        d="M14 60C14 30 26 10 40 10C54 10 66 30 66 60Z"
        fill="#E11D48"
        stroke="#000000"
        stroke-width="3"
      />
      <!-- Web grid lines on head -->
      <path d="M40 10V60" stroke="#000000" stroke-width="2" />
      <path d="M20 28L60 28" stroke="#000000" stroke-width="1.5" />
      <path d="M16 44L64 44" stroke="#000000" stroke-width="1.5" />
      <path d="M24 18L56 50" stroke="#000000" stroke-width="1.5" />
      <path d="M56 18L24 50" stroke="#000000" stroke-width="1.5" />

      <!-- Big Expressive Peeking Eyes -->
      <path
        d="M23 34C26 26 34 26 38 37C35 44 26 44 23 34Z"
        fill="#FFFFFF"
        stroke="#000000"
        stroke-width="2.5"
      />
      <circle cx="31" cy="35" r="2" fill="#38BDF8" />

      <path
        d="M57 34C54 26 46 26 42 37C45 44 54 44 57 34Z"
        fill="#FFFFFF"
        stroke="#000000"
        stroke-width="2.5"
      />
      <circle cx="49" cy="35" r="2" fill="#38BDF8" />

      <!-- Little Chibi Paws / Hands gripping the edge -->
      <ellipse cx="16" cy="56" rx="7" ry="5" fill="#E11D48" stroke="#000000" stroke-width="2" />
      <ellipse cx="64" cy="56" rx="7" ry="5" fill="#E11D48" stroke="#000000" stroke-width="2" />
    </svg>
  </div>
</template>

