package io.github.projectlinden.core.post;

/**
 * What one photo upload led to.
 *
 * @param glimtFinished whether this was the last missing file – the glimt now shows in the feed
 */
public record FileUpload(boolean glimtFinished) {
}
