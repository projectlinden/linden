# Login and identity flow

How Linden uses **Keycloak** for login and **Postgres** for everything the app itself knows about
users and their circles – and how the two are connected.

> **Status:** Phase 2. The split (Keycloak = identity, Postgres = circles and membership) is decided in ADR-0002;
> invitations in ADR-0009 and ADR-0010. Details marked **(proposal)** are not decided yet; parts marked
> **(coming)** are decided but not built yet.

---

## 1. Who owns what

The one-sentence version: **Keycloak knows *who you are*. Postgres knows *which circles you belong to*.
Neither knows *what you wrote*** – that is end-to-end encrypted (see [encryption-flow.md](encryption-flow.md)).

```mermaid
flowchart LR
    pwa["linden-web<br/>React PWA"]

    subgraph kc["Keycloak – identity only"]
        realm["Realm: app<br/>accounts, passkeys,<br/>sessions, app-wide roles"]
    end

    subgraph app["Spring Boot (linden-app)"]
        api["linden-api<br/>OAuth2 resource server"]
        core["linden-core<br/>circles, membership, rules"]
        api --> core
    end

    subgraph pg["Postgres 17"]
        kcdb[("database: keycloak<br/>owned by Keycloak")]
        lindendb[("database: linden<br/>owned by Linden, Flyway")]
    end

    pwa -- "(1) login (Authorization Code + PKCE)" --> realm
    realm -- "(2) access token (JWT)" --> pwa
    pwa -- "(3) API call + Bearer JWT" --> api
    api -. "(4) fetch public signing keys (JWKS)" .-> realm
    realm --> kcdb
    core --> lindendb
```

|                         | Keycloak                                                                                      | Postgres `linden` database                                                                                    |
|-------------------------|-----------------------------------------------------------------------------------------------|---------------------------------------------------------------------------------------------------------------|
| **Holds**               | Email, passkeys, sessions, login history, app-wide roles (e.g. operator admin) | Users (only the Keycloak ID), circles, membership + role, invitations, metadata, encrypted blobs |
| **Written by**          | Keycloak only                                                                                 | `linden-core` only, schema via Flyway                                                                         |
| **Read by Spring Boot** | Never directly – only through the JWT                                                         | On every request                                                                                              |

### The link between the two: `sub`

Every Keycloak user has a stable, random ID – the `sub` claim in the JWT
(e.g. `3f2c9a1e-…`). Linden uses it as the user ID in Postgres. **Nothing else is copied**:
no email, no password, no name from Keycloak lands in the `linden` database.

```mermaid
erDiagram
    KEYCLOAK_USER ||--|| APP_USER : "sub = id"
    APP_USER ||--o{ CIRCLE_MEMBER : "is member"
    CIRCLE ||--o{ CIRCLE_MEMBER : "has"
    CIRCLE ||--o{ INVITATION : "invitation links"

    KEYCLOAK_USER {
        uuid id "the sub claim"
        string email
        string credentials
    }
    APP_USER {
        uuid id PK "= Keycloak sub"
        timestamp created_at
    }
    CIRCLE {
        uuid id PK
        bytes payload "name, sealed on the phone"
        timestamp created_at
    }
    CIRCLE_MEMBER {
        uuid circle_id FK
        uuid user_id FK
        string role "owner or member"
        timestamp joined_at
        bytes profile "name, sealed on the phone – or null"
    }
    INVITATION {
        uuid id PK
        uuid circle_id FK
        uuid invited_by FK "the actual inviter"
        bytes token_hash "SHA-256 only, never the token"
        timestamp created_at
        timestamp expires_at "created_at + 72 h"
        timestamp used_at "never who used it"
        timestamp cancelled_at
        timestamp account_requested_at "one account per link"
    }
```

`KEYCLOAK_USER` lives in the `keycloak` database and is shown only to explain the link – Linden never
queries it.

