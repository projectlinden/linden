package io.github.projectlinden.keycloak.theme;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Properties;
import java.util.Set;
import java.util.regex.MatchResult;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * The passkey page (UX-003 item 1) and its script. Keycloak checks the phone's answer; these tests guard what the page
 * shows and sends: no account named (rule E), no inline script (strict CSP), a way in that needs no script.
 */
class PasskeyPageTest {

    private static final String LOGIN_THEME = "theme/linden/login/";
    private static final Pattern MSG_KEY = Pattern.compile("msg\\(\"([A-Za-z0-9.]+)\"");
    private static final Pattern SCRIPT_TAG = Pattern.compile("<script[^>]*>.*?</script>", Pattern.DOTALL);
    private static final Pattern FREEMARKER_COMMENT = Pattern.compile("<#--.*?-->", Pattern.DOTALL);
    private static final Pattern JS_COMMENT = Pattern.compile("/\\*.*?\\*/|//[^\\n]*", Pattern.DOTALL);

    @Test
    void thePage_namesNoAccount_andListsNoPasskeys() throws IOException {
        // Rule E (security chat, condition a): the page is the same for everyone – Keycloak's own page would list the
        // account's passkeys when it knows the account.
        String page = page();

        assertThat(page).doesNotContain("authenticators").doesNotContain("isUserIdentified")
                .doesNotContain("authn_use_chk").doesNotContain("username");
        assertThat(script()).contains("allowCredentials: []").doesNotContain("authn_select");
    }

    @Test
    void theChallenge_reachesTheScript_onlyThroughDataAttributes_plainlyEscaped() throws IOException {
        // Security chat, condition d: data- attributes, FreeMarker's normal escaping, never ?no_esc.
        String page = page();

        assertThat(page).contains("data-challenge=\"${challenge}\"").contains("data-rp-id=\"${rpId}\"");
        assertThat(page).doesNotContain("?no_esc");
        assertThat(script()).contains("form.dataset");
    }

    @Test
    void thePage_loadsOnlyOurOwnScriptFile() throws IOException {
        // Strict CSP (script-src 'self'): no inline script, no import map, no on…= handlers.
        String page = page().toLowerCase(Locale.ROOT);

        assertThat(SCRIPT_TAG.matcher(page).results().map(MatchResult::group))
                .containsExactly("<script src=\"${url.resourcespath}/js/passkey.js\" defer></script>");
        assertThat(page).doesNotContainPattern("\\son[a-z]+=");
    }

    @Test
    void useACodeInstead_isAPlainFormButton_thatWorksWithoutScript() throws IOException {
        // A new phone, an old browser, scripts off: the way to the code never depends on passkey.js.
        assertThat(page()).containsSubsequence(
                "<form class=\"klon-buttons\" action=\"${url.loginAction}\" method=\"post\">",
                "name=\"action\" value=\"code\"", "</form>");
    }

    @Test
    void aBrowserWithoutPasskeys_stillReachesTheCode_withoutScriptForTheCode() throws IOException {
        // The way in for a browser without fingerprint or face is a plain form too – the script only shows it.
        assertThat(page()).containsSubsequence(
                "<form id=\"passkey-unsupported\"", "method=\"post\" hidden>", "name=\"action\" value=\"code\"",
                "</form>");
    }

    @Test
    void theNote_isOurOwnText_neverKeycloaksMessage() throws IOException {
        // Rule E, and a bug that got through (2026-12-29): Keycloak's "Please re-authenticate to continue" after
        // prompt=login showed in the note as if the passkey had failed. The note is only ever our one failure text.
        String page = page();

        assertThat(page).doesNotContain("message.summary");
        assertThat(page).containsSubsequence("<p class=\"klon-note\" role=\"alert\">${msg(\"passkeyFailed\")}</p>");
    }

    @Test
    void thePhonesAnswer_goesToOurStep_withTheActionPasskey() throws IOException {
        // PasskeyOrCodeAuthenticator only hands an answer to Keycloak's check when it comes as action=passkey.
        assertThat(page()).containsSubsequence(
                "<form id=\"webauth\"", "name=\"action\" value=\"passkey\"",
                "name=\"clientDataJSON\"", "name=\"authenticatorData\"", "name=\"signature\"",
                "name=\"credentialId\"", "name=\"userHandle\"", "name=\"error\"", "</form>");
    }


    @Test
    void thePasskeyScript_onlyAsksThePhone_andPostsItsOwnForm() throws IOException {
        String code = JS_COMMENT.matcher(script()).replaceAll("");

        assertThat(code).contains("navigator.credentials.get(").contains("form.submit()");
        assertThat(code)
                .doesNotContain("fetch(")
                .doesNotContain("XMLHttpRequest")
                .doesNotContain("sendBeacon")
                .doesNotContain("localStorage")
                .doesNotContain("sessionStorage")
                .doesNotContain("document.cookie")
                .doesNotContain("innerHTML")
                .doesNotContain("eval(")
                .doesNotContain("import ");
    }

    @Test
    void aCancelledPrompt_sendsOnlyTheErrorsName() throws IOException {
        // The browser's message can be long and in any language; Keycloak only needs to know that it failed.
        String code = JS_COMMENT.matcher(script()).replaceAll("");

        assertThat(code).contains("fill(\"error\", error && error.name ? error.name : \"Error\")");
        assertThat(code).doesNotContain("error.message");
    }

    @Test
    void everyTextOnThePage_hasAnEnglishMessage() throws IOException {
        Properties messages = englishMessages();
        Set<String> usedKeys = new LinkedHashSet<>();
        Matcher matcher = MSG_KEY.matcher(page());
        while (matcher.find()) {
            usedKeys.add(matcher.group(1));
        }

        assertThat(usedKeys).isNotEmpty();
        assertThat(messages.stringPropertyNames()).containsAll(usedKeys);
    }


    private static String page() throws IOException {
        return FREEMARKER_COMMENT.matcher(resource(LOGIN_THEME + "webauthn-authenticate.ftl")).replaceAll("");
    }

    private static String script() throws IOException {
        return resource(LOGIN_THEME + "resources/js/passkey.js");
    }

    private static Properties englishMessages() throws IOException {
        Properties messages = new Properties();
        try (InputStream in = open(LOGIN_THEME + "messages/messages_en.properties");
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
        InputStream in = PasskeyPageTest.class.getClassLoader().getResourceAsStream(path);
        assertThat(in).as(path + " is missing").isNotNull();
        return in;
    }
}
