import { useEffect, useState } from 'react';
import { useNavigate } from 'react-router';
import { useAuth } from '../auth/auth-context';
import styles from '../App.module.css';

/** Where Keycloak sends the browser back: finish the login, then on to Stuen – the code leaves the address bar. */
export function LoginCallback() {
  const { finishLogin, login } = useAuth();
  const navigate = useNavigate();
  const [failed, setFailed] = useState(false);
  const [unreachable, setUnreachable] = useState(false);

  useEffect(() => {
    void finishLogin().then(
      () => {
        void navigate('/stuen', { replace: true });
      },
      () => {
        setFailed(true); // never logged – the error may carry Keycloak's answer
      },
    );
  }, [finishLogin, navigate]);

  function startLogin(): void {
    setUnreachable(false);
    void login().catch(() => {
      setUnreachable(true); // Keycloak can't be reached – the browser stays here
    });
  }

  if (failed) {
    return (
      <main className={styles.page}>
        <h1>Let&apos;s try that again</h1>
        <p>Logging in was interrupted. Nothing is lost.</p>
        <button type="button" onClick={startLogin}>
          Log in
        </button>
        {unreachable && <p role="alert">We can&apos;t be reached right now. Try again in a moment.</p>}
      </main>
    );
  }
  return (
    <main className={styles.page}>
      <p role="status">Logging in…</p>
    </main>
  );
}
