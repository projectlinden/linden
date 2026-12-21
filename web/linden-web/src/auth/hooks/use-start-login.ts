import { useState } from 'react';
import { useAuth } from '../auth-context';

export interface StartLogin {
  /** Off to Keycloak's login page. */
  readonly startLogin: () => void;
  /** True when the last try couldn't reach Keycloak – the browser stayed on this page. */
  readonly isUnreachable: boolean;
}

/** Starting the login from any screen – the one place that knows what happens when Keycloak can't be reached. */
export function useStartLogin(): StartLogin {
  const { login } = useAuth();
  const [isUnreachable, setIsUnreachable] = useState(false);

  function startLogin(): void {
    setIsUnreachable(false);
    void login().catch(() => {
      setIsUnreachable(true);
    });
  }

  return { startLogin, isUnreachable };
}
