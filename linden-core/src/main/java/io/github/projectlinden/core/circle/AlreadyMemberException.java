package io.github.projectlinden.core.circle;

import java.util.UUID;

/**
 * The user is already a member of this circle – e.g. a second tap on an invitation link. The link is not used up.
 */
public class AlreadyMemberException extends RuntimeException {

    public AlreadyMemberException(UUID circleId) {
        super("Already a member of circle " + circleId);
    }
}
