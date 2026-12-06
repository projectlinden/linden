import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';
import { DEV_SERVER_CSP, STRICT_CSP } from './build/csp.ts';
import { lockGuard } from './build/lock-setting.ts';

export default defineConfig({
  plugins: [react(), lockGuard()],
  server: {
    host: 'localhost',
    port: 5173,
    strictPort: true,
    headers: { 'Content-Security-Policy': DEV_SERVER_CSP },
    proxy: {
      // Same origin for the browser: /api goes to the Spring Boot app – no CORS needed.
      '/api': 'http://localhost:8080',
    },
  },
  preview: {
    host: 'localhost',
    port: 4173,
    strictPort: true,
    headers: { 'Content-Security-Policy': STRICT_CSP },
  },
});
