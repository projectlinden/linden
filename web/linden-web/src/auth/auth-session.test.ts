import { ErrorResponse, User } from 'oidc-client-ts';
import { describe, expect, it, vi } from 'vitest';
import { createAuthSession, type LoginLibrary } from './auth-session';

const IN_FIVE_MINUTES = Math.floor(Date.now() / 1000) + 300;
const END_SESSION = 'http://localhost:8180/realms/linden/protocol/openid-connect/logout';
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
  readonly signinRedirect = vi.fn(() => Promise.resolve());
  readonly signinRedirectCallback = vi.fn<() => Promise<User>>();
  readonly clientId = 'linden-web';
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
    const session = createAuthSession(library);

    await session.start();

    expect(library.signinSilent).toHaveBeenCalledTimes(1);
    expect(session.getSnapshot()).toEqual({ status: 'logged-in', user: fresh });
  });

  it.each(['invalid_grant', 'invalid_client', 'unauthorized_client', 'some_new_error'])(
    'logs out with the calm message when Keycloak answers %s',
    async (code) => {
      const library = new FakeLoginLibrary(fakeUser('fake-access-token-001', IN_FIVE_MINUTES));
      library.signinSilent.mockRejectedValue(new ErrorResponse({ error: code }));
      const session = createAuthSession(library);
      await session.start();

      library.expireToken();
      await settle();

      expect(library.removeUser).toHaveBeenCalledTimes(1);
      expect(session.getSnapshot()).toEqual({ status: 'logged-out', expired: true });
    },
  );

  it.each(['temporarily_unavailable', 'server_error'])(
    'stays logged in when Keycloak answers %s – busy for a moment, not "the login is over"',
    async (code) => {
      const user = fakeUser('fake-access-token-001', IN_FIVE_MINUTES);
      const library = new FakeLoginLibrary(user);
      library.signinSilent.mockRejectedValue(new ErrorResponse({ error: code }));
      const session = createAuthSession(library);
      await session.start();

      library.expireToken();
      await settle();

      expect(library.removeUser).not.toHaveBeenCalled();
      expect(session.getSnapshot()).toEqual({ status: 'logged-in', user });
    },
  );

  it('stays logged in when the renewal fails for lack of a network', async () => {
    const user = fakeUser('fake-access-token-001', IN_FIVE_MINUTES);
    const library = new FakeLoginLibrary(user);
    library.signinSilent.mockRejectedValue(new TypeError('Failed to fetch'));
    const session = createAuthSession(library);
    await session.start();

    library.expireToken();
    await settle();

    expect(library.removeUser).not.toHaveBeenCalled();
    expect(session.getSnapshot()).toEqual({ status: 'logged-in', user });
  });

  it('finishes the login only once, however often React asks – the code works only once', async () => {
    const library = new FakeLoginLibrary(null);
    library.signinRedirectCallback.mockResolvedValue(fakeUser('fake-access-token-001', IN_FIVE_MINUTES));
    const session = createAuthSession(library);

    await Promise.all([session.finishLogin(), session.finishLogin()]);

    expect(library.signinRedirectCallback).toHaveBeenCalledTimes(1);
  });

  it('logs out by POST – the tab forgets first, and the ID token never goes into an address (SEC-007)', async () => {
    const library = new FakeLoginLibrary(fakeUser('fake-access-token-001', IN_FIVE_MINUTES));
    const calls: string[] = [];
    library.removeUser.mockImplementation(() => {
      calls.push('removeUser');
      return Promise.resolve();
    });
    library.leaveWithPost.mockImplementation(() => {
      calls.push('post');
    });
    const session = createAuthSession(library);
    await session.start();

    await session.logout();

    expect(calls).toEqual(['removeUser', 'post']);
    expect(library.leaveWithPost).toHaveBeenCalledWith(END_SESSION, {
      client_id: 'linden-web',
      post_logout_redirect_uri: 'http://localhost:5173/',
      id_token_hint: 'fake-id-token-000',
    });
    expect(library.leaveWithPost.mock.calls[0]?.[0]).not.toContain('fake-id-token-000');
    expect(session.getSnapshot()).toEqual({ status: 'logged-out', expired: false });
  });
});
