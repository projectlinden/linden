import { useMutation, useQueryClient } from '@tanstack/react-query';
import { useApi } from '../../../api/api-context';
import { bytesToBase64 } from '../../../api/base64';
import { useLock } from '../../../lock/lock-context';
import { profileToBytes, type ProfileToWrite } from '../../people/profile';

/** My profile for one kreds: which kreds, and what goes inside (name and colour). */
export interface MyProfileInCircle {
  readonly circleId: string;
  readonly profile: ProfileToWrite;
}

/**
 * Saves my own profile in one kreds: locks it on this phone for that kreds, then sends it. Saving twice is harmless –
 * the server replaces the profile, so a retry after a lost answer is safe.
 */
export function useSaveMyProfile() {
  const api = useApi();
  const lock = useLock();
  const queryClient = useQueryClient();

  return useMutation({
    mutationFn: async ({ circleId, profile }: MyProfileInCircle) => {
      const sealedProfile = await lock.seal(circleId, profileToBytes(profile));
      await api.request<undefined>(`/api/v1/circles/${encodeURIComponent(circleId)}/members/me/profile`, {
        method: 'PUT',
        body: { profile: bytesToBase64(sealedProfile) },
      });
    },
    onSuccess: (_, { circleId }) => queryClient.invalidateQueries({ queryKey: ['circles', circleId] }),
  });
}
