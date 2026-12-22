package io.github.projectlinden.keycloak.theme;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

class CodeEmailTemplateTest {

    private static final String EMAIL_THEME = "theme/linden/email/";
    private static final List<String> TEMPLATES =
            List.of(EMAIL_THEME + "html/email-code.ftl", EMAIL_THEME + "text/email-code.ftl");
    private static final Pattern MSG_KEY = Pattern.compile("msg\\(\"([A-Za-z0-9.]+)\"");
    private static final Pattern FREEMARKER_COMMENT = Pattern.compile("<#--.*?-->", Pattern.DOTALL);

    @Test
    void noLinkInAnyPartOfTheEmail() throws IOException {
        // SEC-021: a Klön email never carries a link or a button – so a fake one is easy to spot.
        for (String part : everyPartOfTheEmail()) {
            String lower = part.toLowerCase(Locale.ROOT);
            assertThat(lower).doesNotContain("http:").doesNotContain("https:").doesNotContain("www.")
                    .doesNotContain("<a ").doesNotContain("href").doesNotContain("<img").doesNotContain("<button");
        }
    }

    @Test
    void bothVersions_showTheCode() throws IOException {
        for (String template : TEMPLATES) {
            assertThat(withoutComments(resource(template))).as(template).contains("${code}");
        }
    }

    @Test
    void everyTextInTheTemplates_hasAnEnglishMessage() throws IOException {
        Set<String> usedKeys = new LinkedHashSet<>();
        for (String template : TEMPLATES) {
            Matcher matcher = MSG_KEY.matcher(withoutComments(resource(template)));
            while (matcher.find()) {
                usedKeys.add(matcher.group(1));
            }
        }

        assertThat(usedKeys).isNotEmpty();
        assertThat(messages().stringPropertyNames()).containsAll(usedKeys);
    }

    @Test
    void theSubject_startsWithTheCode() throws IOException {
        // "482 913 is your code" – readable on a lock screen without opening the email (decided 2026-12-13).
        assertThat(messages().getProperty("emailCodeSubject")).startsWith("{0} ");
    }

    @Test
    void theEmail_saysNeverShareAndWhatToDoIfItWasNotYou() throws IOException {
        Properties messages = messages();

        assertThat(messages.getProperty("emailCodeNeverShare")).contains("Never share");
        assertThat(messages.getProperty("emailCodeNotYou")).contains("ignore this email");
    }

    @Test
    void theTextVersion_isPlainText() throws IOException {
        assertThat(resource(EMAIL_THEME + "text/email-code.ftl")).startsWith("<#ftl output_format=\"plainText\">");
    }

    @Test
    void theHtmlVersion_neverSwitchesOffEscaping() throws IOException {
        assertThat(withoutComments(resource(EMAIL_THEME + "html/email-code.ftl"))).doesNotContain("?no_esc");
    }

    @Test
    void messages_haveNoApostrophe() throws IOException {
        // MessageFormat eats a single ' – and email clients show an escaped one as &#39;. Simply write without.
        for (String key : messages().stringPropertyNames()) {
            assertThat(messages().getProperty(key)).as(key).doesNotContain("'");
        }
    }

    @Test
    void theTheme_isRegisteredForEmails() throws IOException {
        assertThat(resource("META-INF/keycloak-themes.json")).contains("\"email\"");
        assertThat(resource(EMAIL_THEME + "theme.properties")).contains("parent=keycloak");
    }

    private static List<String> everyPartOfTheEmail() throws IOException {
        return List.of(
                resource(TEMPLATES.get(0)),
                resource(TEMPLATES.get(1)),
                resource(EMAIL_THEME + "messages/messages_en.properties"));
    }

    private static String withoutComments(String template) {
        return FREEMARKER_COMMENT.matcher(template).replaceAll("");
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
        InputStream in = CodeEmailTemplateTest.class.getClassLoader().getResourceAsStream(path);
        assertThat(in).as(path + " is missing").isNotNull();
        return in;
    }
}
