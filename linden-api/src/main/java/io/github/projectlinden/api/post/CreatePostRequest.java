package io.github.projectlinden.api.post;

import io.github.projectlinden.core.post.Post;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.jspecify.annotations.Nullable;

import static io.github.projectlinden.api.validation.PhoneChosenIds.UUID_VERSION_4;

/**
 * The body of {@code POST /api/v1/circles/{circleId}/posts}. There is deliberately no author field: the author is
 * always the token's {@code sub} (threat model 10) – an extra field in the JSON is simply ignored.
 *
 * @param id         the glimt's id, chosen by the author's phone (SEC-024)
 * @param payload    the sealed glimt – Base64 in JSON. No upper limit here: that rule lives in {@link Post} and
 *                   becomes 413, not 400
 * @param photoCount how many photos will follow, 0 to {@link Post#MAX_PHOTOS}
 */
public record CreatePostRequest(
        @NotNull @Pattern(regexp = UUID_VERSION_4) @Nullable String id,
        @NotNull @Size(min = 1) byte @Nullable [] payload,
        @NotNull @Min(0) @Max(Post.MAX_PHOTOS) @Nullable Integer photoCount) {
}
