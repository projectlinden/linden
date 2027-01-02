import { useMutation, useQueryClient } from '@tanstack/react-query';
import { useApi } from '../../../api/api-context';
import { ApiError } from '../../../api/api-error';
import { bytesToBase64 } from '../../../api/base64';
import { useLock } from '../../../lock/lock-context';
import { glimtToBytes } from '../glimt-content';
import type { PostSummary } from './useFeed';

/** What New glimt hands over: the id it made when it opened (SEC-024), the chosen kreds and the text as typed. */
export interface NewGlimt {
  readonly postId: string;
  readonly circleId: string;
  readonly text: string;
}

/**
 * Shares a glimt: seals it on this phone for the chosen kreds, then sends it with the phone's id – text only, so no
 * photos follow (`photoCount: 0`) and it is finished at once. After a lost answer the same id can be sent again: the
 * server answers with the glimt it already has, never a second one.
 */
export function useCreateGlimt() {
  const api = useApi();
  const lock = useLock();
  const queryClient = useQueryClient();

  return useMutation({
    mutationFn: async ({ postId, circleId, text }: NewGlimt) => {
      const sealed = await lock.seal(circleId, glimtToBytes(text));
      return api.request<PostSummary>(`/api/v1/circles/${encodeURIComponent(circleId)}/posts`, {
        method: 'POST',
        body: { id: postId, payload: bytesToBase64(sealed), photoCount: 0 },
      });
    },
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['posts'] }),
  });
}

/** The id the phone made belongs to someone else's glimt (SEC-024) – the screen makes a new id and tries once more. */
export function isPostIdTaken(error: Error): boolean {
  return error instanceof ApiError && error.failure.kind === 'problem' && error.failure.code === 'post_id_taken';
}
