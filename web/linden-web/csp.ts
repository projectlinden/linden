/**
 * Content Security Policy (SEC-007 point 3, ADR-0011).
 * The browser loads and runs only what is listed here – everything else is blocked.
 */

const common = [
    "default-src 'self'",
    "img-src 'self'",
    "font-src 'self'",
    "object-src 'none'",
    "base-uri 'none'",
    "frame-ancestors 'none'",
    "form-action 'self'",
];

/** For the finished app: only our own files, no inline code, network calls only to our own origin. */
export const STRICT_CSP = [
    ...common,
    "script-src 'self'",
    "style-src 'self'",
    "connect-src 'self'",
].join('; ');

/**
 * Only for Vite's development server – never shipped.
 * Fast refresh needs an inline script, Vite injects CSS as inline styles,
 * and live reload talks over a WebSocket.
 */
export const DEV_SERVER_CSP = [
    ...common,
    "script-src 'self' 'unsafe-inline'",
    "style-src 'self' 'unsafe-inline'",
    "connect-src 'self' ws://localhost:5173",
].join('; ');
