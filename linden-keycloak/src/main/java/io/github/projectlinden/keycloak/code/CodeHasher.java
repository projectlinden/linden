package io.github.projectlinden.keycloak.code;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;

/**
 * Turns a code into its keyed fingerprint (HMAC-SHA256) – only the fingerprint is ever kept, never the code. Without
 * the key, the fingerprint is worthless: trying all million codes doesn't help.
 */
public final class CodeHasher {

    static final int MIN_KEY_BYTES = 32;
    private static final String ALGORITHM = "HmacSHA256";

    private final SecretKeySpec key;

    public CodeHasher(byte[] key) {
        if (key.length < MIN_KEY_BYTES) {
            throw new IllegalArgumentException("The code key must be at least " + MIN_KEY_BYTES + " bytes");
        }
        this.key = new SecretKeySpec(key.clone(), ALGORITHM);
    }

    public byte[] hash(String code) {
        try {
            Mac mac = Mac.getInstance(ALGORITHM);
            mac.init(key);
            return mac.doFinal(code.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HMAC-SHA256 is not available", e);
        }
    }

    /**
     * Constant time: how long the comparison takes says nothing about how many digits were right.
     */
    public boolean matches(String typedCode, byte[] storedHash) {
        return MessageDigest.isEqual(hash(typedCode), storedHash);
    }

    @Override
    public String toString() {
        return "CodeHasher[key=hidden]";
    }
}
