# Local setup

## Garage (S3 object storage) – one-time setup

Garage is a cluster by design. Even a single local node must be told its role once.
The setup is stored in the Docker volume, so it is only needed after the first start
(or after `docker compose down -v`).

```
# 1. Find the node id
docker exec linden-garage /garage status

# 2. Give the node a role: zone "dc1", 1 GB capacity – then apply
# <node-id> = the ID column from "garage status"
docker exec linden-garage /garage layout assign -z dc1 -c 1G <node-id>
docker exec linden-garage /garage layout apply --version 1

# 3. Create the bucket and the app's access key, and allow the key on the bucket
docker exec linden-garage /garage bucket create linden-media
docker exec linden-garage /garage key create linden-app
docker exec linden-garage /garage bucket allow --read --write --owner linden-media --key linden-app
```

Copy the key id and secret from `key create` into `.env`
(`GARAGE_ACCESS_KEY_ID`, `GARAGE_SECRET_ACCESS_KEY`).

## Postgres – databases and roles

On the first start (empty volume), `postgres/init/10-create-databases.sh` creates:

| Database   | Owner role | Used by              |
|------------|------------|----------------------|
| `linden`   | `linden`   | Spring Boot (Flyway) |
| `keycloak` | `keycloak` | Keycloak             |

Neither role is a superuser, and neither can connect to the other's database.
The `postgres` superuser is for maintenance only.

The script runs **only when the volume is empty**. After changing it, recreate the volume
(this deletes all local Postgres data):

    docker compose down
    docker volume rm linden_postgres-data
    docker compose up -d postgres

## Run the app (IntelliJ)

The app needs Postgres and Keycloak running (`docker compose up -d`). On start, **Flyway** creates or updates the
tables in the `linden` database (`linden-core/src/main/resources/db/migration`). Without a reachable database the
app does not start – it fails fast with a clear error.

Run configuration for `LindenApplication` → **Modify options → Environment variables**:

