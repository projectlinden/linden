import type { User } from 'oidc-client-ts';

/** The login's shapes – what the screens may know, and the narrow parts of the library we use. */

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
