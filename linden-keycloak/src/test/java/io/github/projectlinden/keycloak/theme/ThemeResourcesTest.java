package io.github.projectlinden.keycloak.theme;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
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
