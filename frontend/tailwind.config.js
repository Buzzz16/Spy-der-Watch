/** @type {import('tailwindcss').Config} */
export default {
  darkMode: 'class',
  content: [
    './index.html',
    './src/**/*.{vue,js,ts,jsx,tsx}'
  ],
  theme: {
    extend: {
      colors: {
        spider: {
          obsidian: '#060913',
          navy: '#0b1120',
          panel: '#111c35',
          frame: '#155e95',
          border: '#1e293b',
          red: '#e11d48',
          crimson: '#dc2626',
          blue: '#0284c7',
          electric: '#38bdf8',
          amber: '#f59e0b',
          yellow: '#fbbf24',
          emerald: '#10b981',
          cream: '#fef3c7'
        }
      },
      fontFamily: {
        display: ['"Chakra Petch"', '"Barlow Condensed"', 'sans-serif'],
        sans: ['"Plus Jakarta Sans"', 'system-ui', 'sans-serif'],
        mono: ['"JetBrains Mono"', 'monospace']
      },
      boxShadow: {
        'comic': '4px 4px 0px #000000',
        'comic-sm': '2px 2px 0px #000000',
        'comic-lg': '6px 6px 0px #000000',
        'comic-red': '4px 4px 0px #e11d48',
        'comic-amber': '4px 4px 0px #f59e0b',
        'comic-blue': '4px 4px 0px #38bdf8'
      }
    }
  },
  plugins: []
}
