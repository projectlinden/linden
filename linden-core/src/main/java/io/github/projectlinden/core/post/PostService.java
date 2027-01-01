package io.github.projectlinden.core.post;

import io.github.projectlinden.core.circle.CircleService;
import io.github.projectlinden.core.circle.NotAMemberException;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * The rules for glimt: posting them, the feed and, later, deleting.
 */
@Service
public class PostService {

    /**
     * Where the first page starts: later than any glimt, so "older than this" means every glimt. Internal only – a
     * position the phone sends back is always one the server gave out.
     */
    private static final FeedPosition NEWEST =
            new FeedPosition(Instant.parse("9999-12-31T23:59:59Z"), new UUID(-1L, -1L));

    private final PostRepository postRepository;
    private final CircleService circleService;

    public PostService(PostRepository postRepository, CircleService circleService) {
        this.postRepository = postRepository;
        this.circleService = circleService;
    }

    /**
     * Posts a glimt under the id the author's phone chose (SEC-024) – only for a member of the circle, checked in the
     * same statement that inserts it (threat model 1). The time is the server's.
     *
     * <p>Safe to repeat: when the id exists already as the caller's own glimt in this circle and the caller is still a
     * member (the phone retried after a lost answer), the stored glimt is returned unchanged and the repeat's payload
     * is ignored. Any other glimt with this id gives {@link PostIdTakenException}; nothing is written.
     *
     * @param authorId   the author – always the token's {@code sub}, never a field from the request
     * @param postId     the id the phone chose – a UUID version 4, checked by the API
     * @param payload    the sealed glimt, 1 to {@link Post#MAX_PAYLOAD_BYTES} bytes
     * @param photoCount how many photos will follow, 0 to {@link Post#MAX_PHOTOS}
     * @throws NotAMemberException      if the author is not a member – or the circle does not exist (deliberately the same)
     * @throws PostTooLargeException    if the payload is too large – nothing is written
     * @throws IllegalArgumentException if the payload is empty or the photo count is out of range – nothing is written
     * @throws PostIdTakenException     if the id belongs to a glimt that isn't the caller's own in this circle
     */
    @Transactional
    public CreatedPost createPost(UUID authorId, UUID circleId, UUID postId, byte[] payload, int photoCount) {
        Post post = new Post(postId, circleId, authorId, payload, photoCount);   // validates before anything is written

        if (postRepository.insertIfMemberAndAbsent(post.getId(), circleId, authorId, post.getPayload(), photoCount) == 1) {
            return new CreatedPost(storedPost(postId), true);
        }
        // 0 rows: either not a member, or the id was taken – told apart here, membership first
        if (!circleService.isMember(circleId, authorId)) {
            throw new NotAMemberException(circleId);
        }
        Post stored = storedPost(postId);
        if (!authorId.equals(stored.getAuthorId()) || !circleId.equals(stored.getCircleId())) {
            throw new PostIdTakenException();
        }
        return new CreatedPost(stored, false);
    }

    /**
     * One circle's feed, newest first (the server's time, then id) – only finished glimt, only for a member.
     *
     * <p>Membership is checked twice on purpose: first here, so a non-member or a removed member gets "not a member"
     * (the same 404 as a circle that doesn't exist – threat model 1), and again inside the query, so someone removed
     * between the two gets an empty page, never another circle's glimt. Which circle is read comes only from
     * {@code circleId} – the position says where, never which (threat model 7).
     *
     * @param after where the previous page ended, or {@code null} for the first page
     * @param size  glimt per page, 1 to {@link FeedPage#MAX_SIZE}
     * @throws NotAMemberException      if the caller is not a member – or the circle does not exist (deliberately the same)
     * @throws IllegalArgumentException if the page size is out of range
     */
    @Transactional(readOnly = true)
    public FeedPage findPosts(UUID userId, UUID circleId, @Nullable FeedPosition after, int size) {
        requirePageSize(size);
        if (!circleService.isMember(circleId, userId)) {
            throw new NotAMemberException(circleId);
        }
        FeedPosition from = after == null ? NEWEST : after;
        return pageOf(postRepository.findCirclePage(userId, circleId, from.createdAt(), from.postId(), size + 1), size);
    }

    /**
     * The All feed: every circle the caller is in now, newest first – only finished glimt. Leaving a circle takes its
     * glimt out of the next page at once. Someone in no circle gets an empty page.
     *
     * @param after where the previous page ended, or {@code null} for the first page
     * @param size  glimt per page, 1 to {@link FeedPage#MAX_SIZE}
     * @throws IllegalArgumentException if the page size is out of range
     */
    @Transactional(readOnly = true)
    public FeedPage findAllPosts(UUID userId, @Nullable FeedPosition after, int size) {
        requirePageSize(size);
        FeedPosition from = after == null ? NEWEST : after;
        return pageOf(postRepository.findAllPage(userId, from.createdAt(), from.postId(), size + 1), size);
    }

    /**
     * The API checks the page size too; this keeps the rule true for every caller of the service.
     */
    private static void requirePageSize(int size) {
        if (size < 1 || size > FeedPage.MAX_SIZE) {
            throw new IllegalArgumentException("A feed page holds 1 to " + FeedPage.MAX_SIZE + " glimt, was " + size);
        }
    }

    /**
     * The queries fetch one row more than the page holds: if it came, there is a next page, starting after the last
     * glimt shown.
     */
    private static FeedPage pageOf(List<Post> rows, int size) {
        if (rows.size() <= size) {
            return new FeedPage(rows, null);
        }
        List<Post> page = rows.subList(0, size);
        return new FeedPage(page, FeedPosition.of(page.getLast()));
    }

    /**
     * The glimt as stored, with its database values. Gone a moment after the insert failed (deleted at the same time)
     * counts as taken – the phone simply tries a new id.
     */
    private Post storedPost(UUID postId) {
        return postRepository.findById(postId).orElseThrow(PostIdTakenException::new);
    }
}
