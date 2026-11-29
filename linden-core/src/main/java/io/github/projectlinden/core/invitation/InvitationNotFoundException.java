package io.github.projectlinden.core.invitation;

/**
 * No open invitation matches – unknown, expired, used or cancelled. All cases are deliberately the same, so nobody
 * learns which links exist. Never carries the token.
 */
public class InvitationNotFoundException extends RuntimeException {

    public InvitationNotFoundException() {
        super("No open invitation matches (unknown, expired, used or cancelled)");
    }
}
