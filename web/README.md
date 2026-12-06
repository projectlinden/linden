# Web app

The web app and its encryption package, as an npm workspace – the npm version of a Maven parent with modules.
Decisions: ADR-0011 (in the project's planning docs). First-time setup: [`docs/local-setup.md`](../docs/local-setup.md).

| Package         | What it is                                                                                                                                            |
|-----------------|-------------------------------------------------------------------------------------------------------------------------------------------------------|
| `linden-crypto` | The app's encryption interface and its adapters – the **only** code that may touch the MLS library (ADR-0001). Runs on the phone, never on the server |
| `linden-web`    | The React app (PWA). Encrypts only through `linden-crypto`                                                                                            |

## Requirements

- **Node 26** (the version in `.nvmrc`). With nvm: `cd web && nvm use`.
- npm comes with Node.
- **`EBADENGINE` … `Actual: node v22…`** means this terminal is on another Node version – run `nvm use` in `web/`
  (or once: `nvm alias default 26`).

## Everyday commands

Run them in `web/`.

| Command                                        | What it does                                                                                                                                    |
|------------------------------------------------|-------------------------------------------------------------------------------------------------------------------------------------------------|
| `npm ci`                                       | Installs exactly what `package-lock.json` says – use this after a `git pull`. Runs no install scripts (see Rules)                               |
| `npm install -D <tool>`                        | Adds a shared tool for both packages (in this folder)                                                                                           |
| `npm install <library> --workspace linden-web` | Adds a library to one package only                                                                                                              |
| `npm run dev`                                  | Starts the app on http://localhost:5173 – `/api` goes to the backend on 8080 (start it first)                                                   |
| `npm run typecheck`                            | Checks the types in both packages (TypeScript, strict) – no output means no errors                                                              |
| `npm test`                                     | Runs the tests (Vitest) in both packages – once, then exits                                                                                     |
| `npm run lint` | ESLint and stylelint over both packages – strict TypeScript rules, React's hook rules, no `dangerouslySetInnerHTML`, `eval` or `console.log`, and no raw colour outside `tokens.css` |
| `npm run format` / `npm run format:check`      | Prettier – formats the code / only checks it (CI uses check)                                                                                    |
| `npm run build`, then `npm run preview`        | Builds the production app and serves it on http://localhost:4173 **under the strict CSP** – until the swap it has **no lock** and shows *"This build has no encryption yet"*                                     |
| `npm run build:fake-lock`, then `npm run preview:fake-lock` | The same, **with the fake lock** (into `linden-web/dist-fake-lock/`) – for the phone and for checking the strict CSP |
| `npm run check:no-fake-lock` | After both builds: the production build has no fake lock, and the fake-lock build has it (the control) – CI runs it too |
| `npm audit signatures`                         | Checks the registry's signatures on every installed package (CI runs it right after every install)                                              |

## Files and why

| File                                   | What it is for                                                                                                                                                                                                                                                                               |
|----------------------------------------|----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| `package.json`                         | The parent: lists the two packages (`workspaces`, `linden-crypto` first – the app depends on it), the shared tools, and scripts that hand the work to the packages. `"private": true` – never published. `"engines"` – Node 26 only                                                          |
| `package-lock.json`                    | The exact version of every package, including the dependencies of dependencies. **Committed.** CI installs from it with `npm ci`                                                                                                                                                             |
| `.nvmrc`                               | The Node version (`26`) – read by nvm (`nvm use`) and by CI                                                                                                                                                                                                                                  |
| `.npmrc`                               | npm settings for this folder: `engine-strict=true` (npm **stops** on the wrong Node version), `save-exact=true` (`package.json` records `8.1.3`, not `^8.1.3`) and `ignore-scripts=true` (no package runs code while it's installed – SEC-009)                                               |
| `tsconfig.base.json`                   | The TypeScript rules both packages share: `strict` (null safety), `noUncheckedIndexedAccess` (`bytes[0]` may be missing), and settings that make TypeScript check exactly what Vite can compile. TypeScript only **checks** (`noEmit`) – Vite builds                                         |
| `eslint.config.js`                     | One ESLint config for both packages – see Rules for what it forbids                                                                                                                                                                                                                          |
| `.stylelintrc.json` / `.stylelintignore` | stylelint: real CSS mistakes (`stylelint-config-recommended`) and **no raw colour** – no hex codes, colour names or colour functions – anywhere but `src/styles/tokens.css` |
| `.prettierrc.json` / `.prettierignore` | Prettier's style (single quotes, 120 wide) – Markdown is left to the editor                                                                                                                                                                                                                  |
| `linden-crypto/package.json` | The crypto package: two entries – `linden-crypto` (the interface, `src/index.ts`) and `linden-crypto/fake-lock` (the fake lock, on its own so a production build can be proven not to contain it). `test` runs its Vitest tests |
| `linden-crypto/tsconfig.json`          | Extends the shared rules; checks only `src/`                                                                                                                                                                                                                                                 |
| `linden-crypto/src/circle-lock.ts` | `CircleLock` – the one interface the app seals and opens through (`seal` / `open` bytes, `isReal`), the payload's format byte (`PayloadFormat`, written and checked only by a lock) and the two errors, which never carry the bytes |
| `linden-crypto/src/fake-lock.ts` | The fake lock: format byte `0`, the bytes left readable on purpose; carries the marker `FAKE-LOCK-DO-NOT-SHIP` that CI searches for. **Local builds only – removed at the swap** |
| `linden-crypto/src/fake-lock.test.ts` | Only what the app relies on: round trip, another format refused, no bytes in the error |
| `linden-web/package.json`              | The app: React, Vite (only here – the crypto package needs no bundler), and `linden-crypto`, linked from the workspace. `build` type-checks first, then builds                                                                                                                               |
| `linden-web/tsconfig.json`             | Only points to the two below (`references`) – so editors (WebStorm, VS Code) check every file with the right one. Without it, the files outside `src/` got default settings and showed TS5097 for `.ts` endings                                                                              |
| `linden-web/tsconfig.app.json`         | The browser code (`src/`): JSX (React) and Vite's types – **no Node types**, so `process` or `Buffer` in browser code is a type error                                                                                                                                                        |
| `linden-web/tsconfig.node.json`        | The files that run in Node – `vite.config.ts` and everything in `build/`: Node's types, and `.ts` endings in imports (Node's own loader needs them)                                                                                                                                          |
| `linden-web/vite.config.ts`            | The development server: only on `localhost:5173` (`strictPort` – Keycloak needs a fixed address), the proxy that sends `/api` to the backend on `8080` (one origin, no CORS), and the CSP headers for dev and preview                                                                        |
| `linden-web/build/csp.ts`              | The two Content Security Policies: `STRICT_CSP` for the finished app (`vite preview`, later the server) and `DEV_SERVER_CSP` – looser, for fast refresh – used only by the dev server, never shipped                                                                                         |
| `linden-web/build/lock-setting.ts` | `lockGuard` – a Vite plugin that stops any build or dev server where `VITE_LOCK` doesn't fit the mode: `fake` only in `development` and `fake-lock`; the `fake-lock` mode always needs it; any other value is a typo |
| `linden-web/build/lock-setting.test.ts` | The allowed and refused combinations, and that `vite.config.ts` really runs the guard |
| `linden-web/build/check-no-fake-lock.sh` | The CI step "No fake lock in production builds" (`npm run check:no-fake-lock`): the marker must be absent from `dist/` and present in `dist-fake-lock/`; a missing folder is an error, never a pass |
| `linden-web/.env.development` / `.env.fake-lock` | `VITE_LOCK=fake` for the dev server and the local test build – **committed** (by exact path in `.gitignore`), because a `VITE_` value is never a secret: it ends up readable in the app |
| `linden-web/build/csp.test.ts`         | Guards the strict policy: no inline code, eval, WebSockets, wildcards or whole schemes; framing and plug-ins forbidden; preview → strict, dev server → loose. Goes red on purpose when the MLS library needs `'wasm-unsafe-eval'` (Phase 3) – change it deliberately, with a security review |
| `linden-web/src/styles/tokens.css` | The design tokens – colours (light and dark – by the phone's setting, or the person's own choice in the app: `<html data-theme="light|dark">`, UX-015), text styles, spacing, radii, sizes – **copied from design system v1** (UX-009). The design system is the source: change a value there first, then here. Components use only these variables (see Rules) |
| `linden-web/src/styles/base.css` | Loads the font and the tokens, and gives the page its background, text colour, body text, focus ring and reduced motion – only tokens, no raw values |
| `linden-web/src/App.module.css` | The skeleton screen's styles – a CSS Module: class names are made unique per file |
| `linden-web/index.html` | The one HTML page; React renders into `#root`. No inline scripts (the CSP forbids them). `viewport-fit=cover` lets the page reach into the notch – the top of a screen must then pad itself with `env(safe-area-inset-top)` (the test banner does). The `<title>` stays empty until the product name is decided (UX-004) |
| `linden-web/src/main.tsx` | Starts the app: loads the lock, then renders the test banner and the app inside `LockContext` – or the stop screen when the build has no lock; fails loudly if `#root` is missing |
| `linden-web/src/vite-env.d.ts` | The types of the build settings the app reads (`import.meta.env.VITE_LOCK`) |
| `linden-web/src/lock/lock.ts` | `loadLock()` – **the one place that chooses the lock**: the fake lock (a dynamic import, so a production build leaves it out completely) when the build says `VITE_LOCK=fake`, otherwise `NoLockError` |
| `linden-web/src/lock/lock.test.ts` | The lock choice: `fake` loads the fake lock; no or another value refuses to start |
| `linden-web/src/lock/lock-context.ts` | `LockContext` and `useLock()` – how every screen gets the lock |
| `linden-web/src/lock/NoLock.tsx` | The stop screen of a build without a lock – *"This build has no encryption yet"* (working text, UX-010) |
| `linden-web/src/components/TestBanner/` | The test banner (UX-007): a slim red line, first in the app, while the lock isn't real – *"Test version – share nothing private"*. Sticky at the top; publishes its height as `--test-banner-height`. **Removed at the swap** |

## Rules

- **`.npmrc` never holds a secret.** npm can keep registry login tokens there – this file is committed. We use only the
  public registry, without a login.
- **Install scripts stay off** (`ignore-scripts=true`, checked by Project rules). A package that truly needs its script
  gets one explicit, reviewed `npm rebuild <package>` – never switch them back on.
- **No `pre…` / `post…` hooks** (`pretest`, `prebuild`): with install scripts off, npm skips them silently – write
  every step as its own script.
- **Never `npm install` without committing the lockfile change** in the same commit.
- **Never commit `node_modules/` or `dist/`** – both are in the root `.gitignore`; `npm ci` rebuilds the first,
  `npm run build` the second.
- **Fonts are self-hosted** – Figtree comes from the npm package `@fontsource-variable/figtree` (SIL Open Font
  License), bundled into our build: no font CDN at runtime (CSP `font-src 'self'`, VISION § 6).
- **Only design tokens for colours, sizes and radii** – `var(--action)`, never `#36617a`; values live in
  `src/styles/tokens.css`, copied from design system v1 (UX-009).
- **No `dangerouslySetInnerHTML`, no `eval`, no `console.log`** – ESLint stops them (ADR-0011, SEC-007).
- **The fake lock never reaches a production build.** Only `src/lock/lock.ts` imports `linden-crypto/fake-lock`; the
  lock guard stops a wrong build, and CI checks every production build for the marker. Never loosen either.
- **`src/` is what ships to the phone, `build/` runs only while building** (in Node, with `tsconfig.node.json`).
  `src/` is grouped by feature (`lock/`, `styles/`, later `routes/`, `components/`).
- **Sheets and dialogs start below the test banner** – `top: var(--test-banner-height, 0px)` – so the banner is never
  covered (UX-007). Not a native top-layer dialog for anything that must stay under it.
- **Tests sit next to their file, and only where they protect a rule or a promise** – logic only, no screen tests
  (ADR-0011).
- **TypeScript stays on 6** until typescript-eslint supports TypeScript 7 – Dependabot holds the major update back
  (`.github/dependabot.yml`); remove that `ignore` when it's time.
