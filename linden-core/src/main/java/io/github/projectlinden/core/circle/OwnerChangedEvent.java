package io.github.projectlinden.core.circle;

import java.util.UUID;

/**
 * Published when ownership moves to another member (today: the owner left), inside that transaction. Listeners run
 * in the same transaction. Known listener: invitations – the previous owner's open invitations are cancelled
 * (SEC-002).
 */
public record OwnerChangedEvent(UUID circleId, UUID previousOwnerId, UUID newOwnerId) {
}
