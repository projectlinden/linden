# Project rules

The CI job **"Project rules"** (`.github/workflows/rules.yml`) checks the repository's rules on every pull request
and on every push to `main`. It is a **required check** in the ruleset `protect-main`: a pull request with a red
"Project rules" cannot be merged. Each rule is its own named step, so a red run shows which rule broke.

| Step                           | Rule                                                                                                                                                            | Tool                                                                                                                             |
|--------------------------------|-----------------------------------------------------------------------------------------------------------------------------------------------------------------|----------------------------------------------------------------------------------------------------------------------------------|
| **No secrets in Git**          | No password, key or token in any commit of any branch                                                                                                           | [gitleaks](https://github.com/gitleaks/gitleaks) (MIT), official image `ghcr.io/gitleaks/gitleaks`, pinned by tag **and** digest |
| **npm install scripts off**    | `web/.npmrc` keeps `ignore-scripts=true` – exactly one such line – so no npm package runs code while it's installed                                             | `grep` in the workflow                                                                                                           |
| **No content in the database** | Every database column is on the allow list as `metadata` or `encrypted`, with a reason – no readable content                                                    | `SchemaClassificationIT` (Testcontainers Postgres)                                                                               |
| **Module boundaries**          | `linden-core` knows nothing about HTTP or tokens; `linden-api` reaches the database only through core services – no repositories, JPA, JDBC or `@Transactional` | `ArchitectureTest` ([ArchUnit](https://www.archunit.org), Apache-2.0)                                                            |

More rules join this job as they become testable (Dockerfile lint, image pins, licences, known vulnerabilities).

## No content in the database

The server must never store readable content (end-to-end encryption). `SchemaClassificationIT` runs all Flyway
migrations against a throwaway Postgres, reads every column and compares them with the allow list
`linden-core/src/test/resources/schema-classification.csv`:

- a column that is not on the list → red (*"columns without a classification"*)
- a line for a column that no longer exists → red (*"columns that no longer exist"*)
- a line with an unknown level, no reason, or listed twice → red

Each line is `table,column,classification,reason`. There are two levels: `metadata` (the server can read it – the
reason says why it needs it) and `encrypted` (an opaque blob). There is no level for readable content.

The test checks names and declarations, not what a column really holds – whether a `metadata` column reveals too
much stays a question for the pull request review.

### Run it locally

```bash
./mvnw --batch-mode --projects linden-core verify \
  -Dtest=none -Dsurefire.failIfNoSpecifiedTests=false -Dit.test=SchemaClassificationIT
```

### Proven to fail

A commit that added an unclassified column turned "No content in the database" red and blocked the merge (PR #40).
Re-run this break check after changing the job.

## Module boundaries

The modules have different jobs: `linden-core` holds every rule, `linden-api` only speaks HTTP, `linden-app` wires
them together. The Maven modules already stop core from using api classes. `ArchitectureTest` (in `linden-app`, the
only module that sees all three) checks what Maven can't:

- **Core knows nothing about HTTP or login tokens** – no `org.springframework.web`, `org.springframework.http`,
  `org.springframework.security` or `jakarta.servlet`; core gets the user only as a `UUID`. One added dependency in
  `linden-core/pom.xml` would otherwise let HTTP or tokens into the rules unnoticed.
- **The API reaches the database only through services** – no repositories, no `jakarta.persistence`, Spring Data,
  Hibernate or JDBC (`org.springframework.jdbc`, `javax.sql`, `java.sql`), and no `@Transactional`. A controller that
  reads the database itself would skip the rules in the services (membership, ownership, limits).

Still allowed in the API: Spring's database-neutral exceptions (`org.springframework.dao`,
`CannotCreateTransactionException`) – `ApiExceptionHandler` turns them into `503`.

A failure lists every violation with class, member and line, and the rule's reason.

The step also checks that `ArchitectureTest` really ran (its Surefire report exists and holds at least one test):
`-Dsurefire.failIfNoSpecifiedTests=false`, needed because of `--also-make`, would otherwise let a renamed or deleted
test pass silently.

### Run it locally

```bash
./mvnw --batch-mode --projects linden-app --also-make test \
  -Dtest=ArchitectureTest -Dsurefire.failIfNoSpecifiedTests=false
```

### Proven to fail

A `@Transactional` on a controller method turned "Module boundaries" red and blocked the merge (PR #48).
Re-run this break check after changing the rules.

## No secrets in Git

gitleaks scans the **whole history** (`fetch-depth: 0`) – a secret that was added and later removed is still in Git,
and this repository is public. Output is redacted (`--redact`), so a finding never prints the secret in the CI log.

## npm install scripts off

npm normally runs every package's install scripts (`preinstall`, `install`, `postinstall`) – for every package in the
tree, including ones nobody chose directly. A hijacked package would run its code on install, before any test. So
`web/.npmrc` switches them off, for every npm command in `web/`, on every machine. The step fails unless the file has
**exactly one** `ignore-scripts` line and it says `true` – a second line further down would otherwise win.

If a package ever truly needs its script (e.g. to build a native part), it gets one explicit, reviewed
`npm rebuild <package>` – scripts are never switched back on. Today no package needs one.

### Run it locally

```bash
lines="$(grep -E '^[[:space:]]*ignore-scripts[[:space:]]*=' web/.npmrc || true)"; [ "$lines" = "ignore-scripts=true" ] && echo OK || echo RED
```

### Proven to fail

A commit that added `ignore-scripts=false` below the real line turned the step red (PR #54).

### Run it locally

The same command as in CI, from the repo root:

```bash
docker run --rm --user "$(id -u):$(id -g)" -v "$PWD:/repo:ro" \
  ghcr.io/gitleaks/gitleaks:v8.30.1 git /repo --redact --verbose --no-banner
```

It scans every branch your clone knows, including local ones – so it can report more commits than CI does.
Exit code `0` = clean, `1` = leaks found.

### When it finds something

1. **Is it a real secret?** Look at the rule, file and commit in the log (never paste the value anywhere).
2. **Real secret → rotate it first.** Create a new password or key and disable the old one – before anything else.
   Deleting the line or rewriting history does not help: the old value is already public.
3. Then remove it from the code (move it to `.env`, which is ignored) and decide whether to rewrite history.
4. **Fake value** (test data, examples): **make it look fake** – e.g. `fake-token-000…` instead of a random-looking
   string; a random-looking value next to a word like `token` or `key` trips the scanner. If the value is only on an
   unmerged branch, fold the fix into the commit that added it (`git commit --fixup=<commit>`, then
   `git rebase -i --autosquash main`) and push with `--force-with-lease` – the scan covers every commit, so a fix on
   top is not enough. Only if a realistic value is really needed: a narrow allow list in `.gitleaks.toml` – for that
   one file or rule, with a comment saying why. Never switch a rule off for the whole repository.

### Updating gitleaks

The image is pinned by digest, so Dependabot does not update it. To update:

1. `docker pull ghcr.io/gitleaks/gitleaks:<new tag>` and run the local scan with it.
2. `docker image inspect ghcr.io/gitleaks/gitleaks:<new tag> --format '{{index .RepoDigests 0}}'`
3. Put the new tag and the `sha256:…` digest into `rules.yml` and this page, in one pull request.

### Proven to fail

A throw-away branch with a fake private key turned "Project rules" red and blocked the merge
(local and CI: `leaks found: 1`, exit code 1). Re-run this break check after changing the job.

## No fake lock in production builds

Until real encryption arrives, the app seals with a **fake lock** that encrypts nothing (web app item 5,
`docs/security.md` section 7). It must never reach a real build. This rule lives in the **Web** job of `ci.yml`, not in
"Project rules": it needs the two builds, and the Web job makes them anyway – it runs whenever `web/` changes, and
always on `main`.

| Step                                                                 | What it does                                                                                                                                 |
|----------------------------------------------------------------------|----------------------------------------------------------------------------------------------------------------------------------------------|
| **Build** (`npm run build`)                                          | The production build in `web/linden-web/dist/` – `VITE_LOCK` is not set, so `src/lock/lock.ts` leaves the fake lock out                      |
| **Build the local test build** (`npm run build:fake-lock`)           | The control: the same app with the fake lock, in `dist-fake-lock/` – never published                                                         |
| **No fake lock in production builds** (`npm run check:no-fake-lock`) | `web/linden-web/build/check-no-fake-lock.sh` searches both folders for the marker `FAKE-LOCK-DO-NOT-SHIP` (`linden-crypto/src/fake-lock.ts`) |

The step is red when the marker is **in** `dist/` (it names the file), when the marker is **missing** from
`dist-fake-lock/` (the marker was renamed, so the check could no longer find the fake lock), and when either folder
is **missing or empty** – "nothing found" must mean "searched and clean", never "searched nothing".

A second guard stops a wrong build before it starts: `build/lock-setting.ts` (`lockGuard`, a Vite plugin) allows
`VITE_LOCK=fake` only in the modes `development` and `fake-lock` – whatever an `.env` file or the shell says.

### Run it locally

```bash
cd web
npm run build && npm run build:fake-lock && npm run check:no-fake-lock   # "OK – dist has no fake lock; …"
```

### Proven to fail

PR #60: a static import of the fake lock in `src/main.tsx` turned the step red and named the file in `dist/assets/`;
the marker renamed only in `fake-lock.ts` turned the control red.

### When it is red

Read the named file first – something imports `linden-crypto/fake-lock` outside `src/lock/lock.ts`, or the lock
choice changed. **Never loosen the check**; bring it to the security chat.

**At the swap** (real encryption replaces the fake lock), this step goes away together with the fake lock – see
`docs/security.md`, section 12.

## The CI workflow and "All checks"

Besides "Project rules", one more check is **required** in `protect-main`: **"All checks"**, the last job of
`.github/workflows/ci.yml`. The workflow checks only what a pull request changed – without ever leaving a required
check waiting.

| Job                                             | Runs when                                                                                    | What it does                                                                                                                                                                      |
|-------------------------------------------------|----------------------------------------------------------------------------------------------|-----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| **What changed**                                | always                                                                                       | Lists the pull request's files and decides: backend yes/no, web yes/no. On `main`, everything runs                                                                                |
| **Backend – build and tests**                   | anything outside `web/`, `docs/`, `bruno/` and Markdown changed – **when in doubt, it runs** | `./mvnw verify` – all unit and integration tests                                                                                                                                  |
| **Web – formatting, lint, types, tests, build** | anything in `web/` changed                                                                   | `npm ci`, Prettier check, ESLint, `tsc`, Vitest, `vite build` – on the Node version in `web/.nvmrc`; then [no fake lock in production builds](#no-fake-lock-in-production-builds) |
| **All checks**                                  | always                                                                                       | Green only if "What changed" succeeded and every other job **passed or was skipped on purpose**                                                                                   |

**Why one final job is the required check:** a required check that never runs blocks the merge forever, and a job
skipped because something *before* it failed would look harmless. "All checks" always runs and tells the two apart.
A change to `ci.yml` itself runs everything.

**Against a hanging build:** every job has a time limit (backend 15 minutes, web 10, the small jobs 2), and Maven
gives up on a silent download after 60 seconds (`.mvn/maven.config`) instead of its default 30 minutes.

**Dependabot** (`.github/dependabot.yml`) proposes updates weekly for Maven, GitHub Actions, Docker Compose and npm
(`web/`). npm updates only once a version is **a week old** (`cooldown`) – hijacked packages are usually pulled within
days – and related packages arrive as one pull request. **Held back on purpose:** TypeScript 7 (until typescript-eslint
supports it) and new majors of `@types/node` (they follow Node in `web/.nvmrc`).

### Run it locally

```bash
./mvnw verify                                                                          # backend
cd web && npm ci && npm run format:check && npm run lint && npm run typecheck && npm test && npm run build   # web
```
