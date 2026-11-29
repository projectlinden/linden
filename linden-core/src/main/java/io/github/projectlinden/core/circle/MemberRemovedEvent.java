package io.github.projectlinden.core.circle;

import java.util.UUID;

/**
 * Published by {@link CircleService#removeMember} after the removal, inside its transaction. Listeners (plain
 * {@code @EventListener}) run in the same transaction: their work and the removal succeed or fail together.
 * Known listener: invitations – all open invitations of the circle are cancelled (SEC-002).
 */
public record MemberRemovedEvent(UUID circleId, UUID removedUserId) {
}
