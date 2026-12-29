package io.github.projectlinden.keycloak.authenticator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Properties;
import org.junit.jupiter.api.Test;

/**
 * The code email as it really goes out – built from the email theme's real messages file (UX-003, SEC-021).
 */
class CodeEmailTextTest {

    private static final String EMAIL_THEME = "theme/linden/email/";

    @Test
    void theRealEmail_startsItsSubjectWithTheCode_andShowsItOnItsOwnLine() throws IOException {
        // The code in the subject shows in the phone's notification (UX-003); KeycloakLoginIT reads it from there too.
        CodeEmailText email = CodeEmailText.from(messages(), "482 913");

        assertThat(email.subject()).startsWith("482 913 ");
        assertThat(email.body().lines()).contains("482 913");
    }

    @Test
    void theRealEmail_carriesNoLink() throws IOException {
        // SEC-021: a Klön email never carries a link or a button – so a fake one is easy to spot.
        CodeEmailText email = CodeEmailText.from(messages(), "482 913");

        String messagesFile = resource(EMAIL_THEME + "messages/messages_en.properties");
        for (String part : new String[] {email.subject(), email.body(), messagesFile}) {
            assertThat(part.toLowerCase(Locale.ROOT)).doesNotContain("http:").doesNotContain("https:")
                    .doesNotContain("www.").doesNotContain("<a ").doesNotContain("href").doesNotContain("<img");
        }
    }

    @Test
    void aMissingText_sendsNothing_neverAKeyName() {
        // A text lost in an update must stop the email, not send "emailCodeIntro" or half a message.
        Properties withoutOne = new Properties();
        withoutOne.setProperty(CodeEmailText.SUBJECT, "{0} is your code");

        assertThatThrownBy(() -> CodeEmailText.from(withoutOne, "482 913"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageNotContaining("emailCode");
    }

    @Test
    void everyTextTheEmailNeeds_isInTheTheme() throws IOException {
        assertThat(messages().stringPropertyNames()).containsAll(CodeEmailText.KEYS);
    }

    @Test
    void messages_haveNoApostrophe() throws IOException {
        // MessageFormat eats a single ' in the subject. Simply write without.
        Properties messages = messages();
        for (String key : messages.stringPropertyNames()) {
            assertThat(messages.getProperty(key)).as(key).doesNotContain("'");
        }
    }

    @Test
    void theTheme_isRegisteredForEmails() throws IOException {
        assertThat(resource("META-INF/keycloak-themes.json")).contains("\"email\"");
        assertThat(resource(EMAIL_THEME + "theme.properties")).contains("parent=keycloak");
    }

    private static Properties messages() throws IOException {
        Properties messages = new Properties();
        try (InputStream in = open(EMAIL_THEME + "messages/messages_en.properties");
                Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            messages.load(reader);
        }
        return messages;
    }

    private static String resource(String path) throws IOException {
        try (InputStream in = open(path)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static InputStream open(String path) {
        InputStream in = CodeEmailTextTest.class.getClassLoader().getResourceAsStream(path);
        assertThat(in).as(path + " is missing").isNotNull();
        return in;
    }
}
