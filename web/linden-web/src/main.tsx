import { StrictMode } from 'react';
import { QueryClientProvider } from '@tanstack/react-query';
import { createRoot } from 'react-dom/client';
import './styles/base.css';
import { RouterProvider } from 'react-router/dom';
import { router } from './routes/router';
import { loadLock, NoLockError } from './lock/lock';
import { LockContext } from './lock/lock-context';
import { NoLock } from './lock/NoLock';
import { TestBanner } from './components/TestBanner/TestBanner';
import { logoutFlagForThisDevice } from './auth/logout-flag';
import { AuthProvider } from './auth/AuthProvider';
import { createAuthSession } from './auth/auth-session';
import { loginLibraryForThisTab } from './auth/user-manager';
import { createApiClient } from './api/api-client';
import { ApiContext } from './api/api-context';
import { createQueryClient } from './api/query-client';

const rootElement = document.getElementById('root');
if (rootElement === null) {
  throw new Error('index.html has no element with id "root" – the app has nowhere to render.');
}
const root = createRoot(rootElement);

void loadLock().then(
  (lock) => {
    const session = createAuthSession(loginLibraryForThisTab(), logoutFlagForThisDevice());
    void session.start();
    window.addEventListener('online', () => {
      void session.renewIfExpired();
    });

    const api = createApiClient(session, {
      fetch: window.fetch.bind(window),
      origin: window.location.origin,
      isOnline: () => navigator.onLine,
      timeoutMs: 15_000,
    });

    const queryClient = createQueryClient(() => {
      void session.endAfterRefusal();
    });

    // Logged out → the cached answers of this person leave memory too – the next person on this tab sees nothing of them.
    session.subscribe(() => {
      if (session.getSnapshot().status === 'logged-out') {
        queryClient.clear();
      }
    });
    root.render(
      <StrictMode>
        <LockContext value={lock}>
          <AuthProvider session={session}>
            <QueryClientProvider client={queryClient}>
              <ApiContext value={api}>
                <TestBanner />
                <RouterProvider router={router} />
              </ApiContext>
            </QueryClientProvider>
          </AuthProvider>
        </LockContext>
      </StrictMode>,
    );
  },
  (error: unknown) => {
    if (!(error instanceof NoLockError)) {
      throw error;
    }
    root.render(
      <StrictMode>
        <NoLock />
      </StrictMode>,
    );
  },
);
