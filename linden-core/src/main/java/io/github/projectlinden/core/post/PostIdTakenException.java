package io.github.projectlinden.core.post;

/**
 * A glimt with the id the phone chose exists already, and it isn't the caller's own in this circle (SEC-024). The
 * phone chooses a new id and tries again. Carries no id, so it can never end up in an answer or a log.
 */
public class PostIdTakenException extends RuntimeException {

    public PostIdTakenException() {
        super("The post id is taken");
    }
}
