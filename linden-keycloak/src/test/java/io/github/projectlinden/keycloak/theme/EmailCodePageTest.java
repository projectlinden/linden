package io.github.projectlinden.keycloak.theme;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashSet;
import java.util.Properties;
import java.util.Set;
import java.util.regex.MatchResult;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

class EmailCodePageTest {

    private static final String LOGIN_THEME = "theme/linden/login/";
    private static final Pattern MSG_KEY = Pattern.compile("msg\\(\"([A-Za-z0-9.]+)\"");
    private static final Pattern SCRIPT_TAG = Pattern.compile("<script[^>]*>.*?</script>", Pattern.DOTALL);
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
    void theCodeStep_isOneFieldThePhoneCanFillFromTheEmail() throws IOException {
        String page = pageWithoutComments();

        assertThat(page).containsOnlyOnce("name=\"code\"");
        assertThat(page).contains("autocomplete=\"one-time-code\"").contains("inputmode=\"numeric\"");
    }

    @Test
    void theCodeStep_alwaysHasALogInButton_andLoadsOnlyOurOwnScriptFile() throws IOException {
        // Works with scripts off: the Log in button is always there, nothing submits for the person (UX-003 item 4).
        // The one script is our own file – no inline script and no on…= handlers, so a strict
        // Content-Security-Policy (script-src 'self') never has to allow inline code.
        String page = pageWithoutComments().toLowerCase(java.util.Locale.ROOT);

        assertThat(page).contains("value=\"check\"");
        assertThat(SCRIPT_TAG.matcher(page).results().map(MatchResult::group))
                .containsExactly("<script src=\"${url.resourcespath}/js/code-field.js\" defer></script>");
        assertThat(page).doesNotContainPattern("\\son[a-z]+=");
    }

    @Test
    void theCodeFieldScript_onlyTidiesTheField_neverSubmitsOrSendsAnything() throws IOException {
        String script = resource(LOGIN_THEME + "resources/js/code-field.js");

        assertThat(script).contains("getElementById(\"code\")").contains("replace(/\\D/g, \"\")");
        assertThat(script)
                .doesNotContain(".submit(")
                .doesNotContain("requestSubmit")
                .doesNotContain("fetch(")
                .doesNotContain("XMLHttpRequest")
                .doesNotContain("sendBeacon")
                .doesNotContain("localStorage");
    }

    @Test
    void bothSteps_areBuiltTopDown_withTheErrorBetweenTheFieldAndItsButton() throws IOException {
        // Pages where you type are built top down, so the phone's keyboard never covers the field or its button
        // (DESIGN.md § 4, 2026-12-24). The error is shown by the page itself, between the field and the button.
        String page = pageWithoutComments();

        assertThat(page).contains("bodyClass=\"klon-typing\"").contains("displayMessage=false");
        assertThat(page).containsSubsequence(
                "class=\"klon-code\"", "<@note/>", "value=\"check\"", "msg(\"emailCodeInfo\")", "value=\"resend\"");
        assertThat(page).containsSubsequence(
                "id=\"address\"", "<@note/>", "value=\"send\"", "value=\"back\"");
    }

    @Test
    void theError_isPlainlyEscaped() throws IOException {
        // The page shows the error itself now – escaped like every other text, never through ?no_esc.
        assertThat(pageWithoutComments()).contains("${message.summary}");
    }

    @Test
    void thePage_showsNotKeycloaksTryAnotherWay_butItsOwnBack() throws IOException {
        // The code step has no other way in; the address step has a plain Back to the passkey (UX-003 item 3) – our
        // own action, never Keycloak's choice of steps, and only when the login isn't someone joining.
        String page = pageWithoutComments();

        assertThat(page).contains("showAnotherWayIfPresent=false");
        assertThat(page).contains("name=\"action\" value=\"back\"").contains("<#if canGoBack!false>");
        assertThat(page).doesNotContain("authenticationExecution").doesNotContain("authenticationSelections");
    }

    @Test
    void theCodeField_isDescribedByTheGreyBox_forScreenReaders() throws IOException {
        // UX chat (2026-12-24): a screen reader reads where the code comes from together with the field.
        assertThat(pageWithoutComments())
                .contains("aria-describedby=\"email-code-info\"")
                .contains("<p id=\"email-code-info\" class=\"klon-info\">");
    }

    @Test
    void expiredAndTooManyTries_shareOneText() throws IOException {
        Properties messages = englishMessages();

        assertThat(messages.getProperty("emailCodeExpired")).isEqualTo(messages.getProperty("emailCodeUsedUp"));
    }

    @Test
    void theTheme_isRegisteredForKeycloak() throws IOException {
        assertThat(resource("META-INF/keycloak-themes.json")).contains("\"linden\"").contains("\"login\"");
        assertThat(resource(LOGIN_THEME + "theme.properties")).contains("parent=base");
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
