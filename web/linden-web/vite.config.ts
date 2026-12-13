import { fileURLToPath } from 'node:url';
import { defineConfig, loadEnv } from 'vite';
import react from '@vitejs/plugin-react';
import { devServerCsp, strictCsp } from './build/csp.ts';
import { lockGuard } from './build/lock-setting.ts';
import { checkIssuerSetting } from './build/oidc-issuer.ts';

export default defineConfig(({ mode }) => {
  // The VITE_ settings for this mode – from the .env files and the shell.
  const env = loadEnv(mode, import.meta.dirname, 'VITE_');
  const issuer = checkIssuerSetting(mode, env.VITE_OIDC_ISSUER);
  // Local HTTPS (A2): the name Caddy forwards to Vite, e.g. dev.<domain> – only from .env.development.local
  const devServerName = loadEnv(mode, import.meta.dirname, 'DEV_SERVER_').DEV_SERVER_NAME;

  return {
    plugins: [react(), lockGuard()],
    // @/… = src/… – used by the tests in test/, which mirror src/ (decided 2026-12-13)
    resolve: { alias: { '@': fileURLToPath(new URL('./src', import.meta.url)) } },
    server: {
      host: 'localhost',
      port: 5173,
      strictPort: true,
      // Only localhost and this one name – never `true` (that would switch Vite's protection off)
      allowedHosts: devServerName === undefined ? [] : [devServerName],
      headers: { 'Content-Security-Policy': devServerCsp(issuer) },
      proxy: {
        // Same origin for the browser: /api goes to the Spring Boot app – no CORS needed.
        '/api': 'http://localhost:8080',
      },
    },
    preview: {
      host: 'localhost',
      port: 4173,
      strictPort: true,
      headers: { 'Content-Security-Policy': strictCsp(issuer) },
    },
  };
});
