package io.github.projectlinden.keycloak.authenticator;

import io.github.projectlinden.keycloak.code.IssuedCode;
import org.keycloak.sessions.AuthenticationSessionModel;

import java.time.Instant;
import java.util.Base64;
import java.util.Optional;

/**
 * The sent code's state, kept in this login window's own notes on the server – never the code itself.
 */
public final class IssuedCodeNotes {

    static final String HASH = "email-code.hash";
    static final String EXPIRES_AT = "email-code.expires-at";
    static final String WRONG_TRIES = "email-code.wrong-tries";
    static final String TYPED_ADDRESS = "email-code.typed-address";

    private final AuthenticationSessionModel authSession;

    public IssuedCodeNotes(AuthenticationSessionModel authSession) {
        this.authSession = authSession;
    }

    public void save(IssuedCode code) {
        authSession.setAuthNote(HASH, Base64.getEncoder().encodeToString(code.hash()));
        authSession.setAuthNote(EXPIRES_AT, String.valueOf(code.expiresAt().toEpochMilli()));
        authSession.setAuthNote(WRONG_TRIES, String.valueOf(code.wrongTries()));
    }

    /**
     * Empty when no code was sent in this window – or when a note is broken: then the person simply starts again.
     */
    public Optional<IssuedCode> load() {
        String hash = authSession.getAuthNote(HASH);
        String expiresAt = authSession.getAuthNote(EXPIRES_AT);
        String wrongTries = authSession.getAuthNote(WRONG_TRIES);
        if (hash == null || expiresAt == null || wrongTries == null) {
            return Optional.empty();
        }
        try {
            return Optional.of(IssuedCode.restore(
                    Base64.getDecoder().decode(hash),
                    Instant.ofEpochMilli(Long.parseLong(expiresAt)),
                    Integer.parseInt(wrongTries)));
        } catch (IllegalArgumentException brokenNote) {
            return Optional.empty();
        }
    }

    public void saveTypedAddress(String typedAddress) {
        authSession.setAuthNote(TYPED_ADDRESS, typedAddress);
    }

    public Optional<String> typedAddress() {
        return Optional.ofNullable(authSession.getAuthNote(TYPED_ADDRESS));
    }

    public void clear() {
        authSession.removeAuthNote(HASH);
        authSession.removeAuthNote(EXPIRES_AT);
        authSession.removeAuthNote(WRONG_TRIES);
        authSession.removeAuthNote(TYPED_ADDRESS);
    }
}
