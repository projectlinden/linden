import { createContext, useContext } from 'react';
import type { AuthState } from './session/auth-types';

export interface Auth {
  readonly state: AuthState;
  /** Off to Keycloak's login page – rejects if Keycloak can't be reached. */
  readonly login: () => Promise<void>;
  /** On /auth/callback only – rejects if the login can't be finished. */
  readonly finishLogin: () => Promise<void>;
  /** Logs out completely – rejects if Keycloak can't be reached (this tab is logged out anyway). */
  readonly logout: () => Promise<void>;
  /** "Try again" on the front door after an unconfirmed logout – rejects while Keycloak still can't be reached. */
  readonly retryLogout: () => Promise<void>;
}

/** The login of this tab – set once in main.tsx (AuthProvider), read by every screen that needs it. */
export const AuthContext = createContext<Auth | null>(null);

export function useAuth(): Auth {
  const auth = useContext(AuthContext);
  if (auth === null) {
    throw new Error('useAuth() is used outside <AuthProvider> – see main.tsx.');
  }
  return auth;
}
