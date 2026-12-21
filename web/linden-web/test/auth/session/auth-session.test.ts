import { ErrorResponse, User } from 'oidc-client-ts';
import { describe, expect, it, vi } from 'vitest';
import { createAuthSession } from '@/auth/session/auth-session';
import type { LoginLibrary } from '@/auth/session/auth-types';
import type { LogoutFlag } from '@/auth/session/logout-flag';

const IN_FIVE_MINUTES = Math.floor(Date.now() / 1000) + 300;
const END_SESSION = 'http://localhost:8180/realms/app/protocol/openid-connect/logout';
const LONG_AGO = 1;

function fakeUser(accessToken: string, expiresAt: number): User {
  return new User({
    access_token: accessToken,
    refresh_token: 'fake-refresh-token-000',
    token_type: 'Bearer',
    id_token: 'fake-id-token-000',
    expires_at: expiresAt,
    profile: { sub: '00000000-0000-4000-8000-000000000001', iss: 'x', aud: 'x', exp: 0, iat: 0 },
  });
}

/** Stands in for oidc-client-ts – remembers the event handlers so a test can fire them. */
class FakeLoginLibrary implements LoginLibrary {
  private stored: User | null;
  private userLoaded: ((user: User) => void) | undefined;
  private tokenExpired: (() => void) | undefined;

  readonly signinSilent = vi.fn<() => Promise<User | null>>();
  readonly signinRedirect = vi.fn<LoginLibrary['signinRedirect']>(() => Promise.resolve());
  readonly signinRedirectCallback = vi.fn<() => Promise<User>>();
  readonly clientId = 'web';
  readonly afterLogoutAddress = 'http://localhost:5173/';
  readonly endSessionAddress = vi.fn(() => Promise.resolve(END_SESSION));
  readonly leaveWithPost = vi.fn<(action: string, fields: Readonly<Record<string, string>>) => void>();
  readonly removeUser = vi.fn(() => Promise.resolve());
  readonly clearStaleState = vi.fn(() => Promise.resolve());
  readonly events = {
    addUserLoaded: (callback: (user: User) => void) => {
      this.userLoaded = callback;
      return () => {
        this.userLoaded = undefined;
      };
    },
    addAccessTokenExpired: (callback: () => void) => {
      this.tokenExpired = callback;
      return () => {
        this.tokenExpired = undefined;
      };
    },
    addSilentRenewError: () => () => undefined,
  };

  constructor(stored: User | null) {
    this.stored = stored;
  }

  getUser(): Promise<User | null> {
    return Promise.resolve(this.stored);
  }

  /** What the real library does after a successful renewal. */
  loadUser(user: User): void {
    this.userLoaded?.(user);
  }

  /** What the real library does when the access token runs out. */
  expireToken(): void {
    this.tokenExpired?.();
  }
}

class FakeLogoutFlag implements LogoutFlag {
  value = false;
  readonly set = vi.fn(() => {
    this.value = true;
  });
  readonly isSet = vi.fn(() => this.value);
  readonly clear = vi.fn(() => {
    this.value = false;
  });
}

/** Lets every pending promise finish. */
async function settle(): Promise<void> {
  await new Promise((resolve) => setTimeout(resolve, 0));
}

