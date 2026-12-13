import { ErrorResponse, type User } from 'oidc-client-ts';
import type { LogoutFlag } from './logout-flag';

/** Which line the front door shows after being logged out. */
export type LoggedOutNote = 'none' | 'expired' | 'logout-unfinished';

/**
 * What the screens may know about the person – only what a screen shows, never a name: a name is shown only from a
 * sealed profile (UX-013), never from Keycloak (security review of web app item 6, 2026-12-09, option A).
 */
export interface LoggedInPerson {
  /** For *"Logged in as e…@example.com"* on *You* – from the ID token (SEC-004: the email lives only there). */
  readonly email: string | undefined;
}

/** What the screens need to know about the login – never the tokens, never the ID token's other claims. */
export type AuthState =
  | { readonly status: 'starting' }
  | { readonly status: 'logged-out'; readonly note: LoggedOutNote }
  | { readonly status: 'logged-in'; readonly person: LoggedInPerson };

/** The parts of oidc-client-ts's `UserManager` we use – narrow, so a test can fake them. */
export interface LoginLibrary {
  getUser(): Promise<User | null>;
  signinSilent(): Promise<User | null>;
  /** `prompt: 'login'` makes Keycloak ask for the password or passkey even if its own session cookie is still there. */
  signinRedirect(args: { prompt?: 'login' }): Promise<void>;
  signinRedirectCallback(): Promise<User>;
  removeUser(): Promise<void>;
  clearStaleState(): Promise<void>;
  /** Keycloak's end-session address, from its published settings – rejects if Keycloak can't be reached. */
  endSessionAddress(): Promise<string>;
  /** Leaves the app with a POST (`leave-with-post.ts`) – the only way the logout talks to Keycloak. */
  leaveWithPost(action: string, fields: Readonly<Record<string, string>>): void;
  readonly clientId: string;
  /** Where Keycloak sends the browser after the logout – the front door. */
  readonly afterLogoutAddress: string;
  events: {
    addUserLoaded(callback: (user: User) => void): () => void;
    addAccessTokenExpired(callback: () => void): () => void;
    addSilentRenewError(callback: (error: Error) => void): () => void;
  };
}

export interface AuthSession {
  /** Reads this tab's login and starts listening. */
  start(): Promise<void>;
  /** Stops listening (the provider unmounts). */
  stop(): void;
  /** For React's `useSyncExternalStore` – properties, not methods, so they can be handed on unbound. */
  readonly subscribe: (listener: () => void) => () => void;
  readonly getSnapshot: () => AuthState;
  /** Off to Keycloak's login page. */
  readonly login: () => Promise<void>;
  /** On /auth/callback: swaps the code for the tokens – once per page load, however often React asks. */
  readonly finishLogin: () => Promise<void>;
  /** Logs out completely: this tab forgets the login, then Keycloak ends its session (SEC-007 point 2). */
  readonly logout: () => Promise<void>;
  /** "Try again" after an unconfirmed logout – without the ID token, which is gone, so Keycloak asks once (decided 2026-12-10). */
  readonly retryLogout: () => Promise<void>;
  /** Back online: if the token ran out while we were offline, try once more. */
  renewIfExpired(): Promise<void>;
  /**
   * The access token for our own API – only the API client asks for it (`src/api/api-client.ts`); it never enters the
   * screens' state (SEC-007).
   */
  readonly accessToken: () => string | undefined;
  /** The API refused the token (`401`): renew once – one renewal at a time, logged out only if Keycloak says no. */
  readonly renewAfterRefusal: () => Promise<void>;
  /** The API refused even a renewed token: this tab forgets the login, and the front door says so (UX-011's `401`). */
  readonly endAfterRefusal: () => Promise<void>;
}

/**
 * Keycloak's error codes that mean "busy for a moment", not "the login is over" – the login is kept and renewed later.
 * Every other code ends the login, including codes we don't know yet (decided with the security chat, 2026-12-09).
 */
const TEMPORARY_KEYCLOAK_ERRORS: ReadonlySet<string> = new Set(['temporarily_unavailable', 'server_error']);

/**
 * The login session (web app item 6; UX-011; SEC-007 – decided by the user 2026-12-08, option A):
 * you are logged out **only when Keycloak says no** – never because of a lost connection.
 *
 * - The token ran out without a renewal (a reload, a laptop waking up): try **one** renewal with the refresh token.
 * - Keycloak refused the renewal (`invalid_grant`, `invalid_client`, `unauthorized_client` or an unknown code): remove
 *   the user from this tab and show the front door with *"You've been logged out …"* (`expired: true`).
 * - Anything else (no network, Keycloak unreachable or busy, a timeout): stay logged in; try again later.
 */
