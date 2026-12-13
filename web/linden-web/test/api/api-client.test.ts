import { describe, expect, it, vi } from 'vitest';
import { type ApiAuth, type ApiEnvironment, createApiClient } from '@/api/api-client';
import { ApiError } from '@/api/api-error';

const ORIGIN = 'https://app.example.org';

function setUp(...answers: Response[]) {
  let token = 'fake-access-token-001';
  const auth: ApiAuth = {
    accessToken: () => token,
    renewAfterRefusal: vi.fn(() => {
      token = 'fake-access-token-002';
      return Promise.resolve();
    }),
  };
  const fetch = vi.fn<typeof globalThis.fetch>();
  for (const answer of answers) {
    fetch.mockResolvedValueOnce(answer);
  }
  const environment: ApiEnvironment = { fetch, origin: ORIGIN, isOnline: () => true, timeoutMs: 5000 };
  return { client: createApiClient(auth, environment), auth, fetch };
}

function json(status: number, body: unknown): Response {
  return new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } });
}

function sentToken(fetch: ReturnType<typeof setUp>['fetch'], call: number): string | undefined {
  const init = fetch.mock.calls[call]?.[1];
  return (init?.headers as Record<string, string> | undefined)?.Authorization;
}

describe('createApiClient', () => {
  it.each(['https://elsewhere.example.org/api/v1/me', '//elsewhere.example.org/api/v1/me', '/not-the-api'])(
    'never sends the token anywhere but our own /api/ – refuses %s before anything is sent',
    async (path) => {
      const { client, fetch } = setUp(json(200, {}));

      await expect(client.request(path)).rejects.toThrow('only calls /api/');

      expect(fetch).not.toHaveBeenCalled();
    },
  );

  it('on a 401, renews once and tries once more with the new token', async () => {
    const { client, auth, fetch } = setUp(new Response(null, { status: 401 }), json(200, { sub: 'x' }));

    await expect(client.request('/api/v1/me')).resolves.toEqual({ sub: 'x' });

    expect(auth.renewAfterRefusal).toHaveBeenCalledTimes(1);
    expect(sentToken(fetch, 0)).toBe('Bearer fake-access-token-001');
    expect(sentToken(fetch, 1)).toBe('Bearer fake-access-token-002');
  });

  it('a second 401 means logged out – one renewal, two calls, never a loop', async () => {
    const { client, auth, fetch } = setUp(new Response(null, { status: 401 }), new Response(null, { status: 401 }));

    const error: unknown = await client.request('/api/v1/me').catch((caught: unknown) => caught);

    expect(error).toBeInstanceOf(ApiError);
    expect((error as ApiError).failure).toEqual({ kind: 'logged-out' });
    expect((error as ApiError).message).not.toContain('fake-access-token');
    expect(auth.renewAfterRefusal).toHaveBeenCalledTimes(1);
    expect(fetch).toHaveBeenCalledTimes(2);
  });
});
