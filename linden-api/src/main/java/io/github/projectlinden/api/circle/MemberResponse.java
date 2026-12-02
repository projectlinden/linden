package io.github.projectlinden.api.circle;

import io.github.projectlinden.core.circle.CircleMember;
import org.jspecify.annotations.Nullable;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * One member as the API returns it – exactly these four fields (SEC-002, "The member list"): no email, no readable
 * name, nothing from Keycloak. {@code userId} is for the web app only (marking "You", removing a member) – never shown.
 *
 * @param profile the sealed profile as Base64, or {@code null} if the member has none yet (shown as "Member")
 */
public record MemberResponse(UUID userId, String role, Instant joinedAt, byte @Nullable [] profile) {

    static MemberResponse from(CircleMember member) {
        return new MemberResponse(
                member.getId().userId(),
                roleName(member),
                Objects.requireNonNull(member.getJoinedAt()),   // read from the database, so it is set
                member.getProfile());
    }

    /**
     * The API's own names for the roles. No {@code default}: a new role (e.g. the invite right) stops the build here
     * until someone decides what the API calls it.
     */
    private static String roleName(CircleMember member) {
        return switch (member.getRole()) {
            case OWNER -> "owner";
            case MEMBER -> "member";
        };
    }
}
