import { createContext, useContext } from 'react';
import type { CircleLock } from 'linden-crypto';

/** The lock this build was started with – set once in main.tsx, read by every screen that seals or opens. */
export const LockContext = createContext<CircleLock | null>(null);

export function useLock(): CircleLock {
  const lock = useContext(LockContext);
  if (lock === null) {
    throw new Error('useLock() is used outside <LockContext> – see main.tsx.');
  }
  return lock;
}
