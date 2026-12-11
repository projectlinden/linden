import { useState } from 'react';
import { Navigate } from 'react-router';
import { useAuth } from '../auth/auth-context';
import styles from '../App.module.css';

/** The front door at `/` – for now only what the login flow needs. */
export function FrontDoor() {
  const { state, login, retryLogout } = useAuth();
  const [unreachable, setUnreachable] = useState(false);

  function startLogin(): void {
    setUnreachable(false);
    void login().catch(() => {
      setUnreachable(true); // Keycloak can't be reached – the browser stays here
    });
  }

  function tryLogoutAgain(): void {
    void retryLogout().catch(() => undefined); // still unreachable – the line stays and already says so
  }

  if (state.status === 'starting') {
    return null;
  }
  if (state.status === 'logged-in') {
    return <Navigate to="/stuen" replace />;
  }
  return (
    <main className={styles.page}>
      {state.note === 'expired' && (
        <p role="status">You&apos;ve been logged out. Log in again – nothing you wrote is lost.</p>
      )}
      <button type="button" onClick={startLogin}>
        Log in
      </button>
      {state.note === 'logout-unfinished' && (
        <p role="status">
          <strong>You&apos;re logged out.</strong> We couldn&apos;t reach the server just now. Try again in a moment.{' '}
          <button type="button" onClick={tryLogoutAgain}>
            Try again
          </button>
        </p>
      )}
      {unreachable && <p role="alert">We can&apos;t be reached right now. Try again in a moment.</p>}
    </main>
  );
}
