import type { QueryClient } from '@tanstack/react-query';
import { createApiClient, type ApiClient } from '../api/api-client';
import { createQueryClient } from '../api/query-client';
import { createAuthSession } from '../auth/session/auth-session';
import type { AuthSession } from '../auth/session/auth-types';
import { logoutFlagForThisDevice } from '../auth/session/logout-flag';
import { loginLibraryForThisTab } from '../auth/session/user-manager';

/** The long-lived parts of the app – created once per tab, outside React, and handed to the screens by AppProviders. */
export interface AppServices {
  readonly session: AuthSession;
  readonly api: ApiClient;
  readonly queryClient: QueryClient;
}

const API_TIMEOUT_MS = 15_000;

/** Creates the login session, the API client and the query client, and wires them to each other. */
export function createAppServices(): AppServices {
  const session = createAuthSession(loginLibraryForThisTab(), logoutFlagForThisDevice());
  void session.start();
  window.addEventListener('online', () => {
    void session.renewIfExpired();
  });

  const api = createApiClient(session, {
    fetch: window.fetch.bind(window),
    origin: window.location.origin,
    isOnline: () => navigator.onLine,
    timeoutMs: API_TIMEOUT_MS,
  });

  const queryClient = createQueryClient(() => {
    void session.endAfterRefusal();
  });

  // Logged out → the cached answers of this person leave memory too – the next person on this tab sees nothing of them.
  session.subscribe(() => {
    if (session.getSnapshot().status === 'logged-out') {
      queryClient.clear();
    }
  });

  return { session, api, queryClient };
}
