package io.github.projectlinden.keycloak.authenticator;

import java.text.MessageFormat;
import java.util.List;
import java.util.Locale;
import java.util.Properties;

/**
 * The code email's words (UX-003, finished 2026-12-23), put together from the email theme's messages – plain text only,
 * never an HTML part (SEC-021: no links, buttons or pictures, so a fake email with a link is easy to spot).
 *
 * <p>Built here rather than with a Keycloak template: Keycloak 26's template mail always renders an HTML part too, and
 * fails without one. Our texts go straight to Keycloak's mail sender, which sends a text-only email.
 */
record CodeEmailText(String subject, String body) {

    static final String SUBJECT = "emailCodeSubject";
    static final String INTRO = "emailCodeIntro";
    static final String EXPIRY = "emailCodeExpiry";
    static final String NEVER_SHARE = "emailCodeNeverShare";
    static final String NOT_YOU = "emailCodeNotYou";
    static final String SIGNATURE = "emailCodeSignature";
    static final List<String> KEYS = List.of(SUBJECT, INTRO, EXPIRY, NEVER_SHARE, NOT_YOU, SIGNATURE);

    /** The email for one code – {@code spacedCode} as the person reads it ("482 913"). */
    static CodeEmailText from(Properties messages, String spacedCode) {
        String subject = new MessageFormat(text(messages, SUBJECT), Locale.ENGLISH).format(new Object[] {spacedCode});
        String body = String.join("\n",
                text(messages, INTRO),
                "",
                spacedCode,
                "",
                text(messages, EXPIRY),
                "",
                text(messages, NEVER_SHARE),
                text(messages, NOT_YOU),
                "",
                text(messages, SIGNATURE));
        return new CodeEmailText(subject, body);
    }

    private static String text(Properties messages, String key) {
        String text = messages.getProperty(key);
        if (text == null || text.isBlank()) {
            // Never send a key name or half an email – the sender logs this failure's type only.
            throw new IllegalStateException("A text of the code email is missing");
        }
        return text;
    }
}
