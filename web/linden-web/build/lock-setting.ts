import type { Plugin } from 'vite';

/** The Vite modes that may use the fake lock – local builds only (web app item 5, point 3). */
const FAKE_LOCK_MODES: readonly string[] = ['development', 'fake-lock'];

/**
 * Stops the build or the development server when the lock setting does not fit the mode.
 *
 * - `VITE_LOCK=fake` only in the modes `development` (`npm run dev`) and `fake-lock` (`npm run build:fake-lock`) –
 *   never in a production build, whatever an `.env` file or the shell says.
 * - The `fake-lock` mode always needs `VITE_LOCK=fake` – otherwise it would be a plain build under a misleading name.
 * - Any other value is a typo and stops everything.
 */
export function checkLockSetting(mode: string, lock: string | undefined): void {
  if (lock === undefined || lock === '') {
    if (mode === 'fake-lock') {
      throw new Error('The fake-lock build needs VITE_LOCK=fake – see web/linden-web/.env.fake-lock.');
    }
    return;
  }
  if (lock !== 'fake') {
    throw new Error(`Unknown VITE_LOCK "${lock}" – the only value is "fake", or leave it out.`);
  }
  if (!FAKE_LOCK_MODES.includes(mode)) {
    throw new Error(
      `VITE_LOCK=fake is not allowed in mode "${mode}" – the fake lock never goes into a production build. ` +
        'Use npm run build:fake-lock for a local test build.',
    );
  }
}

/** The check as a Vite plugin, so it runs for `vite`, `vite build` and `vite preview` alike. */
export function lockGuard(): Plugin {
  return {
    name: 'lock-guard',
    configResolved(config) {
      const lock: unknown = config.env.VITE_LOCK;
      checkLockSetting(config.mode, typeof lock === 'string' ? lock : undefined);
    },
  };
}
