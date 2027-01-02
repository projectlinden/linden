import { useQuery } from '@tanstack/react-query';
import { base64ToBytes } from '../../../api/base64';
import { useLock } from '../../../lock/lock-context';
import { readGlimt } from '../glimt-content';
import type { PostSummary } from './useFeed';

/**
 * A glimt's words, opened on this phone with its kreds's key: the text, `null` when this phone can't open or read it
 * (the card says so – one glimt never hides the others), or `undefined` while it is being opened. Opened once per
 * glimt and kept in memory only – a glimt's content never changes.
 */
export function useGlimtText(post: PostSummary): string | null | undefined {
  const lock = useLock();
  const opened = useQuery({
    queryKey: ['glimt-text', post.id, post.payload], // not under 'posts': a new feed page never re-opens what's open
    staleTime: Infinity,
    retry: false, // opening is on the phone – trying again gives the same answer
    queryFn: async () => {
      try {
        return readGlimt(await lock.open(post.circleId, base64ToBytes(post.payload)))?.text ?? null;
      } catch {
        return null; // can't be opened on this phone (UX-008 item 5)
      }
    },
  });
  return opened.data;
}