**`APP_USER` exists** (migration `V1__create_app_user.sql`): it is created on the user's first `GET /api/v1/me`, by
an atomic insert (`INSERT … ON CONFLICT DO NOTHING`), so parallel first requests still create exactly one row. The
API only accepts tokens whose `sub` is a lowercase UUID (`UuidSubjectAuthenticationConverter`) – anything else is a
`401` before any controller runs. Every column is classified in
`linden-core/src/test/resources/schema-classification.csv` (see [project rules](../project-rules.md)).
**`CIRCLE` and `CIRCLE_MEMBER` exist** (migration `V2__create_circle_and_membership.sql`): a circle's name is an
opaque `payload` (first byte = format version, `0` = the fake lock – readable until real encryption replaces it); the
creator becomes `owner` in the same transaction, and a writing request creates the caller's `APP_USER` row if it is
their first request. Roles are stored as fixed lowercase text (`owner`, `member`) with a database `CHECK`. Deleting a
circle removes its memberships (`ON DELETE CASCADE`), never users.
**A member's name lives on the membership** (`circle_member.profile`, migration `V4__add_member_profile.sql`): a sealed
profile, 1–4096 bytes, format version first (`0` = fake lock) – per circle, so a person can be "Anna" in one circle and
"Mum" in another; `NULL` until set (shown as "Member"). The server never reads it.
**`INVITATION` exists** (migration `V3__create_invitation.sql`): only the SHA-256 fingerprint of the link's token is
stored, never the token and never who used it (membership records that). The database sets `created_at` and
`expires_at` (`now() + 72 hours`); `used_at`, `cancelled_at` and `account_requested_at` change only through single SQL
statements with the database's clock. Deleting a circle or the inviter removes their invitations (`ON DELETE
CASCADE`). See [section 4](#4-joining-through-an-invitation-link-invite-only).

---

## 2. Logging in (Authorization Code + PKCE)

The PWA is a public client: it cannot keep a secret. PKCE proves that the app which started the
login is the same app that picks up the token.

```mermaid
sequenceDiagram
    autonumber
    actor U as User
    participant W as linden-web
    participant K as Keycloak
    participant A as linden-api
    participant P as Postgres (linden)

    U->>W: open Linden
    W->>W: create code_verifier + code_challenge
    W->>K: redirect to login page (code_challenge)
    U->>K: a passkey – or a code from the email (our plugin, §2.2)
    K->>K: check it (passkeys stored in the keycloak database)
    K-->>W: redirect back with authorization code
    W->>K: exchange code + code_verifier
    K-->>W: access token (JWT, short-lived) + refresh token
    W->>A: GET /api/... with Authorization Bearer JWT
    A->>A: validate signature (JWKS), issuer, audience, expiry
    A->>P: find app_user by sub (create on first visit)
    P-->>A: user row
    A-->>W: response
```

Spring Boot validates the JWT **locally** with Keycloak's public keys (fetched once and cached).
It does not call Keycloak on every request.

### 2.1 The web app's side

Built in web app item 6. The login library is **`oidc-client-ts`** (ADR-0011) – used directly, with our own small
rules around it; no Keycloak-specific library, so Keycloak stays swappable (ADR-0002).

| File (`web/linden-web/`)                       | Job                                                                                                                                                                     |
|------------------------------------------------|-------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| `build/oidc-issuer.ts`                         | Checks Keycloak's address (`VITE_OIDC_ISSUER`) when the app is built – `https://`, or `http://` only for `localhost`; the path `/realms/<name>`                        |
| `src/auth/session/user-manager.ts`                     | Sets up the library: client `web`, PKCE, scope `openid` only, **both** stores in `sessionStorage`, renewal with the refresh token, no session iframe; `loginLibraryFor` hands the session only the parts it uses – `signoutRedirect` is not among them |
| `src/auth/session/logout-flag.ts`                      | The one yes/no value in `localStorage`: `logoutUnconfirmed` – the next login asks for a passkey or a code                                                                     |
| `src/auth/session/leave-with-post.ts`                  | Sends the logout to Keycloak as a hidden form (POST) – the ID token in the body, never in an address                                                                  |
| `src/auth/session/auth-session.ts`                     | The rules: start, renew once, logged out only when Keycloak says no, finish the login once, log out completely – plain TypeScript, so they can be tested without React. The screens get only `person.email` – never a name, never a token |
| `src/auth/AuthProvider.tsx`, `auth-context.ts` | Hands the state to every screen (`useAuth()`)                                                                                                                           |
| `src/router/`                                  | Every address – the front door `/`, `/auth/callback` (`pages/LoginCallback`) – and `RequireLogin` around every screen that needs a login                                |

