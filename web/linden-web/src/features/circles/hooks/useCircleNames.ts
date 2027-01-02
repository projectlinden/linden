import { useQuery } from '@tanstack/react-query';
import { base64ToBytes } from '../../../api/base64';
import { useLock } from '../../../lock/lock-context';
import { readCircleName } from '../circle-name';
import type { CircleSummary } from './useMyCircles';

/**
 * The names of the given circles, opened on this phone: circle id → name, or `null` when a name can't be shown here
 * (the screen says so – never the id). Opening one that fails never hides the others.
 */
export function useCircleNames(circles: readonly CircleSummary[] | undefined) {
  const lock = useLock();
  return useQuery({
    queryKey: ['circles', 'names', circles?.map((circle) => `${circle.id}:${circle.payload}`)],
    enabled: circles !== undefined,
    queryFn: async () => {
      const opened = await Promise.all(
        (circles ?? []).map(async (circle) => {
          try {
            return [circle.id, readCircleName(await lock.open(circle.id, base64ToBytes(circle.payload)))] as const;
          } catch {
            return [circle.id, null] as const; // can't be opened on this phone (UX-008 item 5)
          }
        }),
      );
      return new Map<string, string | null>(opened);
    },
  });
}
