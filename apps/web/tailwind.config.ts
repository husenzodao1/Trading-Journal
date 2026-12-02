import type { Config } from 'tailwindcss';

export default {
  content: ['./src/**/*.{ts,tsx}'],
  theme: {
    extend: {
      fontFamily: { // Inter (UI) + JetBrains Mono (рақамҳо)
        sans: ['var(--font-sans)', 'system-ui', 'sans-serif'],
        mono: ['var(--font-mono)', 'ui-monospace', 'monospace'],
        display: ['"Instrument Serif"', 'Georgia', 'serif'],
      },
      colors: {
        canvas: '#0D0F13',
        surface: '#14171D',
        elevated: '#1A1E26',
        hairline: '#22262F',
        active: '#323846',
        txt: { primary: '#ECEEF2', secondary: '#7E8594', muted: '#525866' },
        emerald: { DEFAULT: '#3ECF8E', hover: '#34B87D' },
        danger: '#E05A5A',
        amber: '#D4A359',
      },
      borderRadius: { pill: '6px', ctl: '8px', card: '12px' },
      keyframes: {
        viewIn: { from: { opacity: '0', transform: 'translateY(5px)' }, to: { opacity: '1', transform: 'none' } },
        popIn: { from: { opacity: '0', transform: 'scale(0.97) translateY(3px)' }, to: { opacity: '1', transform: 'none' } },
      },
      animation: {
        view: 'viewIn 180ms cubic-bezier(0.22,1,0.36,1) both',
        pop: 'popIn 160ms cubic-bezier(0.22,1,0.36,1) both',
      },
    },
  },
  plugins: [],
} satisfies Config;
