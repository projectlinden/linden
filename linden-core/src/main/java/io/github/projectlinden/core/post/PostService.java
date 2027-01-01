package io.github.projectlinden.core.post;

import io.github.projectlinden.core.circle.CircleService;
import io.github.projectlinden.core.circle.NotAMemberException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * The rules for glimt: posting them and, later, the feed and deleting.
 */
@Service
public class PostService {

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
     * The glimt as stored, with its database values. Gone a moment after the insert failed (deleted at the same time)
     * counts as taken – the phone simply tries a new id.
     */
    private Post storedPost(UUID postId) {
        return postRepository.findById(postId).orElseThrow(PostIdTakenException::new);
    }
}