**Where the login lives:** in **this tab's session storage** – `oidc.user:<issuer>:web` holds the tokens while
logged in; an `oidc.<id>` entry holds the login state for the few seconds you are at Keycloak (half-finished ones are
swept after 15 minutes). After a logout session storage is empty. Nothing from the login goes to local storage: it
never expires, and the next person on a shared tablet would inherit it. Its **one exception** is the yes/no value
`logoutUnconfirmed` – see "Logging out" below ([security](../security.md#11-the-web-app), SEC-007).

```mermaid
stateDiagram-v2
    state "starting" as starting
    state "logged out" as out
    state "logged out – with the calm line" as expired
    state "logged in" as in
    state "logged out – the logout didn't reach Keycloak" as unconfirmed

    [*] --> starting
    starting --> out: no stored login
    starting --> in: stored login (renewed once if it ran out)
    out --> in: Log in → Keycloak → /auth/callback
    in --> in: token renewed with the refresh token
    in --> in: renewal failed for lack of a network – tries again when back online
    in --> expired: Keycloak refused the renewal
    in --> out: Log out – flag, this tab, then Keycloak (POST)
    in --> unconfirmed: Log out while Keycloak can't be reached – this tab is logged out anyway
    unconfirmed --> out: Try again – Keycloak asks once
    expired --> in: Log in
```

- **Renewing:** the library renews the access token shortly before it runs out. When it has **already** run out (a
  reload, a laptop waking up), the session tries **one** renewal itself. Only one renewal runs at a time – two would
  use the same refresh token twice, and rotation's reuse detection (SEC-003) answers that with a logout.
- **Logged out only when Keycloak says no:** only an error answer from Keycloak (`ErrorResponse`) logs out –
  `invalid_grant` (the session is over), `invalid_client`, `unauthorized_client` and any code we don't know; not
  `temporarily_unavailable` or `server_error` (Keycloak busy – a restart must not log everyone out). It logs out with *"You've been logged out. Log in again – nothing you wrote is
  lost."* (UX-011). No network, a timeout or an unreachable Keycloak keep the login; the browser's `online` event
  triggers the next try.
- **The callback** (`/auth/callback`) swaps the code for the tokens **once per page load** – React runs effects twice
  in development, and the code works only once – then replaces the address, so the code leaves the history.
- **Logging out:** set the flag `logoutUnconfirmed` → read the ID token → ask for Keycloak's end-session address →
  `removeUser()` (the tab forgets the login – always) → a hidden form **POSTs** `client_id`, the return address and
  the ID token as `id_token_hint` (in the body – never in an address, so never in the history or an access log;
  Keycloak ends its session without asking *"Do you want to log out?"*) → back to the front door.
- **The flag:** the app can't see whether the POST reached Keycloak – the page has already left. So the flag stays
  until the next login **succeeds**, and that login sends `prompt=login`: Keycloak asks for a passkey or a code
  even if its own cookie survived – and the login starts from nobody, so someone else may log in. On a shared tablet, nobody gets in without one. If the address can't be fetched at
  all, the front door says *"You're logged out. We couldn't reach the server just now."* with **Try again** – the same
  POST without the ID token, which the tab no longer has, so Keycloak asks once.
- **The API sees none of this** – it only ever gets the access token, as in the diagram above.

**One address for Keycloak:** Keycloak writes its address into every token (`iss`), and the API and the app check it.
Locally that is `http://localhost:8180`; with local HTTPS for a phone, Keycloak's address is fixed to
`https://login.dev.<domain>` (`KC_HOSTNAME`) and every part switches together
([local-setup.md](../local-setup.md#local-https--testing-on-a-phone)).

---

### 2.2 Keycloak's side – the passkey first, or a code (ADR-0012)

There are **no passwords**. Realm `app`'s browser flow is Keycloak's session cookie, else **one step of ours**,
`passkey-or-code` (`linden-keycloak`, `PasskeyOrCodeAuthenticator`) – one step, so Keycloak never picks the order
itself and never shows its choice page.

```mermaid
flowchart TD
    start([Login request]) --> cookie{Keycloak session<br/>and no prompt=login?}
    cookie -- yes --> back([Back to the app])
    cookie -- no --> hint{The app sent<br/>an address?<br/>joining}
    hint -- no --> passkey[Passkey page<br/>fingerprint, face or phone code]
    hint -- yes --> address[Address step<br/>filled in]
    passkey -- the phone's answer --> check{Keycloak's own<br/>passkey check}
    check -- good --> back
    check -- anything else --> passkey
    passkey -- Use a code instead --> address
    address -- Send me a code --> code[Code step<br/>the code by email]
    address -- ‹ Back --> passkey
    code -- the right code --> back
```

- **The passkey page names nobody** (rule E): no list of passkeys – the phone offers whichever it holds. With
  `prompt=login` Keycloak's cookie step still names the account logged in here; our step clears it first, so a fresh
  login starts from nobody (SEC-007, SEC-018).
- **Keycloak checks the passkey** – challenge, origin, relying-party ID, user verification, signature, sign count.
  Ours (`PasskeyStep`) only decides what reaches that check – just the phone's answer, never a typed username – and
  what the person sees: **one text for every failure** (*"That didn't work. Try again, or use a code instead."*),
  never Keycloak's "not registered" or "disabled". Failures never reach Keycloak's lockout (it's off anyway).
- **The code** (`CodeSteps`): the same page and the same time (2 seconds) for every typed address, an email only for
  an existing account; 3 codes per address per hour, 5 tries per code, 10 minutes.
- **No inline script on the login pages** (`script-src 'self'`): `passkey.js`, `passkey-create.js`, `code-field.js`
  and `history.js` are our own files. The template leaves out the head's end tag, so Keycloak can't insert its own
  history script.
- **Tests:** the unit tests in `linden-keycloak`, and `KeycloakLoginIT` – the whole way in against a real Keycloak
  and a real mail catcher. A real passkey needs a phone: **the manual check on every Keycloak update**
  ([local setup](../local-setup.md#updating-keycloak)).

## 3. Every request: token for identity, Postgres for membership

```mermaid
sequenceDiagram
    autonumber
    participant W as linden-web
    participant A as linden-api
    participant C as linden-core
    participant P as Postgres (linden)

    W->>A: GET /api/v1/circles/{circleId}/posts + JWT
    A->>A: JWT valid? → user id = sub
    A->>C: list posts (circleId, sub)
    C->>P: is sub a member of circleId?
    alt member
        P-->>C: yes, role = member
        C->>P: load post metadata + payload
        C-->>A: encrypted posts
        A-->>W: 200 + ciphertext (decrypted on the device)
    else not a member (or removed a minute ago)
        P-->>C: no
        C-->>A: access denied
        A-->>W: 404 (does not reveal that the circle exists)
    end
```

**Why membership is not in the token:** a JWT is valid until it expires. If circles were Keycloak
groups inside the token, a removed member could keep reading until then – and the token would carry
circle names, which must stay encrypted. Reading membership from Postgres on every request makes
removal take effect immediately.

**Decided:** a circle the user is not in and a circle that does not exist get the same answer –
`404 circle_not_found` – so nobody learns which circle ids exist by trying them (`NotAMemberException`,
`ApiExceptionHandler`).

**Leaving and removing** (decided 2026-11-25): any member may leave at any time
(`DELETE /api/v1/circles/{circleId}/members/me`); when the owner leaves, the longest-standing member becomes owner,
and when the last member leaves, the circle is deleted. Only the owner removes members
(`DELETE /api/v1/circles/{circleId}/members/{memberId}`): a member who is not the owner gets `403 not_circle_owner`,
an unknown member `404 member_not_found`, and the owner naming themselves `409 use_leave_instead`. Every membership
change first locks the circle's row, so two changes to one circle never interleave. Because membership is read from
Postgres on every request, a removed member loses access on their very next request. The MLS side (new group keys
after a leave or removal) follows with real encryption.

---

## 4. Joining through an invitation link (invite-only)

Linden has no public sign-up. A person joins a circle only through a one-time invitation link (shown as *bifrost* in
the app). Decided in ADR-0009 and ADR-0010; today **only the circle's owner invites**.

### 4.1 The link

- **`https://<domain>/bifrost#<token>`** – the token is 32 random bytes from `SecureRandom`, written as 43 URL-safe
  characters (`InvitationToken`).
- **The token sits after `#`.** Browsers never send that part to a server, so link-preview robots, mail scanners and
  our own access logs only ever see `/bifrost`. The web app reads the token, sends it in a `POST` body (never in a URL)
  and removes it from the address bar.
- **Only its SHA-256 fingerprint is stored** (`token_hash`); invitations are looked up by the fingerprint. The token
  is sent once – in the answer to *create* – and never listed, stored or logged.
- **Single use, 72 hours, cancellable.** *Accept* uses it up; the owner can cancel it before. **Removing a member
  cancels all open invitations of the circle** (a spare link can't let them back in); **a change of owner cancels the
  old owner's** (a person who left keeps no live link).
- **Every invalid link gets the same answer** – unknown, expired, used or cancelled: `404 invitation_not_found`, so
  nobody learns which links exist.

### 4.2 Creating, listing and cancelling

| Request | Answer |
|---|---|
| `POST /api/v1/circles/{circleId}/invitations` | `201` `{ "id", "token", "expiresAt" }` – the only time the token is sent; never cached (`Cache-Control: no-store`) |
| `GET /api/v1/circles/{circleId}/invitations` | `200` `{ "invitations": [ { "id", "createdAt", "expiresAt" } ] }` – open ones, oldest first, no token |
| `DELETE /api/v1/circles/{circleId}/invitations/{invitationId}` | `204`; not open (or another circle's) → `404 invitation_not_found` |

Not a member (or no such circle) → `404 circle_not_found`; a member who may not invite → `403 not_circle_owner`.

```mermaid
sequenceDiagram
    autonumber
    actor M as Owner (Anna)
    participant W as linden-web
    participant A as linden-api
    participant C as linden-core
    participant P as Postgres (linden)

    M->>W: invite someone to "Family"
    W->>A: POST /api/v1/circles/{circleId}/invitations + JWT
    A->>C: createInvitation(circleId, sub)
    C->>P: lock the circle's row (SELECT … FOR UPDATE)
    C->>P: may sub invite? (today: owner only)
    C->>C: token = 32 random bytes
    C->>P: INSERT fingerprint – the database sets created_at and expires_at
    C-->>A: id, token, expiresAt
    A-->>W: 201 – the token, once
    W->>M: share menu with …/bifrost#token
```

- **"May this user invite?" lives in one place** – `CircleService.requireMayInvite`. When the owner can later give
  members the invite right, only that method changes.
- **Creating takes the circle's row lock**, the same lock every membership change takes – so an owner who leaves at
  the same moment can't leave a live invitation behind.
- **Cancelling on remove and on a change of owner** happens through circle events (`MemberRemovedEvent`,
  `OwnerChangedEvent`): `CircleService` announces the change, `InvitationService` listens and cancels – in the same
  transaction, so both succeed or fail together. The circle package knows nothing about invitations.

### 4.3 Joining

**Only *Accept*, while logged in, makes someone a member** (ADR-0010) – for people with an account and for new people
alike. Identity comes only from the login token, never from the request body. *Accept*, the member list and the sealed
profile are built; **the account step for new people creates only the Keycloak account** (PR #75) – the person then
logs in with a code from the email (our Keycloak plugin, ADR-0012, §2.2).

| Request | Answer |
|---|---|
| `POST /api/v1/invitations/accept` `{ "token", "profile"? }` | `200` `{ "circleId" }`; already a member → `409 already_member` (the link stays open); every dead link – malformed, unknown, expired, used, cancelled, circle gone – → the same `404 invitation_not_found` |
| `GET /api/v1/circles/{circleId}/members` | `200` `{ "members": [ { "userId", "role", "joinedAt", "profile" } ] }` – members only, oldest first, exactly these four fields |
| `PUT /api/v1/circles/{circleId}/members/me/profile` `{ "profile" }` | `204` – only `me`: there is no endpoint for someone else's profile |
| `POST /api/v1/invitations/account` `{ "token", "email" }` – **without a login** | `202`, empty – the same whether the account is new, the email already had one, or the link was already used for it; every dead link → `404 invitation_not_found`; Keycloak can't be reached → `503 service_unavailable`; a malformed email → `400` |

```mermaid
sequenceDiagram
    autonumber
    actor N as Invited person (Erik)
    participant W as linden-web
    participant A as linden-api + linden-core
    participant P as Postgres (linden)
    participant K as Keycloak

    N->>W: opens …/bifrost#token
    W->>W: reads the token, removes it from the address bar
    opt Erik has no account yet
        W->>A: POST /api/v1/invitations/account { token, email } – no login
        A->>P: mark "account requested" (one statement, committed – one account per link)
        A->>K: service account accounts: its own token (client credentials, kc-admin-api)
        A->>K: create the user – email, enabled, emailVerified: false (nothing else)
        A-->>W: 202 – the same answer if the email already had an account
        N->>K: logs in with a code from the email (the app sends the address, so no passkey page – §2.2)
    end
    W->>A: POST /api/v1/invitations/accept { token, profile } + JWT
    A->>P: find the open invitation by its fingerprint
    A->>P: lock the circle's row – already a member? then 409, nothing changed
    A->>P: claim the invitation in one statement – used_at = now()
    A->>P: membership (role member) + sealed profile
    A-->>W: 200 – the circle's id
    W->>A: GET /api/v1/circles/{circleId}/members
    A-->>W: the circle's real members (never from the link)
    W->>N: "You're now in Family – Anna, Lars, Mum" + "This isn't right – leave"
```

- **Two people with one link at the same moment:** the circle's lock puts them in a queue, and the one-statement claim
  (`… WHERE used_at IS NULL AND … AND expires_at > now()`) lets only one of them use the link – the other gets the
  same `404` as for a used link.
- **Membership is still written only in `circle/`:** `InvitationService` decides *whether* someone may join, then calls
  `CircleService.addMember` (`MANDATORY`, inside the same transaction); `addMember` refuses an existing member, so an
  owner can never be overwritten as a plain member.
- **The member list** is the circle's own data: the web app shows it right after joining, so a link edited to say
  *"Mum invites you"* can't hide who is really in the circle.
- **The account step writes no membership.** A mistyped email address gets an empty account, never a circle.
- **The mark is committed before Keycloak is asked**, in its own short transaction – no database connection waits on
  Keycloak, and a second request at that moment finds the link already marked. If Keycloak can't be reached, or the
  email already has an account, the mark is undone, so the link works for another try.
- **Only the Keycloak adapter talks to Keycloak** (`linden-app`, package `keycloak`, guarded by `ArchitectureTest`),
  through the core port `AccountProvisioning`: a new token per account, a 2 s connect and 5 s read timeout, and
  Keycloak's answers never travel in our exceptions (they could name the email).
- **The screen after joining shows the circle as it really is**, from the member list – the names in the link's `#`
  part are not verified, so they are never trusted.
- **Old rows are deleted** 7 days after use, expiry or cancellation.

Afterwards Erik's devices still have to join the circle's MLS group (KeyPackage → Welcome), as in
[encryption-flow.md](encryption-flow.md). Login gives him an account, not the keys.

---

## 5. Postgres: one server, two databases

**(proposal)** Locally, Keycloak and Linden share the existing Postgres 17 container, but each gets its
**own database and its own database user**:

| Database   | User       | Who creates the schema    | Who may connect  |
|------------|------------|---------------------------|------------------|
| `linden`   | `linden`   | Flyway (Spring Boot)      | Spring Boot only |
| `keycloak` | `keycloak` | Keycloak itself, on start | Keycloak only    |

Why separate:

- **Least privilege** – a bug in Linden cannot read passkeys or sessions, and Keycloak cannot touch circle data.
- Keycloak manages and migrates its own schema on upgrades; Flyway must never see it.
- Backups and restores can be done per database.
- Later they can move to two Postgres servers without changing any code.

---

## 6. Deleting an account

A user lives in two places, so deletion must cover both (`VISION.md` § 10):

1. `linden-core` removes the user's rows in the `linden` database (membership, own content, invitations).
2. `linden-api` deletes the Keycloak user through the Admin API.
3. The audit log records *that* an account was deleted – never its content.

Order and retry on partial failure are **(proposal)** – details in Phase 2.

---

## 7. Rules

- Keycloak is **identity only**. No circles, no membership, no content in Keycloak.
- The `sub` claim is the only link. Nothing else is copied from Keycloak to Postgres.
- Every request checks membership in Postgres, never from the token.
- Spring Boot never connects to the `keycloak` database.
- The web app keeps the login **only in the tab's session storage** and logs out completely – the tab first, then
  Keycloak.
- Keycloak is self-hosted (no US identity services). Its version is pinned, and Dependabot updates
  are merged promptly – only the latest release gets security fixes.
- Tokens, passwords and email addresses never appear in logs – nor invitation tokens or their fingerprints.

## Related

- ADR-0002 – Keycloak for identity only; circle membership in Postgres
- ADR-0009, ADR-0010 – invitations; joining only with *Accept* while logged in
- [encryption-flow.md](encryption-flow.md) – what happens after login: MLS groups and encrypted messages
- [RFC 7636 – PKCE](https://www.rfc-editor.org/rfc/rfc7636)
