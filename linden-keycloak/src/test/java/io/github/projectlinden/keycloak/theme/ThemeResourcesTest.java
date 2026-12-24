package io.github.projectlinden.keycloak.theme;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

class ThemeResourcesTest {

    private static final String RESOURCES = "theme/linden/login/resources/";
    private static final Path APP_TOKENS = Path.of("../web/linden-web/src/styles/tokens.css");

    @Test
    void tokens_inTheJar_areExactlyTheAppsTokens() throws IOException {
        // One source of truth: the build copies the app's tokens.css – this proves the copy happened and is unchanged.
        byte[] appTokens = Files.readAllBytes(APP_TOKENS);

        assertThat(bytes(RESOURCES + "css/tokens.css")).isEqualTo(appTokens);
    }

    @Test
    void tokens_haveNoSecondCopyInTheSourceFolder() {
        // A committed copy next to the theme would be a second truth that can drift.
        assertThat(Path.of("src/main/resources/" + RESOURCES + "css/tokens.css")).doesNotExist();
    }

    @Test
    void everyFontTheCssNames_isInTheTheme() throws IOException {
        String fontsCss = new String(bytes(RESOURCES + "css/fonts.css"), StandardCharsets.UTF_8);
        Matcher url = Pattern.compile("url\\(\\.\\./fonts/([^)]+)\\)").matcher(fontsCss);

        int found = 0;
        while (url.find()) {
            assertThat(bytes(RESOURCES + "fonts/" + url.group(1))).as(url.group(1)).isNotEmpty();
            found++;
        }
        assertThat(found).as("fonts named in fonts.css").isGreaterThanOrEqualTo(2);
    }

    @Test
    void theFonts_comeWithTheirLicence() throws IOException {
        assertThat(new String(bytes(RESOURCES + "fonts/OFL.txt"), StandardCharsets.UTF_8))
                .contains("SIL Open Font License");
    }

    @Test
    void theFonts_areNeverFetchedFromElsewhere() throws IOException {
        // Self-hosted: a font service would learn who opens the login page, and when.
        String fontsCss = new String(bytes(RESOURCES + "css/fonts.css"), StandardCharsets.UTF_8);

        assertThat(fontsCss).doesNotContain("http:").doesNotContain("https:").doesNotContain("//fonts.");
    }

    private static byte[] bytes(String path) throws IOException {
        try (InputStream in = ThemeResourcesTest.class.getClassLoader().getResourceAsStream(path)) {
            assertThat(in).as(path + " is missing from the jar").isNotNull();
            return in.readAllBytes();
        }
    }
}