| Variable                           | Value                                                                                    | Needed?                  |
|------------------------------------|------------------------------------------------------------------------------------------|--------------------------|
| `LINDEN_DB_PASSWORD`               | the same value as `LINDEN_DB_PASSWORD` in `.env`                                         | yes                      |
| `LINDEN_DB_URL`                    | `jdbc:postgresql://localhost:5432/linden`                                                | no – that is the default |
| `LINDEN_DB_USER`                   | `linden`                                                                                 | no – that is the default |
| `LINDEN_AUTH_ISSUER_URI`           | `http://localhost:8180/realms/app`                                                       | no – that is the default |
| `LINDEN_STORAGE_ACCESS_KEY_ID`     | `GARAGE_ACCESS_KEY_ID` from `.env` ([Garage](#garage-s3-object-storage--one-time-setup)) | for photos               |
| `LINDEN_STORAGE_SECRET_ACCESS_KEY` | `GARAGE_SECRET_ACCESS_KEY` from `.env`                                                   | for photos               |

For [local HTTPS](#local-https--testing-on-a-phone), keep a **copy** of the run configuration (e.g.
`linden-app (HTTPS)`) with `LINDEN_AUTH_ISSUER_URI` set to the HTTPS address – then switching is picking it in the
drop-down.

- Put the password **only** in *Environment variables* – never in *Active profiles*, never in a file in the repo.
- Keep the run configuration local: never tick **Store as project file** (it would be committed).
- The database timeouts are in `application.properties`: at most 3 s to get a connection, so a stopped or paused
  database gives a quick `503 service_unavailable`, never a hanging request.

### When it does not start

| Symptom                                                                         | Cause                                                                                                                                              |
|---------------------------------------------------------------------------------|----------------------------------------------------------------------------------------------------------------------------------------------------|
| *The server requested SCRAM-based authentication, but no password was provided* | `LINDEN_DB_PASSWORD` is not set in the run configuration                                                                                           |
| *Invalid profile property value … 'LINDEN_DB_PASSWORD=…'*                       | The password was put into *Active profiles* – move it to *Environment variables*, and **change the password** if that log line was shared anywhere |
| *Connection to localhost:5432 refused*                                          | Postgres is not running – `docker compose up -d postgres`                                                                                          |
| `GET /api/v1/me` → `503 service_unavailable`                                    | The database stopped or paused after the app started – start it again; the app reconnects by itself                                                |

## Web app – first run

The web app lives in `web/` (an npm workspace: `linden-web` and `linden-crypto`). What each file there is for, and
the everyday commands: [`web/README.md`](../web/README.md).

### 1. Node 26 with nvm (once)

The web app needs **Node 26** (`web/.nvmrc`). Install nvm with the script from github.com/nvm-sh/nvm
("Install & Update Script"), open a **new** terminal, then:

```bash
cd web
nvm install     # reads .nvmrc – installs Node 26 next to any other version
nvm use
node --version  # v26.x.x
```

### 2. Install and start

The backend first (Postgres, Keycloak, the Spring Boot app – see above), then in `web/`:

```bash
npm ci          # exactly the versions in package-lock.json
npm run dev     # http://localhost:5173 – /api goes to the backend on 8080
```

`npm ci` runs **no install scripts** – `web/.npmrc` switches them off, so no package can run code while it's
installed (see [project rules](project-rules.md#npm-install-scripts-off)). Your own scripts (`npm run dev`, `test`, …)
run as usual – but **hooks like `pretest` or `prebuild` don't run** with install scripts off; write every step as
its own script instead.

`nvm use` only switches **this** terminal. To start every terminal on 26: `nvm alias default 26`.

### 3. The fake lock and the three ways to run the app

Until real encryption arrives, the app seals with a **fake lock**: it encrypts nothing and leaves the content readable,
so you can follow it into Bruno and Postgres. A slim red line at the top of every screen says so (*"Test version –
share nothing private"*). It exists **only** in local builds – never in `npm run build`
([project rules](project-rules.md#no-fake-lock-in-production-builds)).

| Command (in `web/`)                                         | Lock         | For                                                                                           |
|-------------------------------------------------------------|--------------|-----------------------------------------------------------------------------------------------|
| `npm run dev`                                               | fake lock    | everyday work – http://localhost:5173, fast refresh                                           |
| `npm run build:fake-lock`, then `npm run preview:fake-lock` | fake lock    | the built app with the fake lock, under the **strict** CSP – http://localhost:4173            |
| `npm run build`, then `npm run preview`                     | **none** yet | the real production build – until the swap it shows only *"This build has no encryption yet"* |

That message is not a bug: the production build has no lock until real encryption arrives. For testing, use one of
the first two. Which lock a build gets is set by `VITE_LOCK` in `web/linden-web/.env.development` and `.env.fake-lock`
(committed – they hold no secrets); anything else stops the build with a clear message.

### 4. Logging in

*Log in* on the front door (`/`) sends you to Keycloak's login page (realm `app`); Keycloak sends you back to
`/auth/callback`, and on to *Stuen*. Both `npm run dev` (5173) and the fake-lock preview (4173) log in. Keycloak's
address comes from `VITE_OIDC_ISSUER` in the same two `.env` files – checked when Vite starts: `https://…`, or
`http://localhost…` (never `127.0.0.1`), always ending in `/realms/<name>`.

- **How a login looks** (ADR-0012 – no passwords): Keycloak shows the **passkey page** first. *Doesn't work? Get a code by email*
  asks for an email address and sends a six-digit code – locally it never leaves the laptop: open **Mailpit** at
  http://localhost:8025 and copy the code from there ([Keycloak's plugin](#keycloaks-plugin--the-passkey-and-the-email-code)).
  A login that comes with an address (joining through an invitation) goes straight to the code step.
- **No passkey yet?** Creating one comes with the app's offer (*Next time, no code* – not built yet); until then every
  local login uses the code. To try the passkey page without a real phone: Chrome's DevTools → *More tools* →
  **WebAuthn** → *Enable virtual authenticator environment* (a fake passkey that lives only in that tab).
- The login (its tokens) lives **only in this tab's session storage**: closing the tab forgets it. Local storage holds
  nothing from the login – only, after a logout, one yes/no value `logoutUnconfirmed` ([security](security.md)).
- *Log out* ends both: the tab forgets the login, then Keycloak ends its session (a POST – watch it in the *Network*
  tab). The next login **always** asks again – the passkey or a code, never just the session cookie – and then `logoutUnconfirmed` is gone – on purpose: the app
  can't see whether the logout reached Keycloak.
- If Keycloak can't be reached at *Log out*, you are logged out anyway, and the front door says *"You're logged out.
  We couldn't reach the server just now."* with **Try again** – which shows Keycloak's own *"Do you want to log
  out?"* (the tab no longer holds the ID token).
- Every login leaves the app and comes back – a full page load, so a short blank moment is expected (shorter in the
  built app).

### When it does not work

| Symptom                                                      | Cause                                                                                                                         |
|--------------------------------------------------------------|-------------------------------------------------------------------------------------------------------------------------------|
| `EBADENGINE` … `Actual: node v22…`                           | This terminal is on another Node version – `nvm use` in `web/` (`engine-strict` stops npm on purpose)                         |
| `Failed to resolve import "react"` / "could not be resolved" | An install stopped early (often on `EBADENGINE`) – `nvm use`, then `npm ci` again                                             |
| `Port 5173 is already in use`                                | Another dev server is running – stop it; the port is fixed on purpose (Keycloak sends logins back only to `localhost:5173`)   |
| `http proxy error … ECONNREFUSED` for `/api/…`               | The Spring Boot app is not running                                                                                            |
| *"This build has no encryption yet"*                         | You opened the production build (`npm run build`) – use `npm run dev` or the fake-lock build (step 3)                         |
| `VITE_LOCK=fake is not allowed in mode "production"`         | `VITE_LOCK=fake` is set in your shell or in a `.env.production` – remove it; the fake lock never goes into a production build |
| `… is missing or empty – build it first`                     | `npm run check:no-fake-lock` needs both builds: `npm run build && npm run build:fake-lock`                                    |
| `VITE_OIDC_ISSUER …` stops `npm run dev` or a build          | Keycloak's address is malformed – `https://…/realms/app`, or `http://localhost:8180/realms/app`; never `127.0.0.1`      |
| Keycloak: *Invalid redirect uri* on 4173 (login or logout)   | The running realm doesn't know 4173 yet – add it under *Access settings* ([Realm `app`](#realm-app-as-code))             |
| *"Let's try that again"* after Keycloak                      | The code expired (one minute), the callback page was reloaded, or the login was cancelled at Keycloak – tap **Log in**        |
| No email in Mailpit (http://localhost:8025)                  | Mailpit isn't running (`docker compose up -d mailpit`), or more than 3 codes for that address within an hour – the page looks the same on purpose (rule E); wait, or use another test address |
| *Log in* fails with *issuer does not match* in the console   | The app and Keycloak disagree on Keycloak's address – [local HTTPS](#local-https--testing-on-a-phone) is only half switched   |

## Keycloak

Runs in development mode (`start-dev`) on http://localhost:8180, with its data in the `keycloak` database.

- Admin console: http://localhost:8180/admin – log in with `KEYCLOAK_ADMIN_USER` / `KEYCLOAK_ADMIN_PASSWORD`.
- This bootstrap admin is created on the **first start only** and is meant to be temporary. Changing the
  values in `.env` later has no effect.
- The `master` realm is only for administering Keycloak. Linden uses its own realm `app` – a neutral name, because Keycloak's addresses show it.
- Health: port 9000 inside the container (used by the Docker health check, not published).

### Keycloak's plugin – the passkey and the email code

The login is our own Keycloak plugin, `linden-keycloak` (ADR-0012): **one login step**, `passkey-or-code` – the
passkey page first, *Doesn't work? Get a code by email* for a new phone – plus the login pages' look (the theme `linden`). Keycloak
loads it from `linden-keycloak/target/keycloak-providers/linden-keycloak.jar`.

- **Build it before Keycloak starts**, and again after every change to the plugin or its pages:
  `./mvnw -pl linden-keycloak package -DskipTests`, then `docker compose restart keycloak`.
- **The code key** – `LINDEN_EMAIL_CODE_KEY` in `.env` (`openssl rand -base64 32`, at least 32 bytes). Compose hands
  it to Keycloak as `KC_SPI_AUTHENTICATOR__PASSKEY_OR_CODE__CODE_KEY`; **Keycloak refuses to start without it**. It
  fingerprints the codes and the typed addresses – never in Git, never in a log.
- **The passkeys' relying-party ID** – `LINDEN_PASSKEY_RP_ID` in `.env`: `localhost` for plain localhost, `kloen.nu`
  for the `dev.` names ([local HTTPS](#local-https--testing-on-a-phone)). A passkey made for one doesn't work for the
  other.
- **Mailpit** catches every email Keycloak sends: http://localhost:8025. Nothing leaves the laptop; the emails are
  gone after a restart.
- **Limits you'll meet while testing:** 3 codes per address per hour, 5 tries per code, a code works 10 minutes, and
  every *Send me a code* takes about 2 seconds on purpose (the same time for every address – rule E).

| Symptom                                                        | Cause                                                                                                       |
|----------------------------------------------------------------|-------------------------------------------------------------------------------------------------------------|
| Keycloak won't start: *Unable to find factory … email-code*    | Your stored realm is older than the plugin – delete realm `app` and start Keycloak again (next section)     |
| Keycloak won't start: *The email code key is missing*          | `LINDEN_EMAIL_CODE_KEY` isn't in `.env`, or Keycloak was `restart`ed after a Compose change – use `docker compose up -d keycloak` |
| Keycloak's plain grey pages instead of ours                    | The jar wasn't built before Keycloak started – build it, then `docker compose restart keycloak`             |

### Updating Keycloak

Keycloak's version sits in **two places that move together**: the image in `docker-compose.yml` and
`keycloak.version` in `linden-keycloak/pom.xml` (our plugin is built against it). Dependabot opens one pull request
per place – merge them as one, or bump both by hand.

1. Bump both, then `./mvnw verify` – `KeycloakLoginIT` runs the whole login against the new version. Its four
   *unfinished logout* tests guard a fix that relies on Keycloak internals (`EarlierSession` – how Keycloak saves a
   request's session changes): if one turns red after an update, look there first. They and
   `promptLogin_asksAgain_andTheNewLoginHasANewAuthTime` also guard our cookie step `SessionCookieStep`, which wraps
   Keycloak's `CookieAuthenticator` (Keycloak 26.8.4 made its own one loop on `prompt=login`).
2. **On a real phone** (a passkey can't be made in a test): log in with the passkey; *Doesn't work? Get a code by email* and the
   code from Mailpit; cancel the phone's prompt once (the page comes back without a word); log in, stop Keycloak, log
   out, start Keycloak, then log in **with the passkey as a second test user** – you get in (the code path is tested
   automatically, the passkey path only here). Our passkey step builds on
   a Keycloak class it calls "temporary" – this is where a quiet change would show.
3. Open the login pages with the browser's console: no red *"Refused to execute…"* lines.
4. If `EmailTemplatesTest` turns red, the new Keycloak ships a new email (or subject): add our override in
   `linden-keycloak/src/main/resources/theme/linden/email/` – the same one line as the others, never Keycloak's words
   (SEC-021).

### Realm `app` (as code)

The realm lives in `keycloak/realm/app-realm.json` and is imported on startup (`--import-realm`).

- **Imported only if the realm does not exist yet.** After changing the file, delete the realm in the
  admin console (switch to realm `app` → *Realm settings* → *Action* → *Delete*) and restart Keycloak:
  `docker compose restart keycloak`.
- Two realms: `master` (only for administering Keycloak, where `KEYCLOAK_ADMIN_USER` lives) and `app`
  (Linden users). An admin account cannot log in to `app`, and that is intended.
- **Coming from the old realm `linden`** (renamed to `app` in December 2026 – Keycloak's addresses showed the code
  name): restart Keycloak once so it imports `app`, then delete the old realm (switch to `linden` → *Realm settings*
  → *Action* → *Delete*) and create your test users again in `app`. The client is now `web`, the audience `api`.
  If your `app` realm was imported **before** the user profile came in (it asked for a first and last name), delete
  `app` too and restart Keycloak once more – that also removes any names typed into it.
- The `app` realm has **no people in Git** – only the service account of the client `accounts` (below). Create
  local test users by hand: realm `app` → *Users* → *Add user* – only an **email** (it is also the username). **No
  password** – there are none (ADR-0012); they log in with the code from Mailpit.
- **Keycloak knows only the email:** the realm's user profile holds exactly `username` and `email` – no first or last
  name, no other field, and people can't change their email at login (SEC-003, `AuthSettingsTest`). If Keycloak ever
  asks for a name, the realm in your Keycloak is older than the file – delete it and restart (first point).
- Client `accounts`: the **API's service account** – a confidential client that can't log anyone in (no browser
  flows); it only gets its own token and may do exactly one thing in Keycloak: `manage-users` (create accounts, later
  delete them – SEC-002). Its secret comes from `LINDEN_ACCOUNTS_CLIENT_SECRET` in `.env` (`openssl rand -hex 32`);
  the realm import reads it from the environment, so it is never in the realm file. **Compose refuses to start
  without it.** Every change it makes is an *admin event* (realm `app` → *Events* → *Admin events*), without the
  request's content.
- Client `web`: a public client (no secret – it runs in the browser) using Authorization Code with
  PKCE (Proof Key for Code Exchange, `S256`). Allowed addresses – *Valid redirect URIs*, *Valid post logout redirect
  URIs* and *Web origins*: `LINDEN_APP_URL` from `.env` (default `http://localhost:5173`), plus
  `http://localhost:5173` (Vite dev server) and `http://localhost:4173` (the fake-lock preview) always. Its *Home URL*
  (base address) is `LINDEN_APP_URL` too – where *Back to the start*, *Cancel* and *Back to Klön* on the login pages
  lead.
- **A new address in the realm file doesn't reach a running Keycloak** (see the first point). Either delete and
  re-import the realm (the test users are lost), or add the address by hand: realm `app` → *Clients* → `web`
  → *Settings* → **Access settings** – all three fields.
- **No passwords anywhere:** the only ways in are a passkey and the email code. Self-registration, *Forgot password?*
  and Keycloak's brute-force lockout are off – the plugin's own limits per typed address are the one limit
  (`AuthSettingsTest`).

Check that the realm is up:

    curl -s http://localhost:8180/realms/app/.well-known/openid-configuration

## Try the API with a real token

The API only accepts a **Bearer token** from Keycloak (realm `app`, audience `api`). Until `linden-web` exists, you get one with
**Authorization Code + PKCE** – the same login flow the PWA will use. Bruno does the whole flow for you.

> **Always use `localhost`, never `127.0.0.1`, in the Keycloak URLs.** The token contains the address it was issued
> by (`iss`), and Spring Boot only accepts `http://localhost:8180/realms/app` (`LINDEN_AUTH_ISSUER_URI`). A token
> from
> `127.0.0.1:8180` is rejected with `401`.

### 1. Create a test user (once)

1. Open the admin console: `http://localhost:8180/admin` – log in with `KEYCLOAK_ADMIN_USER` /
   `KEYCLOAK_ADMIN_PASSWORD` from `.env`.
2. Switch to the realm **app** (drop-down top left – not `master`).
3. **Users → Create new user:** email `anna@example.com` (it is also the username) → **Create**. No password – the
   login sends a code to that address, and Mailpit (http://localhost:8025) shows it.

Use made-up test users only – never a real person's email.

**A second test user** (for joining a circle – Bruno `3 Manual → Accept as a second person`): the same steps again,
e.g. `tester2@example.com`. Accepting an invitation only works for someone who is **not**
yet in the circle, so the owner can't test it alone.

### 2. Get a token in Bruno (recommended)

Set the auth **once on the collection**, so every request inherits it:

1. Collection settings → **Auth** → mode **OAuth 2.0**.
2. Fill in:

| Field             | Value                                                               |
|-------------------|---------------------------------------------------------------------|
| Grant type        | Authorization Code                                                  |
| Callback URL      | `http://localhost:5173/`                                            |
| Authorization URL | `{{KEYCLOAK_URL}}/realms/app/protocol/openid-connect/auth`       |
| Access Token URL  | `{{KEYCLOAK_URL}}/realms/app/protocol/openid-connect/token`      |
| Client ID         | `web`                                                               |
| Client Secret     | *(empty – `web` is a public client)*                                |
| Scope             | `openid`                                                            |
| Use PKCE          | **on**                                                              |

The collection in the repo already has these settings (`bruno/linden/opencollection.yml`). `KEYCLOAK_URL` comes from
the environment: **Local** = `http://localhost:8180`; **Local HTTPS** reads it from `bruno/linden/.env`
([local HTTPS](#local-https--testing-on-a-phone)). After switching the environment, clear the old token (collection →
*Auth*) – a token from the other Keycloak address is refused with `401`.

3. Click **Get Access Token**. Bruno opens a login window – *Doesn't work? Get a code by email*, your test user's address, and the code from Mailpit (http://localhost:8025). Bruno catches the redirect to
   `localhost:5173` itself (nothing needs to run there) and stores the token.
4. In each request: **Auth → Inherit**. Bruno sends `Authorization: Bearer <token>`.

The access token is valid for a few minutes; Bruno renews it with the refresh token, or you click
**Get Access Token** again.

**Switching between test users:** click **Get Access Token** again and log in as the other user. If Bruno logs you in
as the previous user without asking (Keycloak still has that session), add `?prompt=login` to the end of the
**Authorization URL** – Keycloak then always shows the login page.

**Check:** `GET http://localhost:8080/api/v1/me` → `200` with `{"userId":"…"}` (the user's ID in Keycloak).

### 3. Without Bruno (curl)

1. Create a PKCE pair and open the printed URL in the browser:

   ```bash
   CODE_VERIFIER=$(openssl rand -base64 48 | tr -d '=+/\n' | cut -c1-64)
   CODE_CHALLENGE=$(printf '%s' "$CODE_VERIFIER" | openssl dgst -sha256 -binary | openssl base64 | tr '+/' '-_' | tr -d '=\n')
   echo "http://localhost:8180/realms/app/protocol/openid-connect/auth?client_id=web&response_type=code&scope=openid&redirect_uri=http://localhost:5173/&code_challenge=$CODE_CHALLENGE&code_challenge_method=S256"
   ```

2. Log in. The browser then fails to open `localhost:5173` – expected. Copy the value of `code` from the address bar
   (between `code=` and the next `&`). It is valid for about one minute.
3. Exchange the code for a token and call the API:

   ```bash
   CODE='paste-the-code-here'
   TOKEN=$(curl -s -X POST http://localhost:8180/realms/app/protocol/openid-connect/token \
     -d grant_type=authorization_code -d client_id=web -d redirect_uri=http://localhost:5173/ \
     -d code="$CODE" -d code_verifier="$CODE_VERIFIER" | jq -r .access_token)
   curl -i -H "Authorization: Bearer $TOKEN" http://localhost:8080/api/v1/me
   ```

### When it does not work

| Symptom                                                 | Cause                                                                                   |
|---------------------------------------------------------|-----------------------------------------------------------------------------------------|
| `401` although a token was sent                         | Token from `127.0.0.1` instead of `localhost` (wrong `iss`), or expired – get a new one |
| `401` and no `Authorization` header in Bruno's Timeline | The request's Auth is not set to *Inherit*                                              |
| Keycloak: *Invalid parameter: redirect_uri*             | Callback URL is not exactly `http://localhost:5173/`                                    |
| Keycloak: *Client not found*                            | Realm `master` instead of `app` in the URLs                                          |
| `invalid_grant` (curl)                                  | The code expired or was used twice – log in again                                       |

Never paste tokens into online JWT decoders – a token is a key to the account.

## Local HTTPS – testing on a phone

A phone can only log in over **HTTPS**: the login library needs the browser's `crypto.subtle`, which browsers offer
only on HTTPS or on `localhost` – and on the phone, `localhost` is the phone itself. So the laptop gets two names under
your own domain, real certificates for them, and Caddy serving them on port 443 – reachable **only on your home
Wi-Fi**. Decided in web app item 6 (option A2) – a rehearsal of what the first server needs.

```
phone or laptop ──HTTPS──▶ Caddy :443 ─┬─▶ dev.<your domain>        → Vite :5173, /api/… → Spring Boot :8080
                                       └─▶ login.dev.<your domain>  → Keycloak :8180
```

- **Your domain never goes into the repo** – it lives only in `.env`, `web/linden-web/.env.development.local`,
  `bruno/linden/.env` and your IntelliJ run configuration, all ignored or local. The examples here use
  `dev.example.org`.
- **Certificates:** from **Actalis** (Italy) – no Nordic certificate authority issues them any more (Buypass stopped in
  2025), so Europe it is. lego gets them by proving through your DNS provider's API that the names are yours – the
  laptop never has to be reachable from the internet.
- **The switches** (step 6) all default to the normal `localhost` setup. Switch them **all on or all off**.

### 1. Two names in DNS (once)

At your DNS provider, two **A records** pointing to the laptop's address on the home network (TTL 300 – a correction
then works within minutes):

| Name        | Type | Value                     |
|-------------|------|---------------------------|
| `dev`       | A    | the laptop's address      |
| `login.dev` | A    | the same address          |

The laptop's address: `ip -4 -brief addr` – the Wi-Fi or cable line (`wlp…`, `enp…`), never `docker0` or `br-…`.
It is **not fixed** (the router may give the laptop a new one) – when the phone suddenly can't reach the app, compare
`ip -4 -brief addr` with `dig +short dev.example.org` and update both records.

Check: `dig +short dev.example.org` prints the laptop's address. If it prints nothing but `dig @9.9.9.9 +short
dev.example.org` does, the router blocks answers that point into the home network ("DNS rebind protection") – allow
your domain there.

### 2. The secrets (once)

One file **outside the repo**, readable only by you:

```bash
mkdir -p ~/.config/linden-dev
touch ~/.config/linden-dev/acme.env
chmod 600 ~/.config/linden-dev/acme.env
```

Fill it in an editor (not with `echo` – that would put the values into the shell history):

```bash
# Secrets for local HTTPS – never in the repo, never in a chat
SIMPLY_ACCOUNT_NAME=***
SIMPLY_API_KEY=***
LEGO_EAB_KID=***
LEGO_EAB_HMAC=***
LEGO_EMAIL=***
```

- **DNS API key** (Simply.com: *Account* → *API keys*): scope **dns** (lego must create and delete one TXT record),
  expiry **1 year** – with a calendar reminder. It can change **every DNS record of every domain in the account**:
  treat it like a password. If it leaks, delete it at the provider at once and create a new one.
- **Actalis:** the free plan with **ACME** switched on. The *ACME Key ID* and *HMAC key* it shows are the EAB values
  (External Account Binding – they tie lego's requests to your account). **Drop a trailing `=` from the HMAC** –
  otherwise lego fails with *illegal base64 data*.
- Two-factor login on both accounts.

### 3. lego (once)

lego is a small program that gets certificates over ACME (the standard protocol for that). From
https://github.com/go-acme/lego/releases, download the `linux_amd64.tar.gz` of the newest version **and** its
`checksums.txt` into `~/Downloads`:

```bash
cd ~/Downloads
sha256sum --check --ignore-missing lego_*_checksums.txt   # must print OK – never use a file that fails
tar -xzf lego_v5.*_linux_amd64.tar.gz lego
mkdir -p ~/.local/bin && mv lego ~/.local/bin/
lego --version
```

If the browser breaks off the download: `curl -fL --retry 3 -C - -O <the file's address>` – it continues where it
stopped.

### 4. Getting and renewing the certificates

```bash
./caddy/renew-certificates.sh
```

It gets (or renews) a certificate for each name in `APP_HOST` and `LOGIN_HOST` (`.env`) and restarts Caddy if it is
running. **Actalis is built into the script** – lego's own default is Let's Encrypt (US), so never run `lego` without
`--server`. The certificates (valid 90 days) and lego's account key live in `~/.config/linden-dev/lego/` (folder `700`,
files `600`). lego renews a certificate only when it is due; otherwise it skips it.

`openssl x509 -in ~/.config/linden-dev/lego/certificates/dev.example.org.crt -noout -issuer -dates -ext
subjectAltName` shows the issuer (Actalis), the dates and the name. An empty `subject=` is normal: the name is in the
*Subject Alternative Name*, which is what browsers check.

### 5. The weekly renewal job (a systemd timer, like cron)

Runs the script once a week, as you (not as root), and catches up after the laptop was off. Two files in
`~/.config/systemd/user/`:

`linden-certificates.service`:

```ini
[Unit]
Description=Renew the local HTTPS certificates (A2)
After=network-online.target

[Service]
Type=oneshot
# lego lives in ~/.local/bin; a timer starts with a minimal PATH
Environment=PATH=%h/.local/bin:/usr/local/bin:/usr/bin:/bin
ExecStart=%h/path/to/linden/caddy/renew-certificates.sh
```

`linden-certificates.timer`:

```ini
[Unit]
Description=Renew the local HTTPS certificates every week

[Timer]
OnCalendar=weekly
# Missed while the laptop was off? Run at the next start.
Persistent=true
RandomizedDelaySec=1h

[Install]
WantedBy=timers.target
```

(`%h` is your home folder – put your clone's path into `ExecStart`.)

```bash
systemctl --user daemon-reload
systemctl --user enable --now linden-certificates.timer     # switch on
systemctl --user list-timers | grep linden                  # when it runs next
systemctl --user start linden-certificates.service          # run once now
journalctl --user -u linden-certificates -n 20 --no-pager   # what the last runs said
systemctl --user disable --now linden-certificates.timer    # switch off
```

A failed run (offline, an expired API key) **tells nobody** – it tries again the next week. Look at the journal now and
then, and especially when the API key's year is up.

### 6. The switches

| Part            | On                                                                                                                                                                                | Off (the default)                         |
|-----------------|-----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|-------------------------------------------|
| Caddy           | `APP_HOST` and `LOGIN_HOST` in `.env`, then `docker compose --profile https up -d caddy`                                                                                          | a plain `docker compose up` never starts it |
| Keycloak        | `KEYCLOAK_URL=https://login.dev.example.org` in `.env`, then `docker compose up -d keycloak`                                                                                     | `http://localhost:8180`                   |
| Keycloak client | `LINDEN_APP_URL=https://dev.example.org` in `.env` **before Keycloak first creates realm `app`**. For a realm that already exists, once in the admin console (*Clients* → `web` → *Settings* → **Access settings**): *Home URL* `https://dev.example.org/`, `https://dev.example.org/*` in both redirect fields, `https://dev.example.org` in *Web origins* | – (the localhost entries stay)            |
| API             | run configuration `linden-app (HTTPS)` with `LINDEN_AUTH_ISSUER_URI=https://login.dev.example.org/realms/app`                                                                  | the normal run configuration              |
| Web app         | `web/linden-web/.env.development.local`: `VITE_OIDC_ISSUER=https://login.dev.example.org/realms/app` and `DEV_SERVER_NAME=dev.example.org`, then restart `npm run dev`        | both lines commented out                  |
| Bruno           | environment **Local HTTPS**, with `HTTPS_KEYCLOAK_URL` and `HTTPS_APP_URL` in `bruno/linden/.env`                                                                                 | environment **Local**                     |

- Keycloak's address is written into every token (`iss`), and the API and the app check it – so a **half-switched**
  setup fails: *issuer does not match* in the app, `401` with *The iss claim is not valid* in the API.
- After switching, **log in again** everywhere: tokens from the other address are no longer accepted.
- Open the app as `https://dev.example.org` – on the laptop too.

### 7. The firewall (once)

If Ubuntu's firewall is on (`sudo ufw status` says `active`), allow port 443 from **your home network's own range** –
never a wider one. Find it with `ip -4 addr`: e.g. `inet 192.168.0.137/24` → the range is `192.168.0.0/24`.

```bash
sudo ufw allow from 192.168.0.0/24 to any port 443 proto tcp comment 'linden local https'   # your range
```

The rule stays after a restart; when Caddy isn't running, nothing listens on 443. To remove it:
`sudo ufw status numbered`, then `sudo ufw delete <number>`. A new router may hand out another range
(`192.168.1.x`) – then add the new rule and delete the old one.

### 8. On the phone

The phone on the **same Wi-Fi** (not a guest network), then `https://dev.example.org`.

### When it does not work

| Symptom                                                                    | Cause                                                                                                                         |
|----------------------------------------------------------------------------|-------------------------------------------------------------------------------------------------------------------------------|
| *This site can't be reached* – on the phone only                           | The firewall (step 7), a guest Wi-Fi or "client isolation" in the router, or the phone uses mobile data                       |
| *This site can't be reached* – everywhere                                  | Caddy isn't running (`docker compose ps caddy`) – every `up` needs `--profile https`, also with `-f docker-compose.monitoring.yml`; or the laptop's address changed (step 1) |
| *This site can't be reached* – on the phone, after a router change         | The home network's range changed – the firewall rule (step 7) still names the old one                                       |
| Keycloak admin console: *Timeout when waiting for 3rd party check iframe message* | Keycloak's address is switched to HTTPS – open the console at `https://login.dev.example.org/admin/master/console/`, not `localhost:8180` |
| *Server not found* on the phone                                            | The phone's own DNS (Android *Private DNS*, a VPN, an ad blocker) drops answers pointing into the home network – turn it off |
| Certificate warning, name mismatch                                         | `APP_HOST` / `LOGIN_HOST` don't match the certificate file names in `~/.config/linden-dev/lego/certificates/`                 |
| `502 Bad Gateway`                                                          | Caddy can't reach Vite (5173), the API (8080) or Keycloak (8180) – is it running?                                             |
| *Blocked request. This host … is not allowed*                              | Vite's switch is off, or `npm run dev` wasn't restarted                                                                       |
| *Log in* does nothing, console: *blocked by CORS policy*                   | `https://dev.example.org` is missing from *Web origins*                                                                       |
| Keycloak: *Invalid redirect uri*                                           | A missing entry under *Access settings* – the redirect field for login, the post-logout field for logout                     |
| API: `401` *The iss claim is not valid*                                    | The API still expects the other issuer, or the token is from before the switch                                               |
| API log: *Unable to resolve the Configuration with the provided Issuer*    | The API can't reach Keycloak's HTTPS address – Caddy, DNS                                                                     |
| Caddy log: `address already in use` on `:443`                              | Another program uses port 443 – `sudo ss -ltnp 'sport = :443'`                                                                |
| lego: *recursive nameservers … NXDOMAIN*                                   | The local resolver remembers "no such name" – the script already skips that check (`--dns.propagation.disable-rns`)          |
| lego: `badEABCredentials` / *illegal base64 data*                          | A trailing `=` or space in `LEGO_EAB_HMAC`                                                                                     |
| lego: `401` from the DNS provider                                          | The API key is wrong, expired, or lacks the *dns* scope                                                                       |
| A `_acme-challenge…` TXT record stays in DNS                               | A run was interrupted – delete the record by hand                                                                             |

## Dependency updates (Dependabot)

- **Before merging, let it take in the newest `main`:** comment `@dependabot rebase` (or press *Update branch*) and
  wait for green – a green check from last week was run against last week's `main` (Keycloak 26.8.4, #127). The
  branch rule for `main` requires it.
- **Keycloak moves in one go:** the image in `docker-compose.yml` and `keycloak.version` in `linden-keycloak/pom.xml`
  (see *Updating Keycloak*).
- **After a Maven wrapper update, `mvnw.cmd` may show as modified** although you changed nothing: Dependabot stores it
  with Windows line endings, and `.gitattributes` says `*.cmd` is stored with plain ones. Git notices on every checkout.
  On `main`, `git fetch` and `git reset --hard origin/main` once the fix is merged; in the update's own pull request,
  commit the file as Git shows it (line endings only – say so in the pull request).
