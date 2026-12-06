/** The build settings the app reads – Vite writes them into the code at build time (web app item 5). */
interface ImportMetaEnv {
  /** "fake" on the development server and in the local test build; missing in a production build. */
  readonly VITE_LOCK?: 'fake';
}
