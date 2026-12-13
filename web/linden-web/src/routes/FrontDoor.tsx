import {useState} from 'react';
import {Navigate} from 'react-router';
import {useAuth} from '../auth/auth-context';
import {Button} from '../components/Button/Button';
import {InfoBox} from '../components/InfoBox/InfoBox';
import {useLock} from '../lock/lock-context';
import {AppIcon} from '../components/AppIcon/AppIcon';
import {AppWordmark} from '../components/AppWordmark/AppWordmark';
import styles from './FrontDoor.module.css';

/** The front door at `/` – for now only what the login flow needs. */
export function FrontDoor() {
    const {state, login, retryLogout} = useAuth();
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
        return <Navigate to="/stuen" replace/>;
    }

    return (
        <main className={styles.door}>
            <div className={styles.top}>
                <div className={styles.logo}>
                    <AppIcon decorative/>
                    <AppWordmark/>
                </div>
                <h1 className={styles.slogan}>A calm, private place for the people you actually know.</h1>
                <div className={styles.box}>
                    {lock.isReal ? (
                        <InfoBox icon="lock">
                            Only the people in your kreds can see what you share. Not us, not anyone else.
                        </InfoBox>
                    ) : (
                        <InfoBox icon="info">This is a test version. Please don&apos;t share anything private
                            yet.</InfoBox>
                    )}
                </div>
            </div>
            <div className={styles.bottom}>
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
                            <strong>You&apos;re logged out.</strong> We couldn&apos;t reach the server just now. Try
                            again in a
                            moment.
                        </p>
                        <Button variant="quiet" onClick={tryLogoutAgain}>
                            Try again
                        </Button>
                    </>
                )}
                <p className={styles.hint}>Got an invitation? Open the link from the message you were sent.</p>
                <p className={styles.made}>MADE IN THE NORDICS</p>
            </div>
        </main>
    );
}
