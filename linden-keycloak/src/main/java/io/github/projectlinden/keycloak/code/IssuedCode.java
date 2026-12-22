package io.github.projectlinden.keycloak.code;

import java.time.Duration;
import java.time.Instant;
import java.util.regex.Pattern;

/**
 * A sent code as it is kept: only its fingerprint, when it stops working, and how many wrong tries it has had.
 */
public final class IssuedCode {

    public static final Duration LIFETIME = Duration.ofMinutes(10);
    public static final int MAX_WRONG_TRIES = 5;

    /**
     * Six ASCII digits – after removing spaces, also the no-break space some mail apps copy.
     */
    private static final Pattern SIX_DIGITS = Pattern.compile("[0-9]{6}");
    private static final Pattern SPACES = Pattern.compile("[\\s\\u00A0]");

    private final byte[] hash;
    private final Instant expiresAt;
    private final int wrongTries;

    IssuedCode(byte[] hash, Instant expiresAt, int wrongTries) {
        this.hash = hash.clone();
        this.expiresAt = expiresAt;
        this.wrongTries = wrongTries;
    }

    public static IssuedCode issue(byte[] hash, Instant now) {
        return new IssuedCode(hash, now.plus(LIFETIME), 0);
    }

    public CodeCheck check(String typed, KeyedHash hasher, Instant now) {
        if (wrongTries >= MAX_WRONG_TRIES) {
            return new CodeCheck(CodeCheck.Result.USED_UP, this);
        }
        if (!now.isBefore(expiresAt)) {
            return new CodeCheck(CodeCheck.Result.EXPIRED, this);
        }
        String withoutSpaces = SPACES.matcher(typed).replaceAll("");
        if (SIX_DIGITS.matcher(withoutSpaces).matches() && hasher.matches(withoutSpaces, hash)) {
            return new CodeCheck(CodeCheck.Result.CORRECT, this);
        }
        IssuedCode afterWrongTry = new IssuedCode(hash, expiresAt, wrongTries + 1);
        CodeCheck.Result result =
                afterWrongTry.wrongTries >= MAX_WRONG_TRIES ? CodeCheck.Result.USED_UP : CodeCheck.Result.WRONG;
        return new CodeCheck(result, afterWrongTry);
    }

    /**
     * Rebuilds a code from what was kept – for the store, never for making a new code (use issue).
     */
    public static IssuedCode restore(byte[] hash, Instant expiresAt, int wrongTries) {
        return new IssuedCode(hash, expiresAt, wrongTries);
    }

    public byte[] hash() {
        return hash.clone();
    }

    public Instant expiresAt() {
        return expiresAt;
    }

    public int wrongTries() {
        return wrongTries;
    }
}
