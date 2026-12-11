import { useEffect, useState } from 'react';
import { useNavigate } from 'react-router';
import { useAuth } from '../auth/auth-context';
import { calmDots, CalmPage } from '../components/CalmPage/CalmPage';
import { Button } from '../components/Button/Button';

/** Where Keycloak sends the browser back: finish the login, then on to Stuen – the code leaves the address bar. */
export function LoginCallback() {
  const { finishLogin, login } = useAuth();
  const navigate = useNavigate();
  const [failed, setFailed] = useState(false);
  const [unreachable, setUnreachable] = useState(false);
  const [slow, setSlow] = useState(false);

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

  useEffect(() => {
    const timer = setTimeout(() => {
      setSlow(true); // a fast login never shows the dots – no flicker
    }, 1000);
    return () => {
      clearTimeout(timer);
    };
  }, []);

  function startLogin(): void {
    setUnreachable(false);
    void login().catch(() => {
      setUnreachable(true); // Keycloak can't be reached – the browser stays here
    });
  }

  if (failed) {
    return (
      <CalmPage
        action={
          <>
            <Button onClick={startLogin}>Log in</Button>
            {unreachable && <p role="alert">We can&apos;t be reached right now. Try again in a moment.</p>}
          </>
        }
      >
        <h1>Let&apos;s try that again</h1>
        <p>Logging in was interrupted. Nothing is lost.</p>
      </CalmPage>
    );
  }
  return (
    <CalmPage>
      <p role="status">Logging in…</p>
      {slow && (
        <span className={calmDots} aria-hidden="true">
          <span />
          <span />
          <span />
        </span>
      )}
    </CalmPage>
  );
}
