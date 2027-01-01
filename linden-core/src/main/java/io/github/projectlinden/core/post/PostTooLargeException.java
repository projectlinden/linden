package io.github.projectlinden.core.post;

/**
 * The sealed glimt is larger than {@link Post#MAX_PAYLOAD_BYTES} – nothing is stored. Carries no size and no content,
 * so nothing from the phone can reach a log line.
 */
public class PostTooLargeException extends RuntimeException {

    public PostTooLargeException() {
        super("The post payload is too large");
    }
}
