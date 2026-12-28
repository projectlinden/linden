import { useQuery } from '@tanstack/react-query';
import { useApi } from '../../../api/api-context';

/** Who the logged-in person is to our API – only their user id, nothing from Keycloak. */
export interface Me {
  readonly userId: string;
}

/** The logged-in person's user id (`GET /api/v1/me`) – the same for the whole login, so it is fetched once. */
export function useMe() {
  const api = useApi();
  return useQuery({
    queryKey: ['me'],
    queryFn: ({ signal }) => api.request<Me>('/api/v1/me', { signal }),
    staleTime: Infinity,
  });
}
