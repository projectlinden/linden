import { StrictMode } from 'react';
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
    root.render(
      <StrictMode>
        <LockContext value={lock}>
          <AuthProvider session={session}>
            <TestBanner />
            <RouterProvider router={router} />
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
