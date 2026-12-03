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

| Command                                        | What it does                                                                                                                              |
|------------------------------------------------|-------------------------------------------------------------------------------------------------------------------------------------------|
| `npm ci`                                       | Installs exactly what `package-lock.json` says – use this after a `git pull`                                                              |
| `npm install -D <tool>`                        | Adds a shared tool for both packages (in this folder)                                                                                     |
| `npm install <library> --workspace linden-web` | Adds a library to one package only                                                                                                        |
| `npm run dev`                                  | Starts the app on http://localhost:5173 – `/api` goes to the backend on 8080 (start it first)                                             |
| `npm run typecheck`                            | Checks the types in both packages (TypeScript, strict) – no output means no errors                                                        |
| `npm run build`, then `npm run preview`        | Builds the app and serves it on http://localhost:4173 **under the strict CSP** – the way it will be shipped                               |
| npm run lint                                   | ESLint over both packages – strict TypeScript rules, React's hook rules, and our own: no dangerouslySetInnerHTML, no eval, no console.log |
| npm run format / npm run format:check          | Prettier – formats the code / only checks it (CI uses check)                                                                              |
| `npm audit signatures`                         | Checks the registry's signatures on every installed package (CI runs it after every install)                                              |

lint and test are added here as they start working.

## Files and why

| File                                 | What it is for                                                                                                                                                                                                                                                                                  |
|--------------------------------------|-------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| `package.json`                       | The parent: lists the two packages (`workspaces`, `linden-crypto` first – the app depends on it), the shared tools, and scripts that hand the work to the packages. `"private": true` – never published. `"engines"` – Node 26 only                                                             |
| `package-lock.json`                  | The exact version of every package, including the dependencies of dependencies. **Committed.** CI installs from it with `npm ci`                                                                                                                                                                |
| `.nvmrc`                             | The Node version (`26`) – read by nvm (`nvm use`), and later by CI                                                                                                                                                                                                                              |
| `.npmrc`                             | npm settings for this folder: `engine-strict=true` (npm **stops** on the wrong Node version instead of warning) and `save-exact=true` (`package.json` records `8.1.3`, not `^8.1.3`)                                                                                                            |
| `tsconfig.base.json`                 | The TypeScript rules both packages share: `strict` (null safety), `noUncheckedIndexedAccess` (`bytes[0]` may be missing), and settings that make TypeScript check exactly what Vite can compile. TypeScript only **checks** (`noEmit`) – Vite builds. Each package's `tsconfig.json` extends it |
| `linden-web/package.json`            | The app: React, Vite (only here – the crypto package needs no bundler), and `linden-crypto`, linked from the workspace. `build` type-checks first, then builds                                                                                                                                  |
| `linden-web/tsconfig.json`           | Extends the shared rules; adds JSX (React) and Vite's types (`import.meta.env`) and `allowImportingTsExtensions` (the Vite config imports `./csp.ts` with its ending – Node's own loader needs it)                                                                                              |
| `linden-web/vite.config.ts`          | The development server: only on `localhost:5173` (`strictPort` – Keycloak needs a fixed address), and the proxy that sends `/api` to the backend on `8080`, so the browser sees one origin (no CORS)                                                                                            |
| `linden-web/index.html`              | The one HTML page; React renders into `#root`. No inline scripts (the CSP forbids them). The `<title>` stays empty until the product name is decided (UX-004)                                                                                                                                   |
| `linden-web/src/main.tsx`            | Starts React; fails loudly if `#root` is missing                                                                                                                                                                                                                                                |
| `linden-web/tsconfig.json`           | The browser code (`src/`): JSX (React) and Vite's types – **no Node types**, so `process` or `Buffer` in browser code is a type error                                                                                                                                                           |
| `linden-web/tsconfig.node.json`      | The files that run in Node – `vite.config.ts`, `csp.ts` and its test: Node's types, and `.ts` endings in imports (Node's own loader needs them)                                                                                                                                                 |
| `linden-web/csp.ts`                  | The two Content Security Policies: `STRICT_CSP` for the finished app (`vite preview`, later the server) and `DEV_SERVER_CSP` – looser, for fast refresh – used only by the dev server, never shipped                                                                                            |
| `eslint.config.js`                   | One ESLint config for both packages – see "Rules" for what it forbids                                                                                                                                                                                                                           |
| `.prettierrc.json / .prettierignore` | Prettier's style (single quotes, 120 wide) – Markdown is left to the editor                                                                                                                                                                                                                     |

## Rules

- **`.npmrc` never holds a secret.** npm can keep registry login tokens there – this file is committed. We use only the
  public registry, without a login.
- **Never `npm install` without committing the lockfile change** in the same commit.
- **TypeScript stays on 6** until typescript-eslint supports TypeScript 7 (ADR-0011 follow-up, decided 2026-12-03).
  Don't merge a Dependabot update to 7 before that.
- **Never commit `node_modules/` or `dist/`** – both are in the root `.gitignore`; `npm ci` rebuilds the first,
  `npm run build` the second.
- **No dangerouslySetInnerHTML, no eval, no console.log** – ESLint stops them (ADR-0011, SEC-007).
- **TypeScript stays on 6** until typescript-eslint supports TypeScript 7 – Dependabot holds the major update back
  (`.github/dependabot.yml`); remove that `ignore` when it's time.
