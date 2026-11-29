package io.github.projectlinden.api.invitation;

import io.github.projectlinden.core.invitation.NewInvitation;

import java.time.Instant;
import java.util.UUID;

/**
 * A just-created invitation – the only response that ever carries the token. {@link #toString()} hides it, so
 * logging this record does not leak it.
 */
public record CreatedInvitationResponse(UUID id, String token, Instant expiresAt) {

    static CreatedInvitationResponse from(NewInvitation invitation) {
        return new CreatedInvitationResponse(invitation.id(), invitation.token().value(), invitation.expiresAt());
    }

    @Override
    public String toString() {
        return "CreatedInvitationResponse[id=" + id + ", token=hidden, expiresAt=" + expiresAt + "]";
    }
}
