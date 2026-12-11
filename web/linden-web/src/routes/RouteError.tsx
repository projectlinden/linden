import { isRouteErrorResponse, Link, useRouteError } from 'react-router';
import styles from '../App.module.css';

/** Shown instead of any screen that crashed, and for unknown addresses (UX-002; ENGINEERING.md § 7). */
export function RouteError() {
  const error = useRouteError();

  if (isRouteErrorResponse(error) && error.status === 404) {
    return (
      <main className={styles.page}>
        <p role="alert">This page doesn&apos;t exist.</p>
        <Link to="/" replace>
          Back to the start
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
