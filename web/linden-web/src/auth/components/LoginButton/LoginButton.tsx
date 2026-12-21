import { Button } from '../../../ui/Button/Button';
import styles from './LoginButton.module.css';
import { useStartLogin } from '../../hooks/use-start-login';

/** Log in – and, when Keycloak can't be reached, the line that says so right below it (UX-011). */
export function LoginButton() {
  const { startLogin, isUnreachable } = useStartLogin();
  return (
    <>
      <Button onClick={startLogin}>Log in</Button>
      {isUnreachable && (
        <p className={styles.unreachable} role="alert">
          We can&apos;t be reached right now. Try again in a moment.
        </p>
      )}
    </>
  );
}
