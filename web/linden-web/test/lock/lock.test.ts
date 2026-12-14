import { afterEach, describe, expect, it, vi } from 'vitest';
import { loadLock, NoLockError } from '@/lock/lock';

describe('loadLock', () => {
  afterEach(() => {
    vi.unstubAllEnvs();
  });

  it('loads the fake lock when the build says so', async () => {
    vi.stubEnv('VITE_LOCK', 'fake');

    const lock = await loadLock();

    expect(lock.isReal).toBe(false);
  });

  it('refuses to start without a lock setting', async () => {
    vi.stubEnv('VITE_LOCK', undefined);

    await expect(loadLock()).rejects.toThrow(NoLockError);
  });

  it('refuses to start with an unknown lock setting', async () => {
    vi.stubEnv('VITE_LOCK', 'real');

    await expect(loadLock()).rejects.toThrow('This build has no encryption yet');
  });
});
