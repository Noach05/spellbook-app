import { fileURLToPath } from 'node:url'
import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'
import { mergeRules } from './rules.mjs'

// "vite build --mode pages" makes a version without a backend, for GitHub Pages. It is public, so it only ever gets the SRD.
const packedRules = {
  name: 'packed-rules',
  generateBundle() {
    const rules = mergeRules(fileURLToPath(new URL('../rules', import.meta.url)), ['srd'])
    this.emitFile({ type: 'asset', fileName: 'rules.json', source: JSON.stringify(rules) })
  },
}

export default defineConfig(({ mode }) => ({
  base: './', // relative, because Pages serves the app from a folder
  plugins: mode === 'pages' ? [react(), packedRules] : [react()],
  build: { chunkSizeWarningLimit: 1500 }, // the rules logic is one file
  server: { proxy: { '/api': 'http://localhost:8080' } },
}))
