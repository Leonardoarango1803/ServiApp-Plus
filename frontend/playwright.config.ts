import { defineConfig } from '@playwright/test'

const API = 'http://localhost:18080'

export default defineConfig({
  testDir: 'e2e',
  globalSetup: './e2e/preparar.ts',
  timeout: 30_000,
  workers: 2,
  fullyParallel: true,
  reporter: 'line',
  use: { baseURL: 'http://localhost:4173', locale: 'es-PE', timezoneId: 'America/Lima', trace: 'off' },
  projects: [
    { name: 'escritorio', use: { viewport: { width: 1280, height: 800 } } },
    { name: 'celular', use: { viewport: { width: 360, height: 740 }, isMobile: true, hasTouch: true } },
  ],
  webServer: [
    { command: './e2e/backend.sh', url: `${API}/v3/api-docs`, timeout: 120_000, reuseExistingServer: true,
      gracefulShutdown: { signal: 'SIGTERM', timeout: 15_000 } },
    { command: 'npx vite build --logLevel warn && npx vite preview', url: 'http://localhost:4173',
      env: { API }, reuseExistingServer: true },
  ],
})
