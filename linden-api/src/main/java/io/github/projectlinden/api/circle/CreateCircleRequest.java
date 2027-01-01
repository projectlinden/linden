package io.github.projectlinden.api.circle;

import io.github.projectlinden.core.circle.Circle;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.jspecify.annotations.Nullable;

import static io.github.projectlinden.api.validation.PhoneChosenIds.UUID_VERSION_4;

/**
 * The body of {@code POST /api/v1/circles}. Both fields may be missing or wrong in a bad request, so validation checks
 * them before anything else runs.
 *
 * @param id      the circle's id, chosen by the creator's phone (SEC-024) – only a UUID version 4, written the one way
 * @param payload the sealed circle name – Base64 in JSON
 */
public record CreateCircleRequest(
        @NotNull @Pattern(regexp = UUID_VERSION_4) @Nullable String id,
        @NotNull @Size(min = 1, max = Circle.MAX_PAYLOAD_BYTES) byte @Nullable [] payload) {

}
