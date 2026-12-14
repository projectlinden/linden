import { MutationCache, QueryCache, QueryClient } from '@tanstack/react-query';
import { ApiError } from './api-error';

/** UX-008: the longest pause between two quiet tries – at most once a minute, no battery drain. */
const LONGEST_PAUSE_MS = 60_000;

/**
 * UX-008: reading (Stuen, member lists) tries again by itself, quietly – but only where trying again can help. A `4xx`
 * stays a `4xx` (`401` is handled once by the API client, `403` / `404` explain themselves), and an error that is not
 * an {@link ApiError} is a bug in our code, not the network.
 */
export function shouldTryReadingAgain(error: unknown): boolean {
  if (!(error instanceof ApiError)) {
    return false;
  }
  const { failure } = error;
  switch (failure.kind) {
    case 'offline':
    case 'timeout':
    case 'unreachable':
      return true;
    case 'logged-out':
      return false;
    case 'problem':
      return failure.status >= 500;
  }
}

/** Growing pauses: 2 s, 4 s, 8 s … then once a minute. */
export function pauseBeforeTry(attempt: number): number {
  return Math.min(1000 * 2 ** (attempt + 1), LONGEST_PAUSE_MS);
}

/**
 * The cache for server data – **memory only** (ADR-0011): no persister, so nothing from the API ever reaches browser
 * storage. `onLoggedOut` runs when the API refuses even a renewed token.
 */
export function createQueryClient(onLoggedOut: () => void): QueryClient {
  function whenLoggedOut(error: unknown): void {
    if (error instanceof ApiError && error.failure.kind === 'logged-out') {
      onLoggedOut();
    }
  }
  return new QueryClient({
    queryCache: new QueryCache({ onError: whenLoggedOut }),
    mutationCache: new MutationCache({ onError: whenLoggedOut }),
    defaultOptions: {
      // Offline, TanStack Query waits (its "online" network mode) and tries again when the connection is back.
      queries: { retry: (_count, error) => shouldTryReadingAgain(error), retryDelay: pauseBeforeTry },
      // Sending (a glimt, a new kreds, Accept): never repeated on its own – UX-008's one try when back online is
      // TanStack Query's paused mutation; after that the screen shows "didn't send" with Try again.
      mutations: { retry: false },
    },
  });
}
