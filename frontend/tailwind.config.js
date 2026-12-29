/** @type {import('tailwindcss').Config} */
export default {
  darkMode: 'class',
  content: ['./index.html', './src/**/*.{js,ts,jsx,tsx}'],
  theme: {
    extend: {
      fontFamily: {
        sans: ['Inter', 'system-ui', '-apple-system', 'sans-serif'],
        mono: ['JetBrains Mono', 'ui-monospace', 'SFMono-Regular', 'monospace'],
      },
      colors: {
        surface: {
          DEFAULT: '#0b1120',
          card: '#0f172a',
          elevated: '#111c33',
          border: '#1e293b',
        },
        accent: {
          indigo: '#6366f1',
          cyan: '#06b6d4',
        },
      },
    },
  },
  plugins: [],
};
