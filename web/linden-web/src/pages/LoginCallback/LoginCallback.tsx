import { useEffect, useState } from 'react';
import { useNavigate } from 'react-router';
import { useAuth } from '../../auth/auth-context';
import { calmDots, CalmPage } from '../../ui/CalmPage/CalmPage';
import { LoginButton } from '../../auth/components/LoginButton/LoginButton';

/** Where Keycloak sends the browser back: finish the login, then on to Stuen – the code leaves the address bar. */
export function LoginCallback() {
  const { finishLogin } = useAuth();
  const navigate = useNavigate();
  const [failed, setFailed] = useState(false);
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

  if (failed) {
    return (
      <CalmPage action={<LoginButton />}>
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
