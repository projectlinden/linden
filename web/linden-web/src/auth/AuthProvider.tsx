import { type ReactNode, useMemo, useSyncExternalStore } from 'react';
import { AuthContext } from './auth-context';
import type { AuthSession } from './session/auth-types';

interface AuthProviderProps {
  readonly session: AuthSession;
  readonly children: ReactNode;
}

/** Hands the login session's state to every screen; renders again whenever the state changes. */
export function AuthProvider({ session, children }: AuthProviderProps) {
  const state = useSyncExternalStore(session.subscribe, session.getSnapshot);
  const auth = useMemo(
    () => ({
      state,
      login: session.login,
      finishLogin: session.finishLogin,
      logout: session.logout,
      retryLogout: session.retryLogout,
    }),
    [state, session],
  );
  return <AuthContext value={auth}>{children}</AuthContext>;
}
