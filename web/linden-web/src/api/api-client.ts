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
      let response: Response;
      try {
        response = await send(url, request, timeout);
        if (response.status === 401) {
          await auth.renewAfterRefusal(); // once – never a loop
          response = await send(url, request, timeout);
        }
      } catch (error) {
        throw failureOf(error, request.signal, timeout, environment);
      }
      if (response.status === 401) {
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
