import { ApiError, problemFrom } from './api-error';

/** What the API client needs from the login – the token, and one renewal when the API refuses it. */
export interface ApiAuth {
  readonly accessToken: () => string | undefined;
  readonly renewAfterRefusal: () => Promise<void>;
}

/** The browser parts – passed in, so the rules can be tested in Node. */
export interface ApiEnvironment {
  readonly fetch: typeof fetch;
  /** This page's origin – the only one the token is ever sent to. */
  readonly origin: string;
  readonly isOnline: () => boolean;
  readonly timeoutMs: number;
}

export interface ApiRequest {
  readonly method?: 'GET' | 'POST' | 'PUT' | 'DELETE';
  /** Sent as JSON. */
  readonly body?: unknown;
  /** From TanStack Query: cancels the call when the screen no longer needs it. */
  readonly signal?: AbortSignal;
}

export interface ApiClient {
  /** Calls our API at `path` (always `/api/…`, never a full address) and returns its JSON – or throws an {@link ApiError}. */
  readonly request: <T>(path: string, request?: ApiRequest) => Promise<T>;
}

export function createApiClient(auth: ApiAuth, environment: ApiEnvironment): ApiClient {
  async function send(url: URL, request: ApiRequest, timeout: AbortSignal): Promise<Response> {
    const token = auth.accessToken();
    const headers: Record<string, string> = { Accept: 'application/json' };
    if (token !== undefined) {
      headers.Authorization = `Bearer ${token}`;
    }
    if (request.body !== undefined) {
      headers['Content-Type'] = 'application/json';
    }
    return environment.fetch(url, {
      method: request.method ?? 'GET',
      headers,
      body: request.body === undefined ? undefined : JSON.stringify(request.body),
      signal: request.signal === undefined ? timeout : AbortSignal.any([request.signal, timeout]),
      credentials: 'omit', // no cookies – the token is the only proof of who calls
    });
  }

  return {
    async request<T>(path: string, request: ApiRequest = {}): Promise<T> {
      const url = ownApiAddress(path, environment.origin);
      if (!environment.isOnline()) {
        throw new ApiError({ kind: 'offline' });
      }
      const timeout = AbortSignal.timeout(environment.timeoutMs);
      let response: Response | undefined;
      let renewal: Renewal = 'not-needed';
      try {
        response = await send(url, request, timeout);
        if (response.status === 401) {
          renewal = await renewAfter(auth);
          response = renewal === 'renewed' ? await send(url, request, timeout) : undefined; // once – never a loop
        }
      } catch (error) {
        throw failureOf(error, request.signal, timeout, environment);
      }
      if (renewal === 'failed-for-a-moment') {
        // SEC-007: a lost connection to Keycloak never logs anyone out – the call is retried quietly instead
        throw new ApiError({ kind: environment.isOnline() ? 'unreachable' : 'offline' });
      }
      if (response === undefined || response.status === 401) {
        throw new ApiError({ kind: 'logged-out' });
      }
      if (!response.ok) {
        throw new ApiError(problemFrom(response.status, await response.json().catch(() => undefined)));
      }
      if (response.status === 204) {
        return undefined as T;
      }
      try {
        return (await response.json()) as T;
      } catch (error) {
        throw failureOf(error, request.signal, timeout, environment);
      }
    },
  };
}

/**
 * How the one renewal after a `401` went – read from the token, since the session's renewal never throws:
 * - a new token: `renewed`, the call is sent once more;
 * - no token any more: Keycloak said no, the login is over (`logged-out`);
 * - the same token: no connection to Keycloak, or it was busy – the login is kept (SEC-007).
 */
type Renewal = 'not-needed' | 'renewed' | 'logged-out' | 'failed-for-a-moment';

async function renewAfter(auth: ApiAuth): Promise<Renewal> {
  const refused = auth.accessToken();
  await auth.renewAfterRefusal();
  const token = auth.accessToken();
  if (token === undefined) {
    return 'logged-out';
  }
  return token === refused ? 'failed-for-a-moment' : 'renewed';
}

/** A failed `fetch` as one of our kinds – or the screen's own cancel, passed back unchanged for TanStack Query. */
function failureOf(error: unknown, signal: AbortSignal | undefined, timeout: AbortSignal, environment: ApiEnvironment) {
  if (signal?.aborted === true) {
    return error;
  }
  if (timeout.aborted) {
    return new ApiError({ kind: 'timeout' });
  }
  return new ApiError({ kind: environment.isOnline() ? 'unreachable' : 'offline' });
}

/**
 * Only `/api/…` on this page's own origin – a full address, `//elsewhere` or another path is refused before anything
 * is sent, so the token can never leave for another server.
 */
function ownApiAddress(path: string, origin: string): URL {
  const url = new URL(path, origin);
  if (!path.startsWith('/api/') || url.origin !== origin) {
    throw new Error('The API client only calls /api/… on its own origin.');
  }
  return url;
}
