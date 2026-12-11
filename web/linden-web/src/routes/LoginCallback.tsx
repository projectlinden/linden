import { useEffect, useState } from 'react';
import { Link, useNavigate } from 'react-router';
import { useAuth } from '../auth/auth-context';
import styles from '../App.module.css';

/** Where Keycloak sends the browser back: finish the login, then on to Stuen – the code leaves the address bar. */
export function LoginCallback() {
  const { finishLogin } = useAuth();
  const navigate = useNavigate();
  const [failed, setFailed] = useState(false);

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

  if (failed) {
    return (
      <main className={styles.page}>
        <p role="alert">That login didn&apos;t finish. Please try again.</p>
        <Link to="/" replace>
          Back to the front door
        </Link>
      </main>
    );
  }
  return (
    <main className={styles.page}>
      <p role="status">Logging in…</p>
    </main>
  );
}
