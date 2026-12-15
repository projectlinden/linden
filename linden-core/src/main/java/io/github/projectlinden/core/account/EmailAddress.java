package io.github.projectlinden.core.account;

import java.util.Locale;

/**
 * An email address, checked and normalised once (trimmed, lower case – Keycloak compares them that way too).
 * Deliberately loose: the real check is the code in the email. {@link #toString()} hides it.
 */
public record EmailAddress(String value) {

    private static final int MAX_LENGTH = 254;

    public EmailAddress {
        value = value.strip().toLowerCase(Locale.ROOT);
        int at = value.indexOf('@');
        boolean wellFormed = value.length() <= MAX_LENGTH
                && at > 0
                && at == value.lastIndexOf('@')
                && at < value.length() - 1
                && value.chars().noneMatch(c -> Character.isWhitespace(c) || Character.isISOControl(c));
        if (!wellFormed) {
            // Never include the value – it is personal data.
            throw new IllegalArgumentException("Email address has the wrong format");
        }
    }

    @Override
    public String toString() {
        return "EmailAddress[hidden]";
    }
}
