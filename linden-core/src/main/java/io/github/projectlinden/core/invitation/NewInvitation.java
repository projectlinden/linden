package io.github.projectlinden.core.invitation;

import java.time.Instant;
import java.util.UUID;

/**
 * A just-created invitation – the only time its token exists outside the link. {@link InvitationToken#toString()}
 * hides the value, so logging this record does not leak it.
 */
public record NewInvitation(UUID id, InvitationToken token, Instant expiresAt) {
}
