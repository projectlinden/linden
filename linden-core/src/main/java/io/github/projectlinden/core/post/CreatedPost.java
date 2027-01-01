package io.github.projectlinden.core.post;

/**
 * The answer to "post this glimt": the glimt, and whether this call created it – {@code false} when it was the
 * author's own retry of a glimt that already exists.
 *
 * @param post    the glimt as stored
 * @param created {@code true} if this call created it
 */
public record CreatedPost(Post post, boolean created) {
}
