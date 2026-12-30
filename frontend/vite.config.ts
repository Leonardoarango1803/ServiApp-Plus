import react from '@vitejs/plugin-react'
import { defineConfig } from 'vitest/config'

// La web y la API salen por la misma dirección: el backend no acepta llamadas desde otra.
const proxy = { '/api': { target: process.env.API ?? 'http://localhost:8080' } }

export default defineConfig({
  plugins: [react()],
  server: { port: 5173, strictPort: true, proxy },
  preview: { port: 4173, strictPort: true, proxy },
  test: { include: ['src/**/*.test.ts'] },
})
