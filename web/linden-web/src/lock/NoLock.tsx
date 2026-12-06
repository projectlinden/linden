import styles from '../App.module.css';

/** Shown instead of the app when a build has no lock (web app item 5, point 3). Working text – UX-010. */
export function NoLock() {
  return (
    <main className={styles.page}>
      <h1 className={styles.title}>This build has no encryption yet</h1>
      <p className={styles.muted}>For testing, use npm run dev or npm run build:fake-lock.</p>
    </main>
  );
}
