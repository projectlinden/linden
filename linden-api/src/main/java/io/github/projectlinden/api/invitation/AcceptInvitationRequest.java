package io.github.projectlinden.api.invitation;

import io.github.projectlinden.core.circle.CircleMember;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.jspecify.annotations.Nullable;

/**
 * The body of {@code POST /api/v1/invitations/accept}. No user field on purpose: who joins comes only from the login
 * token. The token's format is checked in core – a malformed token gets the same answer as an unknown one.
 *
 * @param token   the token from the link (after {@code #}) – required
 * @param profile the joining member's sealed profile, Base64 in JSON – optional
 */
public record AcceptInvitationRequest(
        @NotBlank @Nullable String token,
        @Size(min = 1, max = CircleMember.MAX_PROFILE_BYTES) byte @Nullable [] profile) {

    /**
     * Hides the token – a stray log line must never leak it.
     */
    @Override
    public String toString() {
        return "AcceptInvitationRequest[token=hidden, profile=" + (profile == null ? "none" : profile.length + " bytes") + "]";
    }
}
