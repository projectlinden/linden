package io.github.projectlinden.keycloak.theme;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * Create a passkey (UX-003 item 7) and its failure page. Keycloak checks what the phone answers; these tests guard what
 * the pages run and send: no inline script (strict CSP), no switched-off escaping, and a label that never carries the
 * browser's identification text.
 */
class PasskeyCreatePageTest {

    private static final String LOGIN_THEME = "theme/linden/login/";
    private static final Pattern SCRIPT_TAG = Pattern.compile("<script[^>]*>.*?</script>", Pattern.DOTALL);
    private static final Pattern FREEMARKER_COMMENT = Pattern.compile("<#--.*?-->", Pattern.DOTALL);
    private static final Pattern JS_COMMENT = Pattern.compile("/\\*.*?\\*/|//[^\\n]*", Pattern.DOTALL);

    @Test
    void createPage_loadsOnlyOurOwnScriptFile() throws IOException {
        // Strict CSP (script-src 'self'): Keycloak's own page writes its settings into an inline module script.
        String page = page("webauthn-register.ftl").toLowerCase(Locale.ROOT);

        assertThat(SCRIPT_TAG.matcher(page).results().map(MatchResult::group))
                .containsExactly("<script src=\"${url.resourcespath}/js/passkey-create.js\" defer></script>");
        assertThat(page).doesNotContainPattern("\\son[a-z]+=");
        assertThat(page("webauthn-error.ftl").toLowerCase(Locale.ROOT))
                .doesNotContain("<script").doesNotContainPattern("\\son[a-z]+=");
    }

    @Test
    void createScript_onlyAsksThePhone_andPostsItsOwnForm() throws IOException {
        String code = script();

        assertThat(code).contains("navigator.credentials.create(").contains("form.submit()");
        assertThat(code)
                .doesNotContain("fetch(")
                .doesNotContain("XMLHttpRequest")
                .doesNotContain("sendBeacon")
                .doesNotContain("localStorage")
                .doesNotContain("sessionStorage")
                .doesNotContain("document.cookie")
                .doesNotContain("innerHTML")
                .doesNotContain("eval(")
                .doesNotContain("prompt(")
                .doesNotContain("error.message")
                .doesNotContain("import ");
    }

    @Test
    void thePasskeyLabel_neverHoldsTheBrowsersIdentificationText() throws IOException {
        // UX-003 item 7: only coarse words – the full text names the exact browser and system version. The text is
        // read once into "agent" and only tested against patterns; the label is only ever the coarse words.
        String code = script();

        assertThat(code).containsOnlyOnce("navigator.userAgent").contains("var agent = navigator.userAgent");
        assertThat(Pattern.compile("\\bagent\\b").matcher(code).results().count())
                .as("agent is used only in .test(agent)")
                .isEqualTo(1 + Pattern.compile("\\.test\\(agent\\)").matcher(code).results().count());
        assertThat(code).containsOnlyOnce("fill(\"authenticatorLabel\"")
                .contains("fill(\"authenticatorLabel\", coarseLabel(settings))");
    }

    @Test
    void createPages_neverSwitchOffEscaping() throws IOException {
        // The settings reach the script through data- attributes, escaped like every other text.
        assertThat(page("webauthn-register.ftl")).contains("data-challenge=\"${challenge}\"").doesNotContain("?no_esc");
        assertThat(page("webauthn-error.ftl")).doesNotContain("?no_esc").doesNotContain("kcSanitize");
    }

    private static String page(String name) throws IOException {
        return FREEMARKER_COMMENT.matcher(resource(LOGIN_THEME + name)).replaceAll("");
    }

    private static String script() throws IOException {
        return JS_COMMENT.matcher(resource(LOGIN_THEME + "resources/js/passkey-create.js")).replaceAll("");
    }

    private static String resource(String path) throws IOException {
        try (InputStream in = PasskeyCreatePageTest.class.getClassLoader().getResourceAsStream(path)) {
            assertThat(in).as(path + " is missing").isNotNull();
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
