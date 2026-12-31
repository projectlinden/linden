package io.github.projectlinden.api.post;

import io.github.projectlinden.core.post.Post;
import org.jspecify.annotations.Nullable;

import java.time.Instant;
import java.util.UUID;

/**
 * A glimt as the API returns it. {@code authorId} is empty once the author's account is deleted ("Former member");
 * {@code finished} is {@code false} while photos are still to come.
 */
public record PostResponse(UUID id, UUID circleId, @Nullable UUID authorId, @Nullable Instant createdAt,
                           byte[] payload, int photoCount, boolean finished) {

    static PostResponse from(Post post) {
        return new PostResponse(post.getId(), post.getCircleId(), post.getAuthorId(), post.getCreatedAt(),
                post.getPayload(), post.getPhotoCount(), post.isFinished());
    }
}
