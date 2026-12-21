import { User } from 'oidc-client-ts';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { loginLibraryFor, userManagerForThisTab } from '@/auth/session/user-manager';
import { createAuthSession } from '@/auth/session/auth-session';
import { LOGOUT_FLAG_KEY, logoutFlagForThisDevice } from '@/auth/session/logout-flag';

/** A browser storage that remembers what was written. */
class FakeStorage implements Storage {
  private readonly items = new Map<string, string>();
  get length(): number {
    return this.items.size;
  }
  key(index: number): string | null {
    return [...this.items.keys()][index] ?? null;
  }
  getItem(key: string): string | null {
    return this.items.get(key) ?? null;
  }
  setItem(key: string, value: string): void {
    this.items.set(key, value);
  }
  removeItem(key: string): void {
    this.items.delete(key);
  }
  clear(): void {
    this.items.clear();
  }
  /** Everything written – for the assertions. */
  values(): string[] {
    return [...this.items.values()];
  }
}

/** A tab on the dev server, with its own sessionStorage and the shared localStorage. */
function stubBrowserTab() {
  const session = new FakeStorage();
  const local = new FakeStorage();
  vi.stubGlobal('window', {
    location: { origin: 'http://localhost:5173' },
    sessionStorage: session,
    localStorage: local,
  });
  vi.stubEnv('VITE_OIDC_ISSUER', 'http://localhost:8180/realms/app');
  return { session, local };
}

describe('userManagerForThisTab', () => {
  afterEach(() => {
    vi.unstubAllGlobals();
    vi.unstubAllEnvs();
  });

  it('keeps the tokens and the login state only in sessionStorage – never in localStorage (SEC-007)', async () => {
    const { session, local } = stubBrowserTab();
    const userManager = userManagerForThisTab();

    await userManager.storeUser(
      new User({
        access_token: 'fake-access-token-000',
        refresh_token: 'fake-refresh-token-000',
        token_type: 'Bearer',
        profile: { sub: '00000000-0000-4000-8000-000000000001', iss: 'x', aud: 'x', exp: 0, iat: 0 },
      }),
    );
    await userManager.settings.stateStore.set('fake-login-state', 'fake-value');

    expect(local.length).toBe(0);
    expect(session.length).toBe(2);
    expect(session.values().join(' ')).toContain('fake-access-token-000');
  });

  it('asks Keycloak only for "openid" – no email, name or roles (SEC-004)', () => {
    stubBrowserTab();

    expect(userManagerForThisTab().settings.scope).toBe('openid');
  });

  it('after logout, sessionStorage is empty and localStorage holds only the flag (SEC-007)', async () => {
    const { session, local } = stubBrowserTab();
    const userManager = userManagerForThisTab();
    await userManager.storeUser(
      new User({
        access_token: 'fake-access-token-000',
        refresh_token: 'fake-refresh-token-000',
        id_token: 'fake-id-token-000',
        token_type: 'Bearer',
        profile: { sub: '00000000-0000-4000-8000-000000000001', iss: 'x', aud: 'x', exp: 0, iat: 0 },
      }),
    );
    const library = {
      ...loginLibraryFor(userManager, 'http://localhost:5173'),
      endSessionAddress: () => Promise.resolve('http://localhost:8180/realms/app/protocol/openid-connect/logout'),
      leaveWithPost: () => undefined,
    };

    await createAuthSession(library, logoutFlagForThisDevice()).logout();

    expect(session.length).toBe(0);
    expect(local.length).toBe(1);
    expect(local.getItem(LOGOUT_FLAG_KEY)).toBe('yes');
  });
});
