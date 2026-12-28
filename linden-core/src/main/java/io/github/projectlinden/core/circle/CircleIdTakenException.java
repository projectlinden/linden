package io.github.projectlinden.core.circle;

/**
 * A circle with the id the phone chose exists already, and the caller is not one of its members (SEC-024). The phone
 * chooses a new id and tries again. Carries no id, so it can never end up in an answer or a log.
 */
public class CircleIdTakenException extends RuntimeException {

    public CircleIdTakenException() {
        super("The circle id is taken");
    }
}
