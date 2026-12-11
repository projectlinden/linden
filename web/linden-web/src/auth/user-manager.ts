import { UserManager, WebStorageStateStore } from 'oidc-client-ts';
import type { LoginLibrary } from './auth-session';
import { leaveWithPost } from './leave-with-post';

/** Our client in Keycloak's realm `linden` – a public client with PKCE (keycloak/realm/linden-realm.json). */
const CLIENT_ID = 'linden-web';

/** Where Keycloak sends the browser back after the login – a route that only finishes it. */
export const CALLBACK_PATH = '/auth/callback';

/**
 * The login library, set up for this app (web app item 6, point 2; SEC-007 point 1).
 *
 * - Both of the library's stores – the logged-in user with its tokens, and the short-lived login state – are set to
 *   `sessionStorage` **explicitly**: one tab, gone when it closes, never `localStorage` (which never expires and the
 *   next person on a shared tablet would inherit). The library's own default for the login state is `localStorage`.
 * - `scope: 'openid'` only – no email, name or roles in the tokens (SEC-004).
 * - Renewal with the refresh token; no session iframe (`monitorSession: false`) – the CSP forbids frames.
 */
export function createUserManager(issuer: string, origin: string, storage: Storage): UserManager {
  const store = new WebStorageStateStore({ store: storage });
  return new UserManager({
    authority: issuer,
    client_id: CLIENT_ID,
    redirect_uri: `${origin}${CALLBACK_PATH}`,
    post_logout_redirect_uri: `${origin}/`,
    response_type: 'code',
    scope: 'openid',
    userStore: store,
    stateStore: store,
    automaticSilentRenew: true,
    monitorSession: false,
  });
}

/** The app's one login library – Keycloak's address from the build, this tab's `sessionStorage`. */
export function userManagerForThisTab(): UserManager {
  const issuer = import.meta.env.VITE_OIDC_ISSUER;
  if (issuer === undefined) {
    throw new Error('This build has no VITE_OIDC_ISSUER – the login cannot start.');
  }
  return createUserManager(issuer, window.location.origin, window.sessionStorage);
}

/** Connects the library to the session's narrow `LoginLibrary` – the logout goes by POST, never `signoutRedirect`. */
export function loginLibraryFor(userManager: UserManager, origin: string): LoginLibrary {
  return {
    getUser: () => userManager.getUser(),
    signinSilent: () => userManager.signinSilent(),
    signinRedirect: (args) => userManager.signinRedirect(args),
    signinRedirectCallback: () => userManager.signinRedirectCallback(),
    removeUser: () => userManager.removeUser(),
    clearStaleState: () => userManager.clearStaleState(),
    endSessionAddress: async () => {
      const address = await userManager.metadataService.getEndSessionEndpoint();
      if (address === undefined) {
        throw new Error('Keycloak publishes no end-session address – the logout cannot finish.');
      }
      return address;
    },
    leaveWithPost,
    clientId: CLIENT_ID,
    afterLogoutAddress: `${origin}/`,
    events: userManager.events,
  };
}

/** The app's login library for this tab. */
export function loginLibraryForThisTab(): LoginLibrary {
  return loginLibraryFor(userManagerForThisTab(), window.location.origin);
}
