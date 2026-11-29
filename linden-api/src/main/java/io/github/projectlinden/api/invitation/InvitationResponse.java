package io.github.projectlinden.api.invitation;

import io.github.projectlinden.core.invitation.Invitation;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * An open invitation in the owner's list: exactly these three fields – no token, no fingerprint (SEC-002).
 */
public record InvitationResponse(UUID id, Instant createdAt, Instant expiresAt) {

    static InvitationResponse from(Invitation invitation) {
        // read from the database, so both times are set
        return new InvitationResponse(invitation.getId(),
                Objects.requireNonNull(invitation.getCreatedAt()),
                Objects.requireNonNull(invitation.getExpiresAt()));
    }
}

