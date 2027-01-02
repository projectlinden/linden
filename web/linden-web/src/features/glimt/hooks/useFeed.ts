import { useInfiniteQuery } from '@tanstack/react-query';
import { useApi } from '../../../api/api-context';

/** A glimt as the API returns it. Its content is sealed; the server knows only who, where and when. */
export interface PostSummary {
  readonly id: string;
  readonly circleId: string;
  /** Empty once the author's account is deleted – shown as "Former member". */
  readonly authorId: string | null;
  /** The server's time, ISO 8601. */
  readonly createdAt: string;
  /** The sealed glimt, Base64 – format byte first. */
  readonly payload: string;
  readonly photoCount: number;
  readonly finished: boolean;
}

/** One page of a feed: newest first, and the cursor for the older ones (`null` at the end). */
export interface FeedPage {
  readonly items: readonly PostSummary[];
  readonly next: string | null;
}

/** Which feed: one kreds, or *All* – every kreds the person is in now. */
export type FeedSource = { readonly circleId: string } | 'all';

const PAGE_SIZE = 20;

/**
 * A feed, newest first, 20 glimt per page – the next page asked for with the cursor the last one gave (`next` is sent
 * back as `after`, never read or built here: it is the server's). Stuen asks for the next page when the person reaches
 * the bottom.
 */
export function useFeed(source: FeedSource) {
  const api = useApi();
  const path = source === 'all' ? '/api/v1/posts' : `/api/v1/circles/${encodeURIComponent(source.circleId)}/posts`;

  return useInfiniteQuery({
    queryKey: ['posts', source === 'all' ? 'all' : source.circleId],
    initialPageParam: null as string | null,
    queryFn: ({ pageParam, signal }) => {
      const query = new URLSearchParams({ limit: String(PAGE_SIZE) });
      if (pageParam !== null) {
        query.set('after', pageParam);
      }
      return api.request<FeedPage>(`${path}?${query.toString()}`, { signal });
    },
    getNextPageParam: (lastPage) => lastPage.next,
  });
}
