package io.github.projectlinden.core.post;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * A place in the feed: a glimt's time and id. The feed's order is newest first by the server's time, then by id – so
 * a position is exact even when two glimt share a time. It says only <i>where</i>, never <i>which circle</i>: that
 * always comes from the address and the caller's memberships now (threat model 7).
 *
 * @param createdAt the glimt's time, as the database stored it (microseconds)
 * @param postId    the glimt's id – the tie-breaker
 */
public record FeedPosition(Instant createdAt, UUID postId) {

    public FeedPosition {
        Objects.requireNonNull(createdAt, "createdAt");
        Objects.requireNonNull(postId, "postId");
    }

    /**
     * The position of a stored glimt – the next page starts right after it.
     *
     * @throws IllegalStateException if the glimt has no time yet, that is, it was never read back from the database
     */
    public static FeedPosition of(Post post) {
        Instant createdAt = post.getCreatedAt();
        if (createdAt == null) {
            throw new IllegalStateException("A glimt's position needs its stored time");
        }
        return new FeedPosition(createdAt, post.getId());
    }
}
