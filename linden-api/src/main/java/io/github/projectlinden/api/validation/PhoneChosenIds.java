package io.github.projectlinden.api.validation;

/**
 * Ids the phone chooses for new things (SEC-024) – one rule for how they must look.
 */
public final class PhoneChosenIds {

    /**
     * A UUID version 4 in its one written form: lower case, with dashes, the version digit {@code 4} and the variant
     * {@code 8}, {@code 9}, {@code a} or {@code b} – what {@code crypto.randomUUID()} makes. Read as text, not as
     * {@code UUID}: Java's {@code UUID.fromString} would also accept capitals, other versions and the all-zero id.
     */
    public static final String UUID_VERSION_4 =
            "[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}";

    private PhoneChosenIds() {
    }
}
