import react from '@vitejs/plugin-react'
import { defineConfig } from 'vitest/config'

export default defineConfig({
  plugins: [react()],
  server: { proxy: { '/api': 'http://127.0.0.1:8080' } },
  // A test takes up to 2 seconds, but longer when the computer is busy.
  test: { environment: 'jsdom', setupFiles: './src/test-setup.ts', testTimeout: 15_000 },
})
