package io.github.projectlinden.keycloak.code;

import java.security.SecureRandom;
import java.util.Locale;

/**
 * Six digits from a secure random source (ADR-0012).
 */
public final class CodeGenerator {

    private static final int UPPER_BOUND = 1_000_000;

    private final SecureRandom random;

    public CodeGenerator() {
        this(new SecureRandom());
    }

    // For tests only: a random source that answers what the test needs.
    CodeGenerator(SecureRandom random) {
        this.random = random;
    }

    public String newCode() {
        return String.format(Locale.ROOT, "%06d", random.nextInt(UPPER_BOUND));
    }
}
