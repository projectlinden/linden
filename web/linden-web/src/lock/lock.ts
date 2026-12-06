import type { CircleLock } from 'linden-crypto';

/** This build has no lock – the plain production build until the real lock arrives (web app item 5, point 3). */
export class NoLockError extends Error {
  override readonly name = 'NoLockError';

  constructor() {
    super('This build has no encryption yet');
  }
}

/**
 * Loads the lock this build was made with – the one place that chooses it.
 *
 * `import.meta.env.VITE_LOCK` is written into the code at build time. In a production build it is missing, the
 * condition is always false, and the bundler leaves the fake lock out completely – which CI proves.
 */
export async function loadLock(): Promise<CircleLock> {
  if (import.meta.env.VITE_LOCK === 'fake') {
    const { FakeLock } = await import('linden-crypto/fake-lock');
    return new FakeLock();
  }
  throw new NoLockError();
}
