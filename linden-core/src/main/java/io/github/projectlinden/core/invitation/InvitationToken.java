package io.github.projectlinden.core.invitation;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.regex.Pattern;

/**
 * The secret in an invitation link ({@code …/bifrost#<token>}): 32 random bytes, written as 43 URL-safe characters.
 * <p>
 * Only its {@link #fingerprint() fingerprint} is stored. The value itself is sent to the inviter once and never
 * stored or logged – {@link #toString()} hides it.
 */
public record InvitationToken(String value) {

    private static final int RANDOM_BYTES = 32;
    private static final Pattern FORMAT = Pattern.compile("[A-Za-z0-9_-]{43}");
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Base64.Encoder ENCODER = Base64.getUrlEncoder().withoutPadding();

    public InvitationToken {
        if (!FORMAT.matcher(value).matches()) {
            // Never include the value: it may be a real token with a typo.
            throw new IllegalArgumentException("Invitation token has the wrong format");
        }
    }

    /**
     * A new token from 32 bytes of {@link SecureRandom}.
     */
    public static InvitationToken generate() {
        byte[] bytes = new byte[RANDOM_BYTES];
        RANDOM.nextBytes(bytes);
        return new InvitationToken(ENCODER.encodeToString(bytes));
    }

    /**
     * The SHA-256 of the token's text (its 43 ASCII characters) – 32 bytes, the only form that is stored.
     * Changing how this is computed makes every stored invitation unusable ({@code InvitationTokenTest} pins it).
     */
    public byte[] fingerprint() {
        try {
            return MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.US_ASCII));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }

    @Override
    public String toString() {
        return "InvitationToken[hidden]";
    }
}
