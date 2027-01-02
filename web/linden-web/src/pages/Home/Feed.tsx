import { useEffect, useRef, useState } from 'react';
import { failureMessageFor } from '../../api/failure-message';
import type { CircleSummary } from '../../features/circles/hooks/useMyCircles';
import { GlimtCard, type GlimtAuthor } from '../../features/glimt/components/GlimtCard/GlimtCard';
import { useFeed, type FeedSource, type PostSummary } from '../../features/glimt/hooks/useFeed';
import { useGlimtText } from '../../features/glimt/hooks/useGlimtText';
import { useNow } from '../../features/glimt/hooks/useNow';
import { type MemberToShow, useMembersOfCircles } from '../../features/people/hooks/useCircleMembers';
import { Button } from '../../ui/Button/Button';
import { ChoiceChips } from '../../ui/ChoiceChips/ChoiceChips';
import { EmptyState } from '../../ui/EmptyState/EmptyState';
import { LoadingDots } from '../../ui/LoadingDots/LoadingDots';
import styles from './Home.module.css';

const ALL = 'all';

/** The filter chosen last – kept while the app is open, so coming back to Stuen shows the same kreds (UX-024 item 7). */
let lastFilter = ALL;

interface FeedProps {
  readonly circles: readonly CircleSummary[];
  /** Circle id → its name opened on this phone, or `null` when it can't be shown here. */
  readonly circleNames: ReadonlyMap<string, string | null>;
}

/**
 * Stuen's glimt: the filter (*All* + each kreds in the order joined – UX-011), then the cards newest first. The next
 * 20 load by themselves when the person nears the end; then the end line. A failure never removes what is shown.
 */
export function Feed({ circles, circleNames }: FeedProps) {
  const [filter, setFilter] = useState(() => (circles.some((circle) => circle.id === lastFilter) ? lastFilter : ALL));
  const source: FeedSource = filter === ALL ? 'all' : { circleId: filter };
  const feed = useFeed(source);
  const members = useMembersOfCircles(circles.map((circle) => circle.id));
  const now = useNow();
  const nameOf = (circleId: string) => circleNames.get(circleId) ?? 'A kreds';

  const posts = feed.data?.pages.flatMap((page) => page.items) ?? [];
  const { hasNextPage, isFetchingNextPage, fetchNextPage } = feed;
  const nextPageFailed = feed.isFetchNextPageError;

  // Near the end → the next page, quietly. Stops while a page is on its way or after a failure (Try again restarts).
  const endRef = useRef<HTMLDivElement>(null);
  useEffect(() => {
    const end = endRef.current;
    if (end === null || !hasNextPage || isFetchingNextPage || nextPageFailed) {
      return;
    }
    const observer = new IntersectionObserver(
      ([entry]) => {
        if (entry?.isIntersecting === true) {
          void fetchNextPage();
        }
      },
      { rootMargin: '600px 0px' }, // starts about a screen before the end, so scrolling rarely waits
    );
    observer.observe(end);
    return () => {
      observer.disconnect();
    };
  }, [hasNextPage, isFetchingNextPage, nextPageFailed, fetchNextPage]);

  return (
    <div className={styles.feed}>
      <ChoiceChips
        legend="Show glimt from"
        legendHidden
        choices={[
          { value: ALL, label: 'All' },
          ...circles.map((circle) => ({ value: circle.id, label: nameOf(circle.id) })),
        ]}
        selected={filter}
        onSelect={(value) => {
          lastFilter = value;
          setFilter(value);
        }}
      />
      <FeedBody
        feed={feed}
        posts={posts}
        filterName={filter === ALL ? null : nameOf(filter)}
        membersPending={members.pending}
        authorOf={(post) => authorOf(post, members.byCircle)}
        circleNameOf={filter === ALL ? nameOf : undefined}
        now={now}
        endRef={endRef}
      />
    </div>
  );
}

