import { useState } from 'react';
import { Navigate } from 'react-router';
import { useAuth } from '../auth/auth-context';
import { useLock } from '../lock/lock-context';
import styles from './FrontDoor.module.css';
import { AppLockup } from '../ui/AppLockup/AppLockup';
import { AvatarCluster, type ClusterPerson } from '../ui/AvatarCluster/AvatarCluster';
import { InfoBox } from '../ui/InfoBox/InfoBox';
import { Button } from '../ui/Button/Button';
import { Footer } from '../ui/Footer/Footer';

/** Made-up people for the cluster (UX-016) – decoration, never real members. */
const FRONT_DOOR_PEOPLE: readonly ClusterPerson[] = [
  { initials: 'AJ', colour: 'cloudberry' },
  { initials: 'EH', colour: 'fjord' },
  { initials: 'L', colour: 'moss' },
  { initials: 'M', colour: 'lingonberry' },
  { initials: 'IK', colour: 'sea' },
];

/** The front door at `/` – for now only what the login flow needs. */
export function FrontDoor() {
  const { state, login, retryLogout } = useAuth();
  const lock = useLock();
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
      <div className={styles.door}>
        <div className={styles.top}>
          <header className={styles.welcome}>
            <AppLockup />
            <h1 className={styles.slogan}>A calm, private place for the people you actually know.</h1>
            <div className={styles.people}>
              <AvatarCluster people={FRONT_DOOR_PEOPLE} />
            </div>
          </header>
        </div>
        <div className={styles.entry}>
          <div className={styles.promise}>
            {lock.isReal ? (
              <InfoBox icon="lock">
                Only the people in your kreds can see what you share. Not us, not anyone else.
              </InfoBox>
            ) : (
              <InfoBox icon="info">This is a test version. Please don&apos;t share anything private yet.</InfoBox>
            )}
          </div>
          <div className={styles.login}>
            <Button onClick={startLogin}>Log in</Button>
            {unreachable && (
              <p className={styles.line} role="alert">
                We can&apos;t be reached right now. Try again in a moment.
              </p>
            )}
            {state.note === 'expired' && (
              <p className={styles.line} role="status">
                You&apos;ve been logged out. Log in again – nothing you wrote is lost.
              </p>
            )}
            {state.note === 'logout-unfinished' && (
              <>
                <p className={styles.line} role="status">
                  <strong>You&apos;re logged out.</strong> We couldn&apos;t reach the server just now. Try again in a
                  moment.
                </p>
                <Button variant="quiet" onClick={tryLogoutAgain}>
                  Try again
                </Button>
              </>
            )}
            <p className={styles.hint}>Got an invitation? Open the link from the message you were sent.</p>
          </div>
        </div>
        <div className={styles.footer}>
          <Footer />
        </div>
      </div>
    </main>
  );
}
