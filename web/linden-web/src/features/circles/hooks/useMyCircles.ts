import { useQuery } from '@tanstack/react-query';
import { useApi } from '../../../api/api-context';

/** A circle as the API lists it: its id and its sealed name – opened only on the phone, never by the server. */
export interface CircleSummary {
  readonly id: string;
  /** The sealed name, Base64 – format byte first. */
  readonly payload: string;
}

interface CircleListResponse {
  readonly circles: readonly CircleSummary[];
}

/** The circles the logged-in person is in, oldest first – the list Stuen and You are built from. */
export function useMyCircles() {
  const api = useApi();
  return useQuery({
    queryKey: ['circles'],
    queryFn: async ({ signal }) => {
      const answer = await api.request<CircleListResponse>('/api/v1/circles', { signal });
      return answer.circles;
    },
  });
}
