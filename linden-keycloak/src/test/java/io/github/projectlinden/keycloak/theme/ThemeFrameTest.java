package io.github.projectlinden.keycloak.theme;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

class ThemeFrameTest {

    private static final String LOGIN_THEME = "theme/linden/login/";
    private static final Pattern FREEMARKER_COMMENT = Pattern.compile("<#--.*?-->", Pattern.DOTALL);
    private static final Pattern CSS_COMMENT = Pattern.compile("/\\*.*?\\*/", Pattern.DOTALL);
    private static final Pattern PROPERTIES_COMMENT = Pattern.compile("(?m)^\\s*#.*$");

    @Test
    void theFrameCss_usesTokensOnly_noRawColours() throws IOException {
        // Every colour comes from the app's tokens.css – so light, dark and the brand can never drift from the app.
        String css = CSS_COMMENT.matcher(resource(LOGIN_THEME + "resources/css/frame.css")).replaceAll("");

        assertThat(css).doesNotContainPattern("#[0-9a-fA-F]{3,8}\\b").doesNotContainPattern("\\b(rgb|rgba|hsl|hsla)\\(");
    }

    @Test
    void theFrame_neverLoadsAnythingFromElsewhere() throws IOException {
        String template = withoutComments(resource(LOGIN_THEME + "template.ftl"));
        String css = resource(LOGIN_THEME + "resources/css/frame.css");

        for (String part : new String[] {template, css}) {
            assertThat(part).doesNotContain("http:").doesNotContain("https:").doesNotContain("//cdn");
        }
    }

    @Test
    void theFrame_showsNoTraceOfKeycloak() throws IOException {
        // People never know Keycloak exists (UX-003): no name, no logo, no "Sign in to …" in the tab.
        String template = withoutComments(resource(LOGIN_THEME + "template.ftl")).toLowerCase(Locale.ROOT);

        assertThat(template).doesNotContain("keycloak").doesNotContain("powered by");
        // The tab's title is always one of our texts: pageTitle by default ("Klön"), or the page's own ("Log in – Klön").
        assertThat(template).contains("<title>${msg(pagetitlekey)}</title>").contains("pagetitlekey=\"pagetitle\"");
    }

    @Test
    void theFrame_loadsNoPatternFly_onlyOurStyles() throws IOException {
        // Settings only – the file's comments may name what it leaves out.
        String properties = PROPERTIES_COMMENT.matcher(resource(LOGIN_THEME + "theme.properties")).replaceAll("");

        assertThat(properties).contains("styles=css/fonts.css css/tokens.css css/frame.css");
        assertThat(properties).doesNotContain("stylesCommon").doesNotContainIgnoringCase("patternfly");
    }

    @Test
    void theTabIcon_isOursAndLocal() throws IOException {
        assertThat(withoutComments(resource(LOGIN_THEME + "template.ftl"))).contains("${url.resourcesPath}/img/favicon.svg");
        assertThat(resource(LOGIN_THEME + "resources/img/favicon.svg")).contains("<svg");
    }

    private static String withoutComments(String template) {
        return FREEMARKER_COMMENT.matcher(template).replaceAll("");
    }

    private static String resource(String path) throws IOException {
        try (InputStream in = ThemeFrameTest.class.getClassLoader().getResourceAsStream(path)) {
            assertThat(in).as(path + " is missing").isNotNull();
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
