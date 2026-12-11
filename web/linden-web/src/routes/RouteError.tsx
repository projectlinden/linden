import { isRouteErrorResponse, Link, useRouteError } from 'react-router';
import styles from '../App.module.css';

/** Shown instead of any screen that crashed, and for unknown addresses (UX-002; ENGINEERING.md § 7). */
export function RouteError() {
  const error = useRouteError();

  if (isRouteErrorResponse(error) && error.status === 404) {
    return (
      <main className={styles.page}>
        <h1>There&apos;s nothing here</h1>
        <p>The link may be incomplete or out of date.</p>
        <Link to="/" replace>
          Go to the start
        </Link>
      </main>
    );
  }
  return (
    <main className={styles.page}>
      <p role="alert">Something went wrong on our side. Try again in a moment.</p>
      <button
        type="button"
        onClick={() => {
          window.location.reload();
        }}
      >
        Try again
      </button>
    </main>
  );
}
