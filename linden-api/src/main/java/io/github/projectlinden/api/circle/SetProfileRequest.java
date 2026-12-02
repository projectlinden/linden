package io.github.projectlinden.api.circle;

import io.github.projectlinden.core.circle.CircleMember;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.jspecify.annotations.Nullable;

/**
 * The body of {@code PUT /api/v1/circles/{circleId}/members/me/profile}. Exactly one field: who is changed comes only
 * from the login token, so there is nothing to smuggle in.
 *
 * @param profile the sealed profile – Base64 in JSON; may be missing in a bad request, so validation checks it
 */
public record SetProfileRequest(
        @NotNull @Size(min = 1, max = CircleMember.MAX_PROFILE_BYTES) byte @Nullable [] profile) {
}
