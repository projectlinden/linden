/**
 * Keycloak's address – the OIDC issuer – as one setting, `VITE_OIDC_ISSUER` (web app item 6, point 1).
 * Read here at build time for the CSP, and baked into the app for the login. Checked once, before anything is built.
 */

/**
 * Modes that may build without a login address: the production build has no lock yet, so it stops before any
 * login (decided 2026-12-06, option A – required before any server); `test` is Vitest.
 */
const MODES_WITHOUT_LOGIN: readonly string[] = ['production', 'test'];

/** A realm address: `/realms/<name>`, nothing after it. */
const REALM_PATH = /^\/realms\/[A-Za-z0-9_-]+$/;

/**
 * Checks the address and returns it as a URL – or stops with a clear message.
 *
 * - `https://` anywhere; `http://` only for `localhost` – never `127.0.0.1`: the address must match Spring's
 *   `issuer-uri` exactly, or every token is refused.
 * - The path is the realm (`/realms/linden`); no user name, password, `?…` or `#…`.
 */
export function parseIssuer(value: string): URL {
  let issuer: URL;
  try {
    issuer = new URL(value);
  } catch {
    throw new Error(`VITE_OIDC_ISSUER "${value}" is not an address – e.g. http://localhost:8180/realms/linden.`);
  }
  const localHttp = issuer.protocol === 'http:' && issuer.hostname === 'localhost';
  if (issuer.protocol !== 'https:' && !localHttp) {
    throw new Error(`VITE_OIDC_ISSUER "${value}" must use https – plain http only for localhost (never 127.0.0.1).`);
  }
  if (issuer.username !== '' || issuer.password !== '' || issuer.search !== '' || issuer.hash !== '') {
    throw new Error(`VITE_OIDC_ISSUER "${value}" must not contain a user name, password, "?" or "#".`);
  }
  if (!REALM_PATH.test(issuer.pathname)) {
    throw new Error(`VITE_OIDC_ISSUER "${value}" must end with /realms/<name> – e.g. /realms/linden.`);
  }
  return issuer;
}

/** The issuer for this mode: required on the dev server and in the fake-lock build, optional in production for now. */
export function checkIssuerSetting(mode: string, value: string | undefined): URL | undefined {
  if (value === undefined || value === '') {
    if (MODES_WITHOUT_LOGIN.includes(mode)) {
      return undefined;
    }
    throw new Error(`VITE_OIDC_ISSUER is missing in mode "${mode}" – see web/linden-web/.env.development.`);
  }
  return parseIssuer(value);
}
