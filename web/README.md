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
| `npm run dev`                                  | Starts the app on http://localhost:5173 – `/api` goes to the backend on 8080, *Log in* to Keycloak on 8180 (start both first)                  |
| `npm run typecheck`                            | Checks the types in both packages (TypeScript, strict) – no output means no errors                                                              |
| `npm test`                                     | Runs the tests (Vitest) in both packages – once, then exits                                                                                     |
| `npm run lint` | ESLint and stylelint over both packages – strict TypeScript rules, React's hook rules, no `dangerouslySetInnerHTML`, `eval` or `console.log`, and no raw colour outside `tokens.css` |
| `npm run format` / `npm run format:check`      | Prettier – formats the code / only checks it (CI uses check)                                                                                    |
| `npm run build`, then `npm run preview`        | Builds the production app and serves it on http://localhost:4173 **under the strict CSP** – until the swap it has **no lock** and shows *"This build has no encryption yet"*                                     |
| `npm run build:fake-lock`, then `npm run preview:fake-lock` | The same, **with the fake lock** (into `linden-web/dist-fake-lock/`) – for checking the strict CSP; it logs in too |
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
| `linden-crypto/test/fake-lock.test.ts` | Only what the app relies on: round trip, another format refused, no bytes in the error |
| `linden-web/package.json`              | The app: React, React Router (data mode), `oidc-client-ts` (the login), TanStack Query (the API's answers, in memory only), Vite (only here – the crypto package needs no bundler), and `linden-crypto`, linked from the workspace. `build` type-checks first, then builds                                                                                                                               |
| `linden-web/tsconfig.json`             | Only points to the two below (`references`) – so editors (WebStorm, VS Code) check every file with the right one. Without it, the files outside `src/` got default settings and showed TS5097 for `.ts` endings                                                                              |
| `linden-web/tsconfig.app.json`         | The browser code (`src/`): JSX (React) and Vite's types – **no Node types**, so `process` or `Buffer` in browser code is a type error                                                                                                                                                        |
| `linden-web/tsconfig.node.json`        | The files that run in Node – `vite.config.ts` and everything in `build/`: Node's types, and `.ts` endings in imports (Node's own loader needs them)                                                                                                                                          |
| `linden-web/vite.config.ts`            | A function of the build mode: checks Keycloak's address (`VITE_OIDC_ISSUER`) once and builds both CSPs from it. The development server: only on `localhost:5173` (`strictPort` – Keycloak needs a fixed address), plus **one** extra name for local HTTPS (`allowedHosts` from `DEV_SERVER_NAME`), the proxy that sends `/api` to the backend on `8080` (one origin, no CORS), and the CSP headers for dev and preview |
| `linden-web/build/csp.ts`              | The two Content Security Policies: `strictCsp(issuer)` for the finished app (`vite preview`, later the server) and `devServerCsp(issuer)` – looser, for fast refresh – used only by the dev server, never shipped. Both allow network calls only to our own origin and Keycloak's (`connect-src`) |
| `linden-web/build/oidc-issuer.ts` | `checkIssuerSetting` – checks Keycloak's address when Vite starts: `https://`, or `http://` only for `localhost` (never `127.0.0.1`); the path `/realms/<name>`; no user, password, query or fragment. Missing only in the modes `production` and `test` (for now – `docs/security.md` § 12) |
| `linden-web/test/build/oidc-issuer.test.ts` | The accepted and refused addresses |
| `linden-web/build/lock-setting.ts` | `lockGuard` – a Vite plugin that stops any build or dev server where `VITE_LOCK` doesn't fit the mode: `fake` only in `development` and `fake-lock`; the `fake-lock` mode always needs it; any other value is a typo |
| `linden-web/test/build/lock-setting.test.ts` | The allowed and refused combinations, and that `vite.config.ts` really runs the guard |
| `linden-web/build/check-no-fake-lock.sh` | The CI step "No fake lock in production builds" (`npm run check:no-fake-lock`): the marker must be absent from `dist/` and present in `dist-fake-lock/`; a missing folder is an error, never a pass |
| `linden-web/.env.development` / `.env.fake-lock` | `VITE_LOCK=fake` and Keycloak's local address (`VITE_OIDC_ISSUER`) for the dev server and the local test build – **committed** (by exact path in `.gitignore`), because a `VITE_` value is never a secret: it ends up readable in the app |
| `linden-web/.env.development.local` | **Not committed** (`.env.*` is ignored) – the switch for local HTTPS on a phone: Keycloak's HTTPS address and `DEV_SERVER_NAME`. Values here win over `.env.development` ([local-setup.md](../docs/local-setup.md#local-https--testing-on-a-phone)) |
| `linden-web/test/build/csp.test.ts`         | Guards the strict policy: no inline code, eval, WebSockets, wildcards or whole schemes; framing and plug-ins forbidden; network calls only to our origin and Keycloak's; preview → strict, dev server → loose. Goes red on purpose when the MLS library needs `'wasm-unsafe-eval'` (Phase 3) – change it deliberately, with a security review |
| `linden-web/src/styles/tokens.css` | The design tokens – colours (light and dark – by the phone's setting, or the person's own choice in the app: `<html data-theme="light|dark">`, UX-015), text styles, spacing, radii, sizes – **copied from design system v1** (UX-009). The design system is the source: change a value there first, then here. Components use only these variables (see Rules) |
| `linden-web/src/styles/base.css` | Loads the font and the tokens, and gives the page its background, text colour, body text, focus ring and reduced motion – only tokens, no raw values |
| `linden-web/src/pages/Home/Home.tsx` | *Stuen* – home after logging in (`/stuen`): its header (`ScreenHeader` with the Klön icon, hygge as *soon*, *You*) and what is true about your circles – a failure line, the empty state with *Create your first kreds*, or a calm line until the posts come. For now also a quiet *Log out* (it moves to *You*) |
| `linden-web/src/pages/Home/Home.module.css` | *Stuen*'s own styles – a CSS Module: class names are made unique per file. Every page, `ui/` building block and screen has its own module – never one borrowed from another page |
| `linden-web/index.html` | The one HTML page; React renders into `#root`. No inline scripts (the CSP forbids them). `viewport-fit=cover` lets the page reach into the notch – the top of a screen must then pad itself with `env(safe-area-inset-top)` (the test banner does). The `<title>` is the product name **Klön** (UX-004), with the favicon and the iPhone home screen icon from `public/`. `<meta name="color-scheme" content="light dark">` keeps the empty moment before the styles arrive dark on a dark phone (every login leaves the app and comes back) |
| `linden-web/src/main.tsx` | Starts the app – read it top to bottom: find `#root` (fails loudly if missing), load the lock, create the services, render the test banner and the router inside `AppProviders` – or the stop screen when the build has no lock |
| `linden-web/src/app/create-app-services.ts` | `createAppServices()` – the long-lived parts, created once per tab outside React: the login session (started, renewed when the browser is back online), the API client (15 s timeout) and the query client – **emptied as soon as the login ends** |
| `linden-web/src/app/AppProviders.tsx` | Hands the lock, the login, the query cache and the API client to every screen (`LockContext`, `AuthProvider`, `QueryClientProvider`, `ApiContext`) |
| `linden-web/src/app/QueryDevtools.tsx` | TanStack Query's devtools – the cached API answers on screen (the flower button, bottom right) – **only on the development server**: loaded only when `import.meta.env.DEV` is true, so no build contains them; `VITE_QUERY_DEVTOOLS=off` in `.env.development.local` hides them (restart `npm run dev`) |
| `linden-web/src/vite-env.d.ts` | The types of the build settings the app reads (`import.meta.env.VITE_LOCK`, `VITE_OIDC_ISSUER`) |
| `linden-web/src/lock/lock.ts` | `loadLock()` – **the one place that chooses the lock**: the fake lock (a dynamic import, so a production build leaves it out completely) when the build says `VITE_LOCK=fake`, otherwise `NoLockError` |
| `linden-web/test/lock/lock.test.ts` | The lock choice: `fake` loads the fake lock; no or another value refuses to start |
| `linden-web/src/lock/lock-context.ts` | `LockContext` and `useLock()` – how every screen gets the lock |
| `linden-web/src/pages/NoLock/` (`NoLock.tsx`, `NoLock.module.css`) | The stop screen of a build without a lock – *"This build has no encryption yet"* (working text, UX-010) |
| `linden-web/src/auth/session/user-manager.ts` | The login library, set up once: client `web` (in the realm `app`), PKCE, scope `openid` only, **both** stores in `sessionStorage` (the library's own default for the login state is `localStorage`), renewal with the refresh token, no session iframe (the CSP forbids frames) |
| `linden-web/test/auth/session/user-manager.test.ts` | SEC-007 and SEC-004: nothing from the login in `localStorage`; after a logout, session storage is empty and local storage holds only the flag; scope `openid` only |
| `linden-web/src/auth/session/logout-flag.ts` | The one yes/no value in `localStorage` (`logoutUnconfirmed`) – set before every logout, cleared by the next successful login; storage that can't be read counts as set |
| `linden-web/src/auth/session/leave-with-post.ts` | The logout's POST to Keycloak – a hidden form, so the ID token never goes into an address. Browser code, no test – checked in the *Network* tab |
| `linden-web/src/auth/session/auth-session.ts` | **The login rules**, in plain TypeScript (testable without React): start; renew **once** when the token ran out, one renewal at a time; logged out **only when Keycloak says no** (a lost connection never logs out); finish the login once per page load; log out completely – the flag first, then the tab, then Keycloak by POST; `prompt=login` while the flag is set; the screens get only the email |
| `linden-web/src/auth/session/auth-types.ts` | The login's shapes: `AuthState` (what the screens may know – never a token), `LoggedInPerson` (only the email), `LoginLibrary` (the narrow part of `oidc-client-ts` we use – so a test can fake it), `AuthSession` |
| `linden-web/test/auth/session/auth-session.test.ts` | The rules with a fake library: renewal after a reload, which Keycloak answers log out, no network → still logged in, the code is redeemed once, the logout order and its POST, the flag and `prompt=login`, *Try again*, no name or token in the state |
| `linden-web/src/auth/hooks/use-start-login.ts` | `useStartLogin()` – starting the login from any screen, and whether Keycloak couldn't be reached: the one place for that rule |
| `linden-web/src/auth/components/LoginButton/` | **Log in** and, when Keycloak can't be reached, the line that says so right below it – used by the front door and *Let's try that again* |
| `linden-web/src/auth/auth-context.ts` / `AuthProvider.tsx` | `useAuth()` – how every screen gets the login state, `login()`, `logout()` and `retryLogout()`; the provider only connects the session to React (`useSyncExternalStore`) |
| `linden-web/src/api/api-client.ts` | **The one way to call our API**: only `/api/…` on the page's own origin (anything else is refused before it is sent), the token in `Authorization`, no cookies, a timeout; on a `401` one renewal and one more try – a new token refused again, or none at all, means logged out; the same token means the renewal failed for a moment, so the login is kept (SEC-007). Every failure becomes an `ApiError` |
| `linden-web/test/api/api-client.test.ts` | The token never leaves for another address, no cookies, one renewal and never a loop, and a lost connection to Keycloak never logs out |
| `linden-web/src/api/api-error.ts` | `ApiError` and its five kinds (`offline`, `timeout`, `unreachable`, `logged-out`, `problem`); `problemFrom` reads an error answer field by field against allow lists – anything else becomes `unknown`, so no text from the network reaches a screen or a log |
| `linden-web/test/api/api-error.test.ts` | Our own answer is read; a hostile body or a proxy's HTML page keeps nothing |
| `linden-web/src/api/failure-message.ts` | `failureMessage` – the sentence a screen shows for a failure (UX-002, UX-008, UX-011), always one of ours: offline, *can't be reached* (also `502` / `504` from our proxy and `503`), logged out, the *kreds* that's gone, and *something went wrong on our side* with the 8-character *Reference*; plus whether *Try again* can help. A screen with its own sentence for a code checks that code first |
| `linden-web/src/api/query-client.ts` | TanStack Query, set up once – **memory only** (no persister). UX-008's rules: reading tries again quietly only where it can help (offline, timeout, no answer, `5xx`) with pauses of 2 s, 4 s, 8 s … at most once a minute; sending never repeats by itself; a `logged-out` from any call ends the login |
| `linden-web/src/api/api-context.ts` | `ApiContext` and `useApi()` – how every screen gets the API client |
| `linden-web/src/router/router.tsx` | Every screen and its address (React Router, data mode): one error screen around everything, the front door `/`, `/auth/callback`, and `RequireLogin` around every screen that needs a login |
| `linden-web/src/router/RequireLogin.tsx` | The guard: shows its screens only when logged in, otherwise back to `/` – for the person; the API is the protection |
| `linden-web/src/router/AppLayoutRoute.tsx` | Every screen after logging in, inside `AppLayout`: fills it with the bottom bar (*Stuen*, *find* and *nyt* as *soon*, *glimt +*) and shows the screen where the `<Outlet />` is |
| `linden-web/src/features/circles/hooks/useMyCircles.ts` | `useMyCircles()` – the circles the logged-in person is in (`GET /api/v1/circles`), their names still sealed; the query key `['circles']` that *Create a kreds* refreshes |
| `linden-web/src/features/circles/circle-name.ts` | A *kreds* name inside its sealed package: `{"v":1,"name":"Family"}` (JSON as UTF-8, its own version `v`) – `circleNameToBytes` cleans and writes it, `readCircleName` reads another phone's copy as untrusted data (`null` → *"Can't be shown on this phone"*) |
| `linden-web/src/features/circles/hooks/useCreateCircle.ts` | `useCreateCircle()` – locks the name on this phone and sends `{ id, payload }`; the id comes from the screen (SEC-024: one per visit of *New kreds*); `isCircleIdTaken()` for the one quiet retry |
| `linden-web/src/features/people/initials.ts` | `initialsFrom(name)` – the avatar's letters (UX-014): first letter of the first and the last name, capitals without a locale, so every phone agrees; `null` when there are no letters |
| `linden-web/src/features/people/person-colour.ts` | `automaticColourFor(userId)` – SHA-256 of the user id, first byte modulo 8, from a fixed order (**never reorder**); `isPersonColour()` accepts only the 8 colour ids |
| `linden-web/src/features/people/profile.ts` | A profile inside its sealed package: `{"v":1,"name":…,"nickname":null,"picture":null,"colour":…}` – `profileToBytes` writes it, `readProfile` checks another phone's copy field by field (anything strange → *"Member"* on the automatic colour, never a crash) |
| `linden-web/src/features/people/hooks/useSaveMyProfile.ts` | `useSaveMyProfile()` – locks my profile for one *kreds* and saves it (`PUT …/members/me/profile`; twice is the same as once) |
| `linden-web/src/features/people/hooks/useMyAutomaticColour.ts` | `useMyAutomaticColour()` – my automatic colour, worked out on this phone from my user id |
| `linden-web/src/features/account/hooks/useMe.ts` | `useMe()` – my user id from `GET /api/v1/me`, fetched once per login |
| `linden-web/src/sealed/clean-name.ts` | Cleaning a typed name – on the phone that writes it **and** the one that reads it: NFC, invisible and direction-reversing characters removed (the zero-width joiner kept), one space, at most 40 visible characters; `visibleLength()` for the counter |
| `linden-web/src/sealed/sealed-json.ts` | Reading opened bytes as **untrusted** JSON: at most 4096 bytes, strict UTF-8, only a plain object, never throws; `ownField()` reads only the object's own fields, so the parsed JSON is never merged anywhere (`__proto__`); `sealedJsonBytes()` for writing |
| `linden-web/src/api/base64.ts` | Bytes ↔ Base64 – how sealed bytes travel inside JSON (written by hand: `Uint8Array.toBase64()` is too new for older phones) |
| `linden-web/src/pages/NewCircle/` | *New kreds* (`/circles/new`, UX-011): the question, the ideas, the grey box, **Create kreds**, *Cancel* (simply leaves); one id per visit; the first *kreds* goes on to *Your name* |
| `linden-web/src/pages/MyNameInCircle/` | *Your name* (`/circles/:circleId/my-name`) – once, after the first *kreds*: the avatar follows the typing; **Done** saves the locked profile |
| `linden-web/src/pages/FrontDoor/FrontDoor.tsx` | The front door (UX-011, the warm light of UX-016): the logo, the slogan, one grey box – the promise with the real lock, the test line with the fake lock (UX-007, asked from `useLock().isReal`) – *Log in*, the lines after a logout, the invitation hint |
| `linden-web/src/pages/LoginCallback/LoginCallback.tsx` | Where Keycloak sends the browser back: finishes the login, then on to *Stuen* – the code leaves the address bar. *Logging in…* (dots only after about a second); when it fails, *Let's try that again* with *Log in* |
| `linden-web/src/pages/RouteError/RouteError.tsx` | Shown instead of a screen that crashed (*"Something went wrong on our side"* with *Try again*, UX-002), and for unknown addresses (*There's nothing here*) – both as a `CalmPage` |
| `linden-web/public/` | Served as it is at the site's root and copied into the build: the icons (`icon-32.png` favicon, `apple-touch-icon.png`, the 192/512 and maskable sizes for the manifest, UX-004). Copied from the logo package (UX-017) – renamed, so no product name is in a file name |
| `linden-web/src/ui/AppIcon/` | The app icon (UX-017, changed 2027-01-01) – the ö on a horizon – an orange tile with a lighter band, a cream ring and two dots; colours from the `brand-*` tokens, the same in light and dark (a faint lighter edge in dark); below 48 px the small version (a thicker ring, bigger dots); `LogoMark` is shared with `AppLockup`; read as *"Klön"* unless `decorative` |
| `linden-web/src/ui/AppWordmark/` | The name *Klön* in Nunito 800 as outlines (no font to load), in `brand-wordmark` – orange on light, a lighter orange on dark; `WordmarkGlyphs` is shared with `AppLockup`; read as *"Klön"* |
| `linden-web/src/ui/Button/` | The Button from design system v1 – `main` (one per screen), `quiet`, `outlined`; `ButtonLink` is the same look for a way somewhere (it stays a link) |
| `linden-web/src/ui/InfoBox/` | The one grey box per screen – the lock icon only for a promise that is true, otherwise the "i" |
| `linden-web/src/ui/TextField/` | One line of text: its label (`labelStyle="question"` for a page's big question), a quiet counter near the end (the page counts the characters), a calm error line that is always reserved |
| `linden-web/src/ui/Chip/` | A small rounded button for a quick choice – e.g. a name idea that fills the field |
| `linden-web/src/ui/FailureLine/` | The calm line under the button that was tapped when something went wrong (UX-002): our own sentence, and the *Reference* for an error on our side |
| `linden-web/src/ui/FrontLayout/` | The frame of every screen before logging in (UX-011, UX-016): the warm light, one centred column, built from the bottom up – footer at the lower edge, the action just above it, the welcome centred in what is left. The front door and `CalmPage` share it |
| `linden-web/src/ui/CalmPage/` | A quiet screen before logging in (*Logging in…*, *Let's try that again*, *There's nothing here*): `FrontLayout` with the lockup and a few words, one way on low – no people, no grey box, no footer |
| `linden-web/src/ui/AppLayout/` | The frame of every screen after logging in: the whole height below the test banner, the screen in it, the bottom bar at the bottom (sticky while a long screen scrolls). Each screen brings its own header |
| `linden-web/src/ui/ScreenHeader/` | The top of a screen after logging in: the screen's one heading (with something before it – the Klön icon, later a back arrow) and its actions on the right |
| `linden-web/src/ui/BottomBar/` | The bar at the bottom: `BottomBarLink` for a place that exists (the current one in the action colour, `aria-current`; `emphasis` for *glimt +*) and `BottomBarSoon` for one that isn't built yet |
| `linden-web/src/ui/QuietMode/` | The hygge button in *Stuen*'s header – a candle and the word *hygge*, marked *soon* until notifications exist (it will turn all notifications off) |
| `linden-web/src/ui/YouLink/` | The round way to *You* in a header – the person's avatar once they have a name, until then an outline of a person |
| `linden-web/src/ui/SoonLabel/` | The quiet *soon* tag on something that isn't built yet – readable, never crossed out; hidden from screen readers (the control's own label says *coming soon*) |
| `linden-web/src/ui/EmptyState/` | When a screen has nothing yet (UX-008): a title, one line, the way to start – centred in the free height |
| `linden-web/src/ui/Icon/` | Every line icon the app draws, by name (`home`, `search`, `plus`, `bell`, `candle`, `person`) – in the colour around it, always decorative |
| `linden-web/src/ui/LoadingDots/` | Three softly pulsing dots – "still working" (*Logging in…*); hidden from screen readers, still for reduced motion |
| `linden-web/src/lock/components/TestBanner/` | The test banner (UX-007): a slim red line, first in the app, while the lock isn't real – *"Test version – share nothing private"*. Sticky at the top; publishes its height as `--test-banner-height`. **Removed at the swap** |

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
  **Keycloak's login theme keeps its own copy** (`linden-keycloak/…/theme/linden/login/resources/fonts/`, with
  `css/fonts.css`) – the backend build runs no npm. **When this package's version moves, copy the two `…-wght-normal.woff2`
  files there too.** (`tokens.css` needs nothing: the Maven build copies it into the theme by itself.)
- **Building blocks come from design system v1** – one folder per block in `src/ui/`, its look in a CSS module; a new screen reuses them instead of styling its own buttons or boxes.
- **The `brand-*` colours belong to the logo only** – never buttons, links or decoration (UX-017). **Klön** appears only as visible text (the tab title, a label) – never in a file, folder, component or class name.
- **Only design tokens for colours, sizes and radii** – `var(--action)`, never `#36617a`; values live in
  `src/styles/tokens.css`, copied from design system v1 (UX-009).
- **No `dangerouslySetInnerHTML`, no `eval`, no `console.log`** – ESLint stops them (ADR-0011, SEC-007).
- **Imports go one way: pages → features → ui** (`docs/code-style.md` rule 5) – ESLint stops a `ui/` file that imports a page, a feature, the router, `app/`, `auth/`, `lock/`, `api/` or `sealed/`, and a feature that imports a page or the router. A `ui/` block gets what it needs as props.
- **The fake lock never reaches a production build.** Only `src/lock/lock.ts` imports `linden-crypto/fake-lock`; the
  lock guard stops a wrong build, and CI checks every production build for the marker. Never loosen either.
- **`src/` is what ships to the phone, `build/` runs only while building** (in Node, with `tsconfig.node.json`).
  `src/` is grouped by what each part is for:
  - `pages/` – **thin**, one folder per screen a person sees (the page and its CSS) (`FrontDoor`, `Home` = *Stuen*, later `You`, `Settings`,
    `Circle` = the *kreds* screen, `Join`, `PageNotFound`); a page only puts features and building blocks together;
  - `features/` – the real work **by subject** (`circles`, `invitations`, `posts`, `people`, `account`), each with its
    components, API calls, hooks and **its own types** – no global `types/` folder (the first: `circles`, with `useMyCircles`);
  - `ui/` – the shared building blocks from design system v1 – they know nothing about the app (no login, no lock);
  - `router/` – only *which* screen: every address, the login guard and `AppLayoutRoute` (which frame and bottom bar);
  - `app/` – how the app starts: its services and the providers around every screen;
  - `api/`, `auth/`, `lock/`, `styles/` – the API client, the login, the lock, the tokens;
  - `sealed/` – what goes **inside** a sealed package, shared by every feature: reading opened bytes as untrusted JSON
    (`sealed-json.ts`) and cleaning typed names (`clean-name.ts`) – the same rules on the phone that writes and the one
    that reads.

  **Inside a subject, sorted by kind** – e.g. `auth/`: `session/` (the rules and their types, plain TypeScript, no
  React), `hooks/` (our own hooks), `components/<Name>/` (one folder per component with its CSS), and the React glue
  (`AuthProvider.tsx`, `auth-context.ts`) at the top. A top-level `src/hooks/` only for hooks several subjects share.

  Names are **English** (*Stuen* → `Home`, *kreds* → `circle`) and say exactly what a thing is or does – no doubt
  left (`startLogin`, not `handleClick`; `isLoggedIn`, not `flag`).
- **The login stays in session storage.** Both stores are set explicitly in `src/auth/session/user-manager.ts` – never
  `localStorage`, never rely on the library's defaults; never log a token or a login error (SEC-007). The only value
  in `localStorage` is the logout flag – nothing else goes there (on the development server only, the query devtools
  also keep their panel settings there – never API data).
- **Never `signoutRedirect`** – it would put the ID token into an address; the logout goes by POST (`leave-with-post.ts`).
- **Screens never read a name from the login** – only `person.email`; a name comes from the sealed profile.
- **Login rules belong in `auth-session.ts`**, with a test – the React files only connect them.
- **Every call to our API goes through `useApi()`** (with TanStack Query for reading) – never `fetch` of its own, never a
  full address. The token goes only to `/api/…` on our own origin.
- **Retry rules live in `query-client.ts`, not in screens** – reading retries quietly, sending never repeats by itself
  (UX-008). A screen that needs something else says why in a comment.
- **The API's answers stay in memory** – never a TanStack persister, never `localStorage` or `sessionStorage`.
- **Screens show only our own sentences for a failure** (`failureMessage`) – never `error.message`, never text from
  the network.
- **Every screen that needs a login goes into `RequireLogin`'s `children`** in `router.ts` – never a check of its own.
- **The dev server never gets `allowedHosts: true`** – only `localhost` and the one name from `DEV_SERVER_NAME`.
- **Sheets and dialogs start below the test banner** – `top: var(--test-banner-height, 0px)` – so the banner is never
  covered (UX-007). Not a native top-layer dialog for anything that must stay under it.
- **Tests live in `test/`, mirroring the production folders** – like Maven's `src/test` (decided 2026-12-13):
  `src/auth/session/auth-session.ts` → `test/auth/session/auth-session.test.ts`, `build/csp.ts` → `test/build/csp.test.ts`. Tests import
  production code as `@/…` (= `src/…`; the alias is in `vite.config.ts` and `tsconfig.app.json`); tests of `build/` use a
  relative path. Moving a file means moving its test too. **Tests only where security is concerned** – logic only, no
  screen tests (ADR-0011).
- **TypeScript stays on 6** until typescript-eslint supports TypeScript 7 – Dependabot holds the major update back
  (`.github/dependabot.yml`); remove that `ignore` when it's time.
