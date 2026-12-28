/** The build settings the app reads – Vite writes them into the code at build time (web app item 5). */
interface ImportMetaEnv {
  /** "fake" on the development server and in the local test build; missing in a production build. */
  readonly VITE_LOCK?: 'fake';
  /** Keycloak's realm address – checked at build time (build/oidc-issuer.ts); missing in a production build for now. */
  readonly VITE_OIDC_ISSUER?: string;
  /** `off` hides TanStack Query's devtools on the development server – anything else, or missing, shows them. */
  readonly VITE_QUERY_DEVTOOLS?: string;
}
