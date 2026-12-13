import { createContext, useContext } from 'react';
import type { ApiClient } from './api-client';

/** The one API client – created once in main.tsx, used by every screen that talks to our API. */
export const ApiContext = createContext<ApiClient | null>(null);

export function useApi(): ApiClient {
  const api = useContext(ApiContext);
  if (api === null) {
    throw new Error('useApi() is used outside <ApiContext> – see main.tsx.');
  }
  return api;
}
