package io.github.projectlinden.keycloak.theme;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashSet;
import java.util.Properties;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

class EmailCodePageTest {

    private static final String LOGIN_THEME = "theme/linden/login/";
    private static final Pattern MSG_KEY = Pattern.compile("msg\\(\"([A-Za-z0-9.]+)\"");
    private static final Pattern FREEMARKER_COMMENT = Pattern.compile("<#--.*?-->", Pattern.DOTALL);

    @Test
    void everyTextOnThePage_hasAnEnglishMessage() throws IOException {
        Properties messages = englishMessages();

        Set<String> usedKeys = new LinkedHashSet<>();
        Matcher matcher = MSG_KEY.matcher(pageWithoutComments());
        while (matcher.find()) {
            usedKeys.add(matcher.group(1));
        }

        assertThat(usedKeys).isNotEmpty();
        assertThat(messages.stringPropertyNames()).containsAll(usedKeys);
    }

    @Test
    void thePage_neverSwitchesOffEscaping() throws IOException {
        // ?no_esc would let a typed "address" with <script> run in the login page.
        // Comments are left out: the page's own warning about ?no_esc must not trip the test.
        assertThat(pageWithoutComments()).doesNotContain("?no_esc");
    }

    @Test
    void thePage_hasNoPasswordField() throws IOException {
        assertThat(pageWithoutComments()).doesNotContain("type=\"password\"");
    }

    @Test
    void messages_haveNoSingleApostrophe() throws IOException {
        // MessageFormat drops a single ' and everything up to the next one – write '' instead.
        Pattern lonelyApostrophe = Pattern.compile("(?<!')'(?!')");
        for (String key : englishMessages().stringPropertyNames()) {
            assertThat(englishMessages().getProperty(key)).as(key).doesNotContainPattern(lonelyApostrophe);
        }
    }

    @Test
    void theTheme_isRegisteredForKeycloak() throws IOException {
        assertThat(resource("META-INF/keycloak-themes.json")).contains("\"linden\"").contains("\"login\"");
        assertThat(resource(LOGIN_THEME + "theme.properties")).contains("parent=keycloak.v2");
    }

    private static String pageWithoutComments() throws IOException {
        String page = resource(LOGIN_THEME + "email-code.ftl");
        return FREEMARKER_COMMENT.matcher(page).replaceAll("");
    }

    private static Properties englishMessages() throws IOException {
        Properties messages = new Properties();
        try (InputStream in = open(LOGIN_THEME + "messages/messages_en.properties");
                Reader reader = new java.io.InputStreamReader(in, StandardCharsets.UTF_8)) {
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
        InputStream in = EmailCodePageTest.class.getClassLoader().getResourceAsStream(path);
        assertThat(in).as(path + " is missing").isNotNull();
        return in;
    }
}
