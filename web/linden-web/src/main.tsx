import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import { RouterProvider } from 'react-router/dom';
import './styles/base.css';
import { AppProviders } from './app/AppProviders';
import { createAppServices } from './app/create-app-services';
import { loadLock, NoLockError } from './lock/lock';
import { NoLock } from './pages/NoLock/NoLock';
import { router } from './router/router';
import { TestBanner } from './lock/components/TestBanner/TestBanner';

const rootElement = document.getElementById('root');
if (rootElement === null) {
  throw new Error('index.html has no element with id "root" – the app has nowhere to render.');
}
const root = createRoot(rootElement);

void loadLock().then(
  (lock) => {
    const services = createAppServices();
    root.render(
      <StrictMode>
        <AppProviders lock={lock} services={services}>
          <TestBanner />
          <RouterProvider router={router} />
        </AppProviders>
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
