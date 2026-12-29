package io.github.projectlinden.keycloak.theme;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.net.JarURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.jar.JarFile;
import org.junit.jupiter.api.Test;

/**
 * Every email Keycloak ships is overridden by ours (SEC-021, ADR-0012): Klön never sends them, but if one ever went out
 * it must say only our line – never Keycloak's words or a link. Keycloak's list comes from its own themes jar, the same
 * version as the server, so an update that adds an email turns this red.
 */
class EmailTemplatesTest {

    private static final String KEYCLOAK_EMAIL = "theme/base/email/";
    private static final String OUR_EMAIL = "theme/linden/email/";

    @Test
    void everyEmailTemplateKeycloakShips_isOverriddenByOurs() throws IOException {
        List<String> keycloakTemplates = keycloakTemplates();

        assertThat(keycloakTemplates).as("Keycloak's templates – is keycloak-themes on the test classpath?").isNotEmpty();
        for (String template : keycloakTemplates) {
            String ours = OUR_EMAIL + template.substring(KEYCLOAK_EMAIL.length());
            assertThat(EmailTemplatesTest.class.getClassLoader().getResource(ours)).as(ours + " is missing").isNotNull();
        }
    }

    @Test
    void everyEmailSubjectKeycloakShips_isOverriddenByOurs() throws IOException {
        Properties keycloak = messages(KEYCLOAK_EMAIL + "messages/messages_en.properties");
        Properties ours = messages(OUR_EMAIL + "messages/messages_en.properties");

        List<String> subjects = keycloak.stringPropertyNames().stream().filter(key -> key.endsWith("Subject")).toList();
        assertThat(subjects).isNotEmpty();
        for (String subject : subjects) {
            assertThat(ours.getProperty(subject)).as(subject).isEqualTo("Klön");
        }
    }

    @Test
    void noneOfOurEmailTemplates_carriesALink() throws IOException {
        // SEC-021: a Klön email never carries a link, a button or a picture – so a fake one is easy to spot.
        for (String template : keycloakTemplates()) {
            String ours = OUR_EMAIL + template.substring(KEYCLOAK_EMAIL.length());
            assertThat(resource(ours).toLowerCase(Locale.ROOT)).as(ours)
                    .doesNotContain("http:").doesNotContain("https:").doesNotContain("www.").doesNotContain("href")
                    .doesNotContain("<a ").doesNotContain("<img").doesNotContain("<button").doesNotContain("${link")
                    .doesNotContain("url.");
        }
    }

    /** Keycloak's own email templates (text and html, the layout included), read from its themes jar. */
    private static List<String> keycloakTemplates() throws IOException {
        URL anyTemplate = EmailTemplatesTest.class.getClassLoader().getResource(KEYCLOAK_EMAIL + "text/password-reset.ftl");
        assertThat(anyTemplate).as("Keycloak's themes jar on the test classpath").isNotNull();
        try (JarFile jar = ((JarURLConnection) anyTemplate.openConnection()).getJarFile()) {
            return Collections.list(jar.entries()).stream()
                    .map(entry -> entry.getName())
                    .filter(name -> name.startsWith(KEYCLOAK_EMAIL + "text/") || name.startsWith(KEYCLOAK_EMAIL + "html/"))
                    .filter(name -> name.endsWith(".ftl"))
                    .sorted()
                    .toList();
        }
    }

    private static Properties messages(String path) throws IOException {
        Properties messages = new Properties();
        try (InputStream in = open(path); Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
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
        InputStream in = EmailTemplatesTest.class.getClassLoader().getResourceAsStream(path);
        assertThat(in).as(path + " is missing").isNotNull();
        return in;
    }
}