describe('createAuthSession – logged out only after Keycloak says no (UX-011, SEC-007)', () => {
  it('a reload after the token ran out renews once and stays logged in', async () => {
    const library = new FakeLoginLibrary(fakeUser('fake-access-token-001', LONG_AGO));
    const fresh = fakeUser('fake-access-token-002', IN_FIVE_MINUTES);
    library.signinSilent.mockImplementation(() => {
      library.loadUser(fresh);
      return Promise.resolve(fresh);
    });
    const session = createAuthSession(library, new FakeLogoutFlag());

    await session.start();

    expect(library.signinSilent).toHaveBeenCalledTimes(1);
    expect(session.getSnapshot()).toEqual({ status: 'logged-in', person: { email: undefined } });
  });

  it.each(['invalid_grant', 'invalid_client', 'unauthorized_client', 'some_new_error'])(
    'logs out with the calm message when Keycloak answers %s',
    async (code) => {
      const library = new FakeLoginLibrary(fakeUser('fake-access-token-001', IN_FIVE_MINUTES));
      library.signinSilent.mockRejectedValue(new ErrorResponse({ error: code }));
      const session = createAuthSession(library, new FakeLogoutFlag());
      await session.start();

      library.expireToken();
      await settle();

      expect(library.removeUser).toHaveBeenCalledTimes(1);
      expect(session.getSnapshot()).toEqual({ status: 'logged-out', note: 'expired' });
    },
  );

  it.each(['temporarily_unavailable', 'server_error'])(
    'stays logged in when Keycloak answers %s – busy for a moment, not "the login is over"',
    async (code) => {
      const user = fakeUser('fake-access-token-001', IN_FIVE_MINUTES);
      const library = new FakeLoginLibrary(user);
      library.signinSilent.mockRejectedValue(new ErrorResponse({ error: code }));
      const session = createAuthSession(library, new FakeLogoutFlag());
      await session.start();

      library.expireToken();
      await settle();

      expect(library.removeUser).not.toHaveBeenCalled();
      expect(session.getSnapshot()).toEqual({ status: 'logged-in', person: { email: undefined } });
    },
  );

  it('stays logged in when the renewal fails for lack of a network', async () => {
    const user = fakeUser('fake-access-token-001', IN_FIVE_MINUTES);
    const library = new FakeLoginLibrary(user);
    library.signinSilent.mockRejectedValue(new TypeError('Failed to fetch'));
    const session = createAuthSession(library, new FakeLogoutFlag());
    await session.start();

    library.expireToken();
    await settle();

    expect(library.removeUser).not.toHaveBeenCalled();
    expect(session.getSnapshot()).toEqual({ status: 'logged-in', person: { email: undefined } });
  });

  it('finishes the login only once, however often React asks – the code works only once', async () => {
    const library = new FakeLoginLibrary(null);
    library.signinRedirectCallback.mockResolvedValue(fakeUser('fake-access-token-001', IN_FIVE_MINUTES));
    const session = createAuthSession(library, new FakeLogoutFlag());

    await Promise.all([session.finishLogin(), session.finishLogin()]);

    expect(library.signinRedirectCallback).toHaveBeenCalledTimes(1);
  });

  it('logs out by POST – the flag first, then the tab forgets, and the ID token never goes into an address (SEC-007)', async () => {
    const library = new FakeLoginLibrary(fakeUser('fake-access-token-001', IN_FIVE_MINUTES));
    const calls: string[] = [];
    const flag = new FakeLogoutFlag();
    flag.set.mockImplementation(() => {
      calls.push('flag');
    });
    library.removeUser.mockImplementation(() => {
      calls.push('removeUser');
      return Promise.resolve();
    });
    library.leaveWithPost.mockImplementation(() => {
      calls.push('post');
    });
    const session = createAuthSession(library, new FakeLogoutFlag());
    await session.start();

    await session.logout();

    expect(calls).toEqual(['removeUser', 'post']);
    expect(library.leaveWithPost).toHaveBeenCalledWith(END_SESSION, {
      client_id: 'web',
      post_logout_redirect_uri: 'http://localhost:5173/',
      id_token_hint: 'fake-id-token-000',
    });
    expect(library.leaveWithPost.mock.calls[0]?.[0]).not.toContain('fake-id-token-000');
    expect(session.getSnapshot()).toEqual({ status: 'logged-out', note: 'none' });
  });

  it("forgets the login even when Keycloak can't be reached, and the front door says the logout didn't finish (SEC-007)", async () => {
    const library = new FakeLoginLibrary(fakeUser('fake-access-token-001', IN_FIVE_MINUTES));
    library.endSessionAddress.mockRejectedValue(new TypeError('Failed to fetch'));
    const flag = new FakeLogoutFlag();
    const session = createAuthSession(library, flag);
    await session.start();

    await session.logout();

    expect(library.removeUser).toHaveBeenCalled();
    expect(library.leaveWithPost).not.toHaveBeenCalled();
    expect(flag.value).toBe(true);
    expect(session.getSnapshot()).toEqual({ status: 'logged-out', note: 'logout-unfinished' });
  });

  it('asks for the password while a logout is unconfirmed – prompt=login (SEC-007)', async () => {
    const library = new FakeLoginLibrary(null);
    const flag = new FakeLogoutFlag();
    flag.value = true;
    const session = createAuthSession(library, flag);
    await session.start();

    await session.login();

    expect(library.signinRedirect).toHaveBeenCalledWith({ prompt: 'login' });
  });

  it('a normal login never forces the password – no flag, no prompt', async () => {
    const library = new FakeLoginLibrary(null);
    const session = createAuthSession(library, new FakeLogoutFlag());
    await session.start();

    await session.login();

    expect(library.signinRedirect).toHaveBeenCalledWith({});
  });

  it('a successful login deletes the flag', async () => {
    const library = new FakeLoginLibrary(null);
    library.signinRedirectCallback.mockResolvedValue(fakeUser('fake-access-token-001', IN_FIVE_MINUTES));
    const flag = new FakeLogoutFlag();
    flag.value = true;
    const session = createAuthSession(library, flag);
    await session.start();

    await session.finishLogin();

    expect(flag.value).toBe(false);
  });

  it('a failed or cancelled login keeps the flag – the protection stays', async () => {
    const library = new FakeLoginLibrary(null);
    library.signinRedirectCallback.mockRejectedValue(new Error('No matching state found in storage'));
    const flag = new FakeLogoutFlag();
    flag.value = true;
    const session = createAuthSession(library, flag);
    await session.start();

    await session.finishLogin().catch(() => undefined);

    expect(flag.value).toBe(true);
  });

  it('"Try again" sends the logout without any token – the tab holds nothing any more', async () => {
    const library = new FakeLoginLibrary(null);
    const session = createAuthSession(library, new FakeLogoutFlag());
    await session.start();

    await session.retryLogout();

    expect(library.leaveWithPost).toHaveBeenCalledWith(END_SESSION, {
      client_id: 'web',
      post_logout_redirect_uri: 'http://localhost:5173/',
    });
  });

  it('"Try again" while Keycloak still can\'t be reached fails, and the flag stays', async () => {
    const library = new FakeLoginLibrary(null);
    library.endSessionAddress.mockRejectedValue(new TypeError('Failed to fetch'));
    const flag = new FakeLogoutFlag();
    flag.value = true;
    const session = createAuthSession(library, flag);
    await session.start();

    await expect(session.retryLogout()).rejects.toThrow('Failed to fetch');

    expect(library.leaveWithPost).not.toHaveBeenCalled();
    expect(flag.value).toBe(true);
  });

  it('the screens get the email and nothing else – no name, no token, even when the ID token has them', async () => {
    const user = new User({
      access_token: 'fake-access-token-001',
      refresh_token: 'fake-refresh-token-000',
      token_type: 'Bearer',
      id_token: 'fake-id-token-000',
      expires_at: IN_FIVE_MINUTES,
      profile: {
        sub: '00000000-0000-4000-8000-000000000001',
        iss: 'x',
        aud: 'x',
        exp: 0,
        iat: 0,
        email: 'fake.person@example.com',
        name: 'Fake Person',
        given_name: 'Fake',
        family_name: 'Person',
        preferred_username: 'fake.person',
      },
    });
    const session = createAuthSession(new FakeLoginLibrary(user), new FakeLogoutFlag());

    await session.start();

    expect(session.getSnapshot()).toEqual({ status: 'logged-in', person: { email: 'fake.person@example.com' } });
    expect(JSON.stringify(session.getSnapshot())).not.toMatch(/Fake|fake-access|fake-refresh|fake-id/);
  });

  it('when the API refuses even a renewed token, the tab forgets the login and the front door says so', async () => {
    const library = new FakeLoginLibrary(fakeUser('fake-access-token-001', IN_FIVE_MINUTES));
    const session = createAuthSession(library, new FakeLogoutFlag());
    await session.start();

    await session.endAfterRefusal();

    expect(library.removeUser).toHaveBeenCalled();
    expect(session.accessToken()).toBeUndefined();
    expect(session.getSnapshot()).toEqual({ status: 'logged-out', note: 'expired' });
  });
});
