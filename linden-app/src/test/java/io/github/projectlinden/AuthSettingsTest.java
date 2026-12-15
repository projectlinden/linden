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
    private static final String ACCOUNTS_CLIENT = "accounts";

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

    @Test
    @DisplayName("the service account `accounts` is confidential and can't log anyone in – it only gets its own token")
    void accountsClient_isAConfidentialServiceAccountOnly() {
        // given
        JsonNode client = client(ACCOUNTS_CLIENT);

        // then
        assertThat(client.path("publicClient").asBoolean()).as("publicClient").isFalse();
        assertThat(client.path("serviceAccountsEnabled").asBoolean()).as("serviceAccountsEnabled").isTrue();
        assertThat(client.path("standardFlowEnabled").asBoolean()).as("standardFlowEnabled").isFalse();
        assertThat(client.path("implicitFlowEnabled").asBoolean()).as("implicitFlowEnabled").isFalse();
        assertThat(client.path("directAccessGrantsEnabled").asBoolean()).as("directAccessGrantsEnabled").isFalse();
        assertThat(client.path("secret").asString())
                .as("the secret comes from the environment – never a value in Git")
                .isEqualTo("${LINDEN_ACCOUNTS_CLIENT_SECRET}");
    }

    @Test
    @DisplayName("the service account's roles are exactly manage-users – any other role fails (SEC-002 safeguard 7)")
    void accountsServiceAccount_hasExactlyManageUsers() {
        // given
        JsonNode serviceAccount = serviceAccountOf(ACCOUNTS_CLIENT);
        JsonNode clientRoles = serviceAccount.path("clientRoles");

        // then
        assertThat(clientRoles.size()).as("clients the service account has roles in").isEqualTo(1);
        assertThat(clientRoles.has("realm-management")).as("roles in realm-management").isTrue();
        assertThat(texts(clientRoles.path("realm-management"))).containsExactly("manage-users");
        assertThat(texts(serviceAccount.path("realmRoles"))).as("realm roles").isEmpty();
        assertThat(serviceAccount.has("groups")).as("groups").isFalse();
    }

    @Test
    @DisplayName("the service account's token is an Admin API token – with sub – and can carry at most manage-users")
    void accountsClient_tokenHasExactlyTheScopesItNeeds() {
        // given
        JsonNode client = client(ACCOUNTS_CLIENT);

        // then – Keycloak 26.8 only accepts Admin API tokens with the scope kc-admin-api; basic brings the sub
        assertThat(texts(client.path("defaultClientScopes"))).containsExactlyInAnyOrder("basic", "kc-admin-api");
        assertThat(texts(client.path("optionalClientScopes"))).as("optional scopes").isEmpty();
        // no full scope: the token carries only the roles mapped below, even if the account ever had more
        assertThat(client.path("fullScopeAllowed").asBoolean()).as("fullScopeAllowed").isFalse();
        JsonNode mappings = realm.path("clientScopeMappings").path("realm-management");
        assertThat(mappings.size()).as("clients with realm-management roles in their scope").isEqualTo(1);
        assertThat(mappings.get(0).path("client").asString()).isEqualTo(ACCOUNTS_CLIENT);
        assertThat(texts(mappings.get(0).path("roles"))).containsExactly("manage-users");
    }

    @Test
    @DisplayName("only accounts may get Admin API tokens – kc-admin-api on no other client, default or optional (SEC-002)")
    void adminApiScope_onlyOnTheAccountsClient() {
        // given – an allow list across every client in the file, so a client added later is checked too
        List<String> clientsWithAdminApi = new ArrayList<>();
        JsonNode clients = realm.get("clients");
        for (int i = 0; i < clients.size(); i++) {
            JsonNode client = clients.get(i);
            if (texts(client.path("defaultClientScopes")).contains("kc-admin-api")
                    || texts(client.path("optionalClientScopes")).contains("kc-admin-api")) {
                clientsWithAdminApi.add(client.get("clientId").asString());
            }
        }

        // then – a person's login (web) can never be used on the Admin API
        assertThat(clientsWithAdminApi).containsExactly(ACCOUNTS_CLIENT);
    }

    @Test
    @DisplayName("no refresh token for accounts – a leaked token dies within minutes and can't be renewed (SEC-002)")
    void accountsClient_getsNoRefreshToken() {
        assertThat(client(ACCOUNTS_CLIENT).path("attributes").path("client_credentials.use_refresh_token").asString())
                .isEqualTo("false");
    }

    @Test
    @DisplayName("the API uses the realm's service account – the client in application.properties is the one with manage-users")
    void accountsClient_isTheOneTheApiUses() {
        assertThat(settings.getProperty("linden.keycloak.client-id")).isEqualTo(ACCOUNTS_CLIENT);
        assertThat(settings.getProperty("linden.keycloak.client-secret"))
                .as("the secret only from the environment")
                .startsWith("${LINDEN_ACCOUNTS_CLIENT_SECRET");
    }

    @Test
    @DisplayName("every change through the Admin API leaves a trail – without the request's content (SEC-002)")
    void adminEvents_areOnWithoutDetails() {
        assertThat(realm.path("adminEventsEnabled").asBoolean()).as("admin events").isTrue();
        assertThat(realm.path("adminEventsDetailsEnabled").asBoolean())
                .as("details would put the email into the event log")
                .isFalse();
    }

    private static JsonNode client(String clientId) {
        JsonNode clients = realm.get("clients");
        for (int i = 0; i < clients.size(); i++) {
            if (clientId.equals(clients.get(i).get("clientId").asString())) {
                return clients.get(i);
            }
        }
        throw new AssertionError("The realm file has no client \"" + clientId + "\"");
    }

    private static JsonNode serviceAccountOf(String clientId) {
        JsonNode users = realm.path("users");
        for (int i = 0; i < users.size(); i++) {
            if (clientId.equals(users.get(i).path("serviceAccountClientId").asString())) {
                return users.get(i);
            }
        }
        throw new AssertionError("The realm file has no service account for \"" + clientId + "\"");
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
