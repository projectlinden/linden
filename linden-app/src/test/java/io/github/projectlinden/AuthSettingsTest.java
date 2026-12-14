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
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The API's login settings and Keycloak's realm file must agree – a token is accepted only with our issuer (the realm)
 * and our audience. The realm file writes them into every token, {@code application.properties} checks them.
 *
 * <p>Two things this guards: a rename that changes only one side (every call would get a {@code 401}), and a lost
 * {@code audiences} line (the API would accept any token from the realm – the account console's, a service account's –
 * and nothing else would turn red).
 *
 * <p>It also guards what Keycloak may know about a person: <b>only the email</b> – never a name (VISION § 5; SEC-003).
 * The realm's user profile is read as an allow list, so any extra field turns the build red.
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

    @Test
    @DisplayName("Keycloak's user profile holds exactly username and email – never a name, nothing else (SEC-003)")
    void userProfile_allowsExactlyUsernameAndEmail() {
        // given
        JsonNode profile = userProfile();

        // then
        assertThat(attributeNames(profile)).containsExactlyInAnyOrder("username", "email");
        assertThat(profile.has("unmanagedAttributePolicy"))
                .as("unmanaged attributes stay disabled – no extra field by any side door, not even the Admin API")
                .isFalse();
    }

    @Test
    @DisplayName("people can see their email and username but never change them at login – only an admin can (SEC-003)")
    void emailAndUsername_editableByAdminsOnly() {
        // given
        JsonNode attributes = userProfile().get("attributes");

        // then
        for (int i = 0; i < attributes.size(); i++) {
            JsonNode attribute = attributes.get(i);
            assertThat(texts(attribute.path("permissions").path("edit")))
                    .as("who may edit " + attribute.get("name").asString())
                    .containsExactly("admin");
        }
        assertThat(realm.path("editUsernameAllowed").asBoolean()).isFalse();
    }

    @Test
    @DisplayName("Keycloak's separate update-email step stays off – the email changes only through an admin (SEC-003)")
    void updateEmailStep_staysOff() {
        // given – Keycloak 26 adds UPDATE_EMAIL switched off; only a realm file that lists it could switch it on.
        // Even when on, it skips itself while the email is read-only (UpdateEmail, Keycloak 26.8) – the permissions
        // test above guards that.
        JsonNode actions = realm.path("requiredActions");

        // then
        for (int i = 0; i < actions.size(); i++) {
            JsonNode action = actions.get(i);
            if ("UPDATE_EMAIL".equals(action.path("providerId").asString())
                    || "UPDATE_EMAIL".equals(action.path("alias").asString())) {
                assertThat(action.path("enabled").asBoolean()).as("UPDATE_EMAIL in the realm file").isFalse();
            }
        }
    }

    @Test
    @DisplayName("the email is the username – a username is never a name (SEC-002 safeguard 3)")
    void email_isTheUsername() {
        assertThat(realm.path("registrationEmailAsUsername").asBoolean()).isTrue();
    }

    /** The user profile lives as a JSON text inside the realm file's component settings. */
    private static JsonNode userProfile() {
        JsonNode providers = realm.path("components").path("org.keycloak.userprofile.UserProfileProvider");
        assertThat(providers.size()).as("the realm file sets its own user profile").isEqualTo(1);
        String config = providers.get(0).path("config").path("kc.user.profile.config").get(0).asString();
        return new ObjectMapper().readTree(config);
    }

    private static List<String> attributeNames(JsonNode profile) {
        List<String> names = new ArrayList<>();
        JsonNode attributes = profile.get("attributes");
        for (int i = 0; i < attributes.size(); i++) {
            names.add(attributes.get(i).get("name").asString());
        }
        return names;
    }

    private static List<String> texts(JsonNode array) {
        List<String> values = new ArrayList<>();
        for (int i = 0; i < array.size(); i++) {
            values.add(array.get(i).asString());
        }
        return values;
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
