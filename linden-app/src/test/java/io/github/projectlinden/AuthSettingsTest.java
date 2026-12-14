package io.github.projectlinden;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The API's login settings and Keycloak's realm file must agree – a token is accepted only with our issuer (the realm)
 * and our audience. The realm file writes them into every token, {@code application.properties} checks them.
 *
 * <p>Two things this guards: a rename that changes only one side (every call would get a {@code 401}), and a lost
 * {@code audiences} line (the API would accept any token from the realm – the account console's, a service account's –
 * and nothing else would turn red).
 */
class AuthSettingsTest {

    /** Maven runs the tests from the module's folder, so the realm file is one level up. */
    private static final Path REALM_FILE = Path.of("../keycloak/realm/app-realm.json");
    private static final String WEB_CLIENT = "web";

    private static Properties settings;
    private static JsonNode realm;

    @BeforeAll
    static void readBothFiles() throws IOException {
        settings = new Properties();
        try (InputStream in = AuthSettingsTest.class.getResourceAsStream("/application.properties")) {
            assertThat(in).as("application.properties on the classpath").isNotNull();
            settings.load(in);
        }
        realm = new ObjectMapper().readTree(Files.readString(REALM_FILE));
    }

    @Test
    @DisplayName("the API checks an audience – and it is the one the realm's web client writes into its tokens")
    void audience_isCheckedAndMatchesTheRealm() {
        // given
        String checked = settings.getProperty("spring.security.oauth2.resourceserver.jwt.audiences");
        String written = audienceWrittenFor(WEB_CLIENT);

        // then
        assertThat(checked).as("the audiences line in application.properties").isNotBlank();
        assertThat(checked).isEqualTo(written);
    }

    @Test
    @DisplayName("the API's default issuer is the realm in the realm file")
    void issuer_pointsToTheRealm() {
        // given – the value is "${LINDEN_AUTH_ISSUER_URI:<default>}"
        String issuer = settings.getProperty("spring.security.oauth2.resourceserver.jwt.issuer-uri");
        String realmName = realm.get("realm").asString();

        // then
        assertThat(issuer).endsWith("/realms/" + realmName + "}");
    }

    private static String audienceWrittenFor(String clientId) {
        JsonNode clients = realm.get("clients");
        for (int i = 0; i < clients.size(); i++) {
            JsonNode client = clients.get(i);
            if (!clientId.equals(client.get("clientId").asString())) {
                continue;
            }
            JsonNode mappers = client.path("protocolMappers");
            for (int j = 0; j < mappers.size(); j++) {
                JsonNode mapper = mappers.get(j);
                if ("oidc-audience-mapper".equals(mapper.get("protocolMapper").asString())) {
                    return mapper.get("config").get("included.custom.audience").asString();
                }
            }
        }
        throw new AssertionError("The realm file has no audience mapper on the client \"" + clientId + "\"");
    }
}
