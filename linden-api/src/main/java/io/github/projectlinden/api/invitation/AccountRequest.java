package io.github.projectlinden.api.invitation;

import io.github.projectlinden.core.invitation.AccountRequestService;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.jspecify.annotations.Nullable;

/**
 * The body of {@code POST /api/v1/invitations/account} – a new person asks for an account ({@link AccountRequestService}).
 * Nothing else: no name, no username, no password. The email's format is checked by {@code EmailAddress}.
 *
 * @param token the token from the link (after {@code #})
 * @param email where the code will go – used only to create the Keycloak account, never stored by us
 */
public record AccountRequest(
        @NotBlank @Nullable String token,
        @NotBlank @Size(max = 254) @Nullable String email) {

    /**
     * Hides both – a stray log line must never leak the token or the email.
     */
    @Override
    public String toString() {
        return "AccountRequest[token=hidden, email=hidden]";
    }
}
