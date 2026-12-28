import { useMutation, useQueryClient } from '@tanstack/react-query';
import { useApi } from '../../../api/api-context';
import { bytesToBase64 } from '../../../api/base64';
import { useLock } from '../../../lock/lock-context';
import { circleNameToBytes } from '../circle-name';
import type { CircleSummary } from './useMyCircles';

/** What the New kreds screen hands over: the id it made when it opened (SEC-024) and the name as typed. */
export interface NewCircle {
  readonly circleId: string;
  readonly name: string;
}

/**
 * Creates a kreds: locks its name on this phone, then sends the locked name with the phone's id. The answer is the
 * kreds as the server stored it – after a retry that may be the first name, never the one typed now.
 */
export function useCreateCircle() {
  const api = useApi();
  const lock = useLock();
  const queryClient = useQueryClient();

  return useMutation({
    mutationFn: async ({ circleId, name }: NewCircle) => {
      const sealedName = await lock.seal(circleId, circleNameToBytes(name));
      return api.request<CircleSummary>('/api/v1/circles', {
        method: 'POST',
        body: { id: circleId, payload: bytesToBase64(sealedName) },
      });
    },
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['circles'] }),
  });
}
