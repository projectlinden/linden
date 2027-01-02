import { useMutation, useQueryClient } from '@tanstack/react-query';
import { useApi } from '../../../api/api-context';
import { useLock } from '../../../lock/lock-context';
import type { CircleSummary } from '../../circles/hooks/useMyCircles';
import { nameToCopy } from '../name-to-copy';
import { circleMembersQuery } from './useCircleMembers';
import { useSaveMyProfile } from './useSaveMyProfile';

/** What the New kreds screen hands over after creating: the new kreds, the ones I was already in, and who I am. */
export interface CopyMyName {
  readonly newCircleId: string;
  /** Oldest first, without the new one. */
  readonly earlierCircles: readonly CircleSummary[];
  readonly myUserId: string;
}

/**
 * Copies my name and colour into a kreds I just created (UX-011 – "the name in a second kreds"): read from my oldest
 * kreds, locked again for the new one, saved. Resolves to `false` when there is no name to copy – the screen then asks
 * for it; a failed save rejects, and the screen asks too. The kreds itself is created either way.
 */
export function useCopyMyNameToCircle() {
  const api = useApi();
  const lock = useLock();
  const queryClient = useQueryClient();
  const saveMyProfile = useSaveMyProfile();

  return useMutation({
    mutationFn: async ({ newCircleId, earlierCircles, myUserId }: CopyMyName): Promise<boolean> => {
      const memberLists = await Promise.all(
        earlierCircles.map((circle) => queryClient.query(circleMembersQuery(api, lock, circle.id)).catch(() => [])),
      );
      const profile = nameToCopy(memberLists, myUserId);
      if (profile === null) {
        return false;
      }
      await saveMyProfile.mutateAsync({ circleId: newCircleId, profile });
      return true;
    },
  });
}
