package io.github.projectlinden.api.invitation;

import java.util.UUID;

/**
 * The answer to accepting: only the circle's id. The web app then fetches the circle as a member – never trusting the
 * names in the link (SEC-002 9.1c).
 */
public record AcceptedInvitationResponse(UUID circleId) {
}