export function createAuthSession(library: LoginLibrary, logoutFlag: LogoutFlag): AuthSession {
  let state: AuthState = { status: 'starting' };
  /** The library's user, with its tokens – kept inside the session; the screens only get `person`. */
  let currentUser: User | null = null;
  const listeners = new Set<() => void>();
  let renewal: Promise<void> | undefined;
  let finishing: Promise<void> | undefined;
  let removers: (() => void)[] = [];

  function setState(next: AuthState): void {
    if (next.status !== 'logged-in') {
      currentUser = null;
    }
    state = next;
    for (const listener of listeners) {
      listener();
    }
  }

  function setLoggedIn(user: User): void {
    currentUser = user;
    setState({ status: 'logged-in', person: { email: user.profile.email } });
  }

  async function handleRenewalError(error: unknown): Promise<void> {
    if (!(error instanceof ErrorResponse) || TEMPORARY_KEYCLOAK_ERRORS.has(String(error.error))) {
      return; // no network, or Keycloak busy for a moment – keep the login; the next renewal or `online` tries again
    }
    try {
      await library.removeUser();
    } finally {
      setState({ status: 'logged-out', note: 'expired' });
    }
  }

  /** One renewal at a time – the library's own events and ours may ask at the same moment. */
  function renewOnce(): Promise<void> {
    renewal ??= library
      .signinSilent()
      .then(() => undefined, handleRenewalError) // success: the library's userLoaded event sets the state
      .finally(() => {
        renewal = undefined;
      });
    return renewal;
  }

  return {
    async start() {
      removers = [
        library.events.addUserLoaded((user) => {
          setLoggedIn(user);
        }),
        library.events.addAccessTokenExpired(() => {
          void renewOnce();
        }),
        library.events.addSilentRenewError((error) => {
          void handleRenewalError(error);
        }),
      ];

      // half-finished logins (their PKCE secret) and logouts older than 15 minutes – harmless, but not kept
      void library.clearStaleState().catch(() => undefined);
      let user: User | null;
      try {
        user = await library.getUser();
      } catch {
        // the stored login can't be read (damaged) – clean it away and start logged out
        await library.removeUser();
        setState({ status: 'logged-out', note: 'none' });
        return;
      }
      if (user === null) {
        setState({ status: 'logged-out', note: 'none' });
        return;
      }
      setLoggedIn(user);
      if (user.expired === true) {
        await renewOnce();
      }
    },

    stop() {
      for (const remove of removers) {
        remove();
      }
      removers = [];
    },

    subscribe(listener) {
      listeners.add(listener);
      return () => listeners.delete(listener);
    },

    getSnapshot: () => state,

    login: () => library.signinRedirect(logoutFlag.isSet() ? { prompt: 'login' } : {}),

    finishLogin: () => {
      // never reset: the code in the address works only once (StrictMode runs effects twice in development)
      finishing ??= library.signinRedirectCallback().then(() => {
        logoutFlag.clear(); // only after success: Keycloak has just seen a fresh login
      });
      return finishing;
    },

    logout: async () => {
      // first of all: whatever fails later – even after the page has left – the next login asks for the password
      logoutFlag.set();
      // the ID token – Keycloak needs it to end the session without asking "Do you want to log out?"
      const user = await library.getUser().catch(() => null);
      // carries nothing about the person; no answer means this logout can't reach Keycloak
      const action = await library.endSessionAddress().catch(() => undefined);
      try {
        await library.removeUser(); // this tab forgets the login – always, reachable or not (SEC-007)
      } finally {
        setState({ status: 'logged-out', note: action === undefined ? 'logout-unfinished' : 'none' });
      }
      if (action === undefined) {
        return;
      }
      // a POST, never an address: the ID token stays out of the history and the access logs
      library.leaveWithPost(action, {
        client_id: library.clientId,
        post_logout_redirect_uri: library.afterLogoutAddress,
        ...(user?.id_token === undefined ? {} : { id_token_hint: user.id_token }),
      });
    },

    retryLogout: async () => {
      const action = await library.endSessionAddress(); // rejects while Keycloak still can't be reached
      library.leaveWithPost(action, {
        client_id: library.clientId,
        post_logout_redirect_uri: library.afterLogoutAddress,
      });
    },

    async renewIfExpired() {
      if (currentUser?.expired === true) {
        await renewOnce();
      }
    },

    accessToken: () => currentUser?.access_token,

    renewAfterRefusal: () => renewOnce(),

    endAfterRefusal: async () => {
      try {
        await library.removeUser(); // the tokens leave the tab
      } finally {
        setState({ status: 'logged-out', note: 'expired' });
      }
    },
  };
}
