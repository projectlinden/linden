import { PayloadFormat } from 'linden-crypto';
import { useAuth } from './auth/auth-context';
import styles from './App.module.css';

export function App() {
  const { logout } = useAuth();
  return (
    <main className={styles.page}>
      <h1 className={styles.title}>Skeleton</h1>
      <p className={styles.muted}>The fake lock writes format byte {PayloadFormat.FakeLock}.</p>
      <p className={styles.info}>Æ Ø Å · Ä Ö · Þ Ð – 400, 600 and 700 come from one font file.</p>
      <button
        type="button"
        onClick={() => {
          void logout();
        }}
      >
        Log out
      </button>
    </main>
  );
}
