/**
 * Content Security Policy (SEC-007 point 3, ADR-0011).
 * The browser loads and runs only what is listed here – everything else is blocked.
 * `issuer` is Keycloak's address (web app item 6): the only other place the app may talk to.
 */

const common = [
  "default-src 'self'",
  "img-src 'self'",
  "font-src 'self'",
  "object-src 'none'",
  "base-uri 'none'",
  "frame-ancestors 'none'",
];

/** `'self'`, plus only Keycloak's origin (scheme, host, port) – never a wildcard. */
function connectSources(issuer: URL | undefined, extra: string[] = []): string {
  return ['connect-src', "'self'", ...extra, ...(issuer === undefined ? [] : [issuer.origin])].join(' ');
}

/** Where a form may be sent: our own origin, and Keycloak's for the logout by POST (security chat, 2026-12-09). */
function formActions(issuer: URL | undefined): string {
  return ['form-action', "'self'", ...(issuer === undefined ? [] : [issuer.origin])].join(' ');
}

/** For the finished app: only our own files, no inline code, network calls only to our own origin and Keycloak. */
export function strictCsp(issuer: URL | undefined): string {
  return [...common, "script-src 'self'", "style-src 'self'", connectSources(issuer), formActions(issuer)].join('; ');
}

/**
 * Only for Vite's development server – never shipped.
 * Fast refresh needs an inline script, Vite injects CSS as inline styles,
 * and live reload talks over a WebSocket.
 */
export function devServerCsp(issuer: URL | undefined): string {
  return [
    ...common,
    "script-src 'self' 'unsafe-inline'",
    "style-src 'self' 'unsafe-inline'",
    connectSources(issuer, ['ws://localhost:5173']),
    formActions(issuer),
  ].join('; ');
}
