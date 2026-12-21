import type { ReactNode } from 'react';
import { QueryClientProvider } from '@tanstack/react-query';
import type { CircleLock } from 'linden-crypto';
import { ApiContext } from '../api/api-context';
import { AuthProvider } from '../auth/AuthProvider';
import { LockContext } from '../lock/lock-context';
import type { AppServices } from './create-app-services';
import { QueryDevtools } from './QueryDevtools';

interface AppProvidersProps {
  readonly lock: CircleLock;
  readonly services: AppServices;
  readonly children: ReactNode;
}

/** Hands the lock, the login, the query cache and the API client to every screen below it (and, in development, the query devtools). */
export function AppProviders({ lock, services, children }: AppProvidersProps) {
  return (
    <LockContext value={lock}>
      <AuthProvider session={services.session}>
        <QueryClientProvider client={services.queryClient}>
          <ApiContext value={services.api}>{children}</ApiContext>
          <QueryDevtools />
        </QueryClientProvider>
      </AuthProvider>
    </LockContext>
  );
}
