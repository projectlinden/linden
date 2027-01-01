package io.github.projectlinden.api.post;

/**
 * The phone sent back a feed cursor the server never made – 400. Carries nothing of what was sent, so it can never
 * reach an answer or a log.
 */
public class InvalidCursorException extends RuntimeException {

    public InvalidCursorException() {
        super("The feed cursor is not valid");
    }
}