interface FeedBodyProps {
  readonly feed: ReturnType<typeof useFeed>;
  readonly posts: readonly PostSummary[];
  /** The chosen kreds's name, `null` for *All*. */
  readonly filterName: string | null;
  /** The cards wait for the member lists, so no glimt shows as *Former member* for a moment. */
  readonly membersPending: boolean;
  readonly authorOf: (post: PostSummary) => GlimtAuthor | null;
  /** Only in *All* – in one kreds every card would say the same name. */
  readonly circleNameOf: ((circleId: string) => string) | undefined;
  readonly now: Date;
  readonly endRef: React.RefObject<HTMLDivElement | null>;
}

function FeedBody({ feed, posts, filterName, membersPending, authorOf, circleNameOf, now, endRef }: FeedBodyProps) {
  if (feed.data === undefined || membersPending) {
    const problem = feed.error ?? feed.failureReason;
    // The first page usually comes within a moment – nothing flashes; a lasting failure says so calmly.
    return problem === null ? null : <p className={styles.problem}>{failureMessageFor(problem).text}</p>;
  }
  if (posts.length === 0) {
    return filterName === null ? (
      <EmptyState title="It's quiet here" text="Glimt from your kredse will show up here." />
    ) : (
      <EmptyState title="It's quiet here" text={`Nothing in ${filterName} yet. Share the first glimt.`} />
    );
  }

  return (
    <>
      <ol className={styles.cards}>
        {posts.map((post) => (
          <li key={post.id}>
            <PostCard post={post} author={authorOf(post)} circleName={circleNameOf?.(post.circleId)} now={now} />
          </li>
        ))}
      </ol>
      <div ref={endRef} className={styles.end}>
        <FeedEnd feed={feed} filterName={filterName} />
      </div>
    </>
  );
}

/** What sits under the last card: the dots while the next page comes, its failure with *Try again*, or the end line. */
function FeedEnd({
  feed,
  filterName,
}: {
  readonly feed: ReturnType<typeof useFeed>;
  readonly filterName: string | null;
}) {
  if (feed.isFetchingNextPage) {
    return <LoadingDots />;
  }
  if (feed.isFetchNextPageError) {
    return (
      <div aria-live="polite">
        <p className={styles.endText}>{failureMessageFor(feed.error).text}</p>
        <Button
          variant="quiet"
          onClick={() => {
            void feed.fetchNextPage();
          }}
        >
          Try again
        </Button>
      </div>
    );
  }
  if (feed.hasNextPage) {
    return null;
  }
  return (
    <>
      <p className={styles.endTitle}>
        {filterName === null ? "That's everything." : `That's everything in ${filterName}.`}
      </p>
      {filterName === null && <p className={styles.endText}>Enjoy the quiet.</p>}
    </>
  );
}

function PostCard({
  post,
  author,
  circleName,
  now,
}: {
  readonly post: PostSummary;
  readonly author: GlimtAuthor | null;
  readonly circleName: string | undefined;
  readonly now: Date;
}) {
  const text = useGlimtText(post);
  return (
    <GlimtCard
      postId={post.id}
      author={author}
      circleName={circleName}
      createdAt={new Date(post.createdAt)}
      now={now}
      text={text}
    />
  );
}

/**
 * Who wrote it, as this phone shows them: their name and face in that kreds; *Member* when they have no readable
 * profile or the member list didn't come; `null` (*Former member*) when the account is gone or they left the kreds.
 */
function authorOf(
  post: PostSummary,
  members: ReadonlyMap<string, ReadonlyMap<string, MemberToShow>>,
): GlimtAuthor | null {
  if (post.authorId === null) {
    return null;
  }
  const circleMembers = members.get(post.circleId);
  if (circleMembers === undefined) {
    return { name: 'Member', initials: '', colour: 'granite' }; // the list failed – never claim they left
  }
  const member = circleMembers.get(post.authorId);
  if (member === undefined) {
    return null;
  }
  return { name: member.name ?? 'Member', initials: member.initials ?? '', colour: member.colour };
}
