import { PayloadFormat } from 'linden-crypto';
import { useQuery } from '@tanstack/react-query';
import { useApi } from '../../api/api-context';
import { ApiError } from '../../api/api-error';
import { failureMessage } from '../../api/failure-message';
import { useAuth } from '../../auth/auth-context';
import styles from './Home.module.css';

interface Me {
  readonly userId: string;
}

/** Stuen – the home feed. For now the placeholder: asks the API who you are, and a temporary Log out. */
export function Home() {
  const { logout } = useAuth();

  const api = useApi();
  const me = useQuery({
    queryKey: ['me'],
    queryFn: ({ signal }) => api.request<Me>('/api/v1/me', { signal }),
  });

  function messageFor(error: Error): string {
    return error instanceof ApiError
      ? failureMessage(error.failure).text
      : 'Something went wrong on our side. Try again in a moment.';
  }

  return (
    <main className={styles.page}>
      <h1 className={styles.title}>Skeleton</h1>
      <p className={styles.muted}>The fake lock writes format byte {PayloadFormat.FakeLock}.</p>
      {me.isPending && me.failureReason === null && <p className={styles.muted}>Asking the API who you are …</p>}
      {me.isPending && me.failureReason !== null && <p className={styles.muted}>{messageFor(me.failureReason)}</p>}
      {me.isSuccess && <p className={styles.muted}>The API knows you: {me.data.userId}</p>}
      {me.isError && <p className={styles.muted}>{messageFor(me.error)}</p>}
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
