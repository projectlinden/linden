package io.github.projectlinden.keycloak;

import io.github.projectlinden.core.account.AccountAlreadyExistsException;
import io.github.projectlinden.core.account.AccountProvisioningUnavailableException;
import io.github.projectlinden.core.account.EmailAddress;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.utility.DockerImageName;
import org.testcontainers.utility.MountableFile;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

/**
 * The adapter against a real Keycloak – the same pinned image as {@code docker-compose.yml}, with the real realm file.
 * It proves what the realm file can only promise: the account looks exactly as intended, and the service account
 * {@code accounts} can't do more than create and manage users (SEC-002 safeguard 7, the security chat's five checks).
 */
class KeycloakAccountProvisioningIT {

    private static final Path COMPOSE_FILE = Path.of("../docker-compose.yml");
    private static final Path REALM_FILE = Path.of("../keycloak/realm/app-realm.json");
    // Our Keycloak plugin – the realm's login flow and themes need it, just as in docker-compose.yml
    private static final Path PLUGIN_JAR = Path.of("../linden-keycloak/target/keycloak-providers/linden-keycloak.jar");
    // 32 bytes, obviously fake on purpose – encoded here, so no random-looking text sits in Git (gitleaks)
    private static final String CODE_KEY = Base64.getEncoder()
            .encodeToString("fake-code-key-000-000-000-000-00".getBytes(StandardCharsets.UTF_8));
    // Obviously fake on purpose – gitleaks
    private static final String SECRET = "fake-client-secret-000";
    private static final String ADMIN = "test-admin";
    private static final String ADMIN_PASSWORD = "fake-admin-password-000";
    private static final ObjectMapper JSON = new ObjectMapper();

    private static GenericContainer<?> keycloak;
    private static String baseUrl;
    private static KeycloakAdminSettings settings;
    private static RestClient http;

    @BeforeAll
    static void startKeycloak() throws IOException {
        assertThat(Files.exists(PLUGIN_JAR))
                .as("the plugin jar is missing – build linden-keycloak first (./mvnw -pl linden-keycloak package)")
                .isTrue();
        keycloak = new GenericContainer<>(DockerImageName.parse(keycloakImageFromCompose()))
                .withCommand("start-dev", "--import-realm")
                .withEnv("KC_BOOTSTRAP_ADMIN_USERNAME", ADMIN)
                .withEnv("KC_BOOTSTRAP_ADMIN_PASSWORD", ADMIN_PASSWORD)
                .withEnv("LINDEN_ACCOUNTS_CLIENT_SECRET", SECRET)
                // The same settings Compose gives Keycloak; no mail server here – this test sends no email
                .withEnv("KC_SPI_AUTHENTICATOR__PASSKEY_OR_CODE__CODE_KEY", CODE_KEY)
                .withEnv("LINDEN_SMTP_HOST", "localhost")
                .withEnv("LINDEN_SMTP_PORT", "1025")
                .withEnv("LINDEN_SMTP_FROM", "login@example.org")
                .withEnv("LINDEN_PASSKEY_RP_ID", "localhost")
                .withCopyFileToContainer(MountableFile.forHostPath(PLUGIN_JAR), "/opt/keycloak/providers/linden-keycloak.jar")
                .withCopyFileToContainer(MountableFile.forHostPath(REALM_FILE), "/opt/keycloak/data/import/app-realm.json")
                .withExposedPorts(8080)
                .waitingFor(Wait.forHttp("/realms/app").forPort(8080).withStartupTimeout(Duration.ofMinutes(3)));
        keycloak.start();
        baseUrl = "http://" + keycloak.getHost() + ":" + keycloak.getMappedPort(8080);
        settings = settingsWithSecret(SECRET);
        http = RestClient.create();
    }

    @AfterAll
    static void stopKeycloak() {
        if (keycloak != null) {
            keycloak.stop();
        }
    }

    // --- The account ------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("the account is created exactly as intended – the email as username, enabled, not verified, no name, no password")
    void createAccount_createsExactlyTheIntendedAccount() {
        // given
        EmailAddress email = new EmailAddress("exact-account@example.com");

        // when
        provisioning().createAccount(email);

        // then
        JsonNode user = userByEmail(email);
        assertThat(user.path("username").asString()).isEqualTo(email.value());
        assertThat(user.path("email").asString()).isEqualTo(email.value());
        assertThat(user.path("enabled").asBoolean()).isTrue();
        assertThat(user.path("emailVerified").asBoolean()).isFalse();
        assertThat(user.has("firstName")).as("firstName").isFalse();
        assertThat(user.has("lastName")).as("lastName").isFalse();
        assertThat(user.path("requiredActions").size()).as("required actions").isZero();
        assertThat(user.path("attributes").size()).as("attributes").isZero();
        assertThat(credentialsOf(user).size()).as("no password, no credential at all").isZero();
    }

    @Test
    @DisplayName("the same email twice → 'already exists', and still only one account")
    void createAccount_twice_isAlreadyExists() {
        // given
        EmailAddress email = new EmailAddress("twice@example.com");
        provisioning().createAccount(email);

        // when / then
        assertThatExceptionOfType(AccountAlreadyExistsException.class)
                .isThrownBy(() -> provisioning().createAccount(email));
        assertThat(usersWithEmail(email).size()).isEqualTo(1);
    }

    @Test
    @DisplayName("a wrong secret → 'unavailable', and no account")
    void createAccount_withAWrongSecret_isUnavailable() {
        // given
        EmailAddress email = new EmailAddress("wrong-secret@example.com");
        KeycloakAccountProvisioning wrongSecret =
                new KeycloakAccountProvisioning(RestClient.builder(), settingsWithSecret("fake-wrong-secret-000"));

        // when / then
        assertThatExceptionOfType(AccountProvisioningUnavailableException.class)
                .isThrownBy(() -> wrongSecret.createAccount(email));
        assertThat(usersWithEmail(email).size()).isZero();
    }

    @Test
    @DisplayName("every account the service account creates leaves an admin event – without the request's content")
    void createAccount_leavesAnAdminEventWithoutDetails() {
        // given
        provisioning().createAccount(new EmailAddress("trail@example.com"));

        // when
        JsonNode events = adminGet("/admin/realms/app/admin-events?operationTypes=CREATE&resourceTypes=USER");

        // then
        assertThat(events.size()).as("admin events for created users").isPositive();
        for (int i = 0; i < events.size(); i++) {
            assertThat(events.get(i).has("representation"))
                    .as("the event must not carry the request – it holds the email")
                    .isFalse();
        }
    }

    // --- Keycloak's account pages are switched off (SEC-003) ----------------------------------------------------------

    @Test
    @DisplayName("a login starts on our passkey page, sent with script-src 'self' (ADR-0012, security chat, condition d)")
    void login_startsOnThePasskeyPage_underAStrictContentSecurityPolicy() {
        // given – the start of a login exactly as the web app sends it (PKCE, no address)
        String loginStart = baseUrl + "/realms/app/protocol/openid-connect/auth"
                + "?client_id=web&response_type=code&scope=openid"
                + "&redirect_uri=http%3A%2F%2Flocalhost%3A5173%2Fauth%2Fcallback"
                + "&code_challenge=fake-challenge-000-000-000-000-000-000-000-00&code_challenge_method=S256";

        // when
        ResponseEntity<String> page = http.get().uri(URI.create(loginStart)).retrieve().toEntity(String.class);

        // then – the passkey page comes first, and the browser is told to run only scripts from Keycloak itself
        assertThat(page.getStatusCode().value()).isEqualTo(200);
        assertThat(page.getBody()).contains("/js/passkey.js").contains("name=\"action\" value=\"code\"");
        assertThat(page.getHeaders().getFirst("Content-Security-Policy")).contains("script-src 'self'");
    }

    @Test
    @DisplayName("the account pages can't be opened – people never see Keycloak (SEC-003)")
    void accountConsole_cannotBeOpened() {
        int status = http.get()
                .uri(baseUrl + "/realms/app/account")
                .retrieve()
                .onStatus(code -> true, (req, res) -> { })   // every status is an answer here, not an error
                .toBodilessEntity()
                .getStatusCode().value();

        assertThat(status).as("GET /realms/app/account").isBetween(400, 499);
    }

    @Test
    @DisplayName("new accounts get no right to the account pages – manage-account and view-profile are no default roles")
    void defaultRoles_holdNoAccountPageRights() {
        JsonNode defaultRoles = adminGet("/admin/realms/app/roles/default-roles-app/composites");

        assertThat(names(defaultRoles)).doesNotContain("manage-account", "manage-account-links", "view-profile");
    }

    @Test
    @DisplayName("no client of realm app takes a password at the token endpoint – Keycloak refuses the client, not the password")
    void directGrant_isRefusedForTheClient() {
        // A refused *password* (invalid_grant) would mean the door is open and only the password was wrong.
        // We want the *client* refused, whatever the password: invalid_client or unauthorized_client.
        for (String clientId : List.of("admin-cli", "web")) {
            MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
            form.add("grant_type", "password");
            form.add("client_id", clientId);
            form.add("username", "fake-person-000@example.org");
            form.add("password", "fake-password-000");

            String answer = http.post()
                    .uri(baseUrl + "/realms/app/protocol/openid-connect/token")
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .retrieve()
                    .onStatus(code -> true, (req, res) -> { })   // every status is an answer here, not an error
                    .body(String.class);

            assertThat(JSON.readTree(answer).path("error").asString())
                    .as("the token endpoint's answer for " + clientId)
                    .isIn("invalid_client", "unauthorized_client");
        }
    }

    // --- What the service account can't do (SEC-002 safeguard 7) ----------------------------------------------------

    @Test
    @DisplayName("1 · no access to the master realm")
    void serviceAccount_hasNoAccessToTheMasterRealm() {
        // Keycloak answers 401 or 403 here, depending on where it stops the token from another realm – both are "no"
        assertThat(statusAsServiceAccount(HttpMethod.GET, "/admin/realms/master", null)).isIn(401, 403);
        assertThat(statusAsServiceAccount(HttpMethod.GET, "/admin/realms/master/users", null)).isIn(401, 403);
    }

    @Test
    @DisplayName("2 · can't give itself – or anyone – a realm-management role")
    void serviceAccount_cannotHandOutRealmManagementRoles() {
        // given
        String clientUuid = adminGet("/admin/realms/app/clients?clientId=realm-management").get(0).path("id").asString();
        JsonNode manageRealm = adminGet("/admin/realms/app/clients/" + clientUuid + "/roles/manage-realm");
        String body = "[{\"id\": \"" + manageRealm.path("id").asString() + "\", \"name\": \"manage-realm\"}]";

        // when / then
        assertThat(statusAsServiceAccount(HttpMethod.POST,
                "/admin/realms/app/users/" + serviceAccountUserId() + "/role-mappings/clients/" + clientUuid, body))
                .isEqualTo(403);
        assertThat(clientRolesOfServiceAccount()).containsExactly("manage-users");
    }

    @Test
    @DisplayName("3 · can't change the realm or its clients")
    void serviceAccount_cannotChangeTheRealmOrItsClients() {
        String webClientUuid = adminGet("/admin/realms/app/clients?clientId=web").get(0).path("id").asString();

        assertThat(statusAsServiceAccount(HttpMethod.PUT, "/admin/realms/app", "{\"registrationAllowed\": true}"))
                .isEqualTo(403);
        assertThat(statusAsServiceAccount(HttpMethod.PUT, "/admin/realms/app/clients/" + webClientUuid,
                "{\"redirectUris\": [\"https://attacker.example.org/*\"]}")).isEqualTo(403);
    }

    @Test
    @DisplayName("4 · can't impersonate a user")
    void serviceAccount_cannotImpersonate() {
        // given
        EmailAddress email = new EmailAddress("impersonate-me@example.com");
        provisioning().createAccount(email);
        String userId = userByEmail(email).path("id").asString();

        // when / then
        assertThat(statusAsServiceAccount(HttpMethod.POST, "/admin/realms/app/users/" + userId + "/impersonation", null))
                .isEqualTo(403);
    }

    @Test
    @DisplayName("5 · its roles, as an allow list: exactly manage-users – any other role fails")
    void serviceAccount_rolesAreExactlyManageUsers() {
        JsonNode mappings = adminGet("/admin/realms/app/users/" + serviceAccountUserId() + "/role-mappings");

        // client roles: only in realm-management, only manage-users
        assertThat(mappings.path("clientMappings").size()).as("clients with roles").isEqualTo(1);
        assertThat(clientRolesOfServiceAccount()).containsExactly("manage-users");
        // realm roles: none – or only the realm's default role every account gets (offline access, no admin power)
        assertThat(names(mappings.path("realmMappings"))).isSubsetOf("default-roles-app");
    }

    @Test
    @DisplayName("6 · only accounts – and Keycloak's own admin clients – may get Admin API tokens; never a person's login")
    void adminApiScope_onlyWhereItBelongs() {
        // Keycloak 26.8 gives kc-admin-api to its own admin-cli and security-admin-console in every realm. In realm app
        // nobody has an admin role, so their tokens get 403 anyway; the web client must never be on the list.
        JsonNode clients = adminGet("/admin/realms/app/clients");
        List<String> clientsWithAdminApi = new ArrayList<>();
        for (int i = 0; i < clients.size(); i++) {
            String uuid = clients.get(i).path("id").asString();
            List<String> scopes = new ArrayList<>(names(adminGet("/admin/realms/app/clients/" + uuid + "/default-client-scopes")));
            scopes.addAll(names(adminGet("/admin/realms/app/clients/" + uuid + "/optional-client-scopes")));
            if (scopes.contains("kc-admin-api")) {
                clientsWithAdminApi.add(clients.get(i).path("clientId").asString());
            }
        }

        assertThat(clientsWithAdminApi).contains("accounts")
                .isSubsetOf("accounts", "admin-cli", "security-admin-console");
    }

    @Test
    @DisplayName("7 · the service account gets no refresh token – a leaked token can't be renewed")
    void serviceAccount_getsNoRefreshToken() {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", "client_credentials");
        form.add("client_id", "accounts");
        form.add("client_secret", SECRET);
        String answer = http.post()
                .uri(baseUrl + "/realms/app/protocol/openid-connect/token")
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form)
                .retrieve()
                .body(String.class);

        assertThat(JSON.readTree(answer).has("access_token")).as("control: a token came back").isTrue();
        assertThat(JSON.readTree(answer).has("refresh_token")).as("refresh token").isFalse();
    }

    // --- Helpers ----------------------------------------------------------------------------------------------------

    private static KeycloakAccountProvisioning provisioning() {
        return new KeycloakAccountProvisioning(RestClient.builder(), settings);
    }

    private static KeycloakAdminSettings settingsWithSecret(String secret) {
        return new KeycloakAdminSettings(URI.create(baseUrl + "/realms/app"), "accounts", secret,
                Duration.ofSeconds(2), Duration.ofSeconds(10));
    }

    /** The image the stack really runs – one version in one place (Dependabot updates docker-compose.yml). */
    private static String keycloakImageFromCompose() throws IOException {
        for (String line : Files.readAllLines(COMPOSE_FILE)) {
            String trimmed = line.strip();
            if (trimmed.startsWith("image: quay.io/keycloak/keycloak:")) {
                return trimmed.substring("image: ".length());
            }
        }
        throw new AssertionError("docker-compose.yml names no Keycloak image");
    }

    private static int statusAsServiceAccount(HttpMethod method, String path, @Nullable String jsonBody) {
        String accessToken = token("app", Map.of(
                "grant_type", "client_credentials", "client_id", "accounts", "client_secret", SECRET));
        RestClient.RequestBodySpec request = http.method(method)
                .uri(baseUrl + path)
                .headers(headers -> headers.setBearerAuth(accessToken));
        if (jsonBody != null) {
            request = request.contentType(MediaType.APPLICATION_JSON).body(jsonBody);
        }
        return request.retrieve()
                .onStatus(status -> true, (req, res) -> { })   // every status is an answer here, not an error
                .toBodilessEntity()
                .getStatusCode().value();
    }

    private static JsonNode adminGet(String path) {
        String accessToken = token("master", Map.of(
                "grant_type", "password", "client_id", "admin-cli", "username", ADMIN, "password", ADMIN_PASSWORD));
        String body = http.get()
                .uri(baseUrl + path)
                .headers(headers -> headers.setBearerAuth(accessToken))
                .retrieve()
                .body(String.class);
        return JSON.readTree(body);
    }

    private static String token(String realm, Map<String, String> fields) {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        fields.forEach(form::add);
        String answer = http.post()
                .uri(baseUrl + "/realms/" + realm + "/protocol/openid-connect/token")
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form)
                .retrieve()
                .body(String.class);
        return JSON.readTree(answer).path("access_token").asString();
    }

    private static JsonNode usersWithEmail(EmailAddress email) {
        return adminGet("/admin/realms/app/users?exact=true&email=" + email.value());
    }

    private static JsonNode userByEmail(EmailAddress email) {
        JsonNode users = usersWithEmail(email);
        assertThat(users.size()).as("accounts with this email").isEqualTo(1);
        return users.get(0);
    }

    private static JsonNode credentialsOf(JsonNode user) {
        return adminGet("/admin/realms/app/users/" + user.path("id").asString() + "/credentials");
    }

    private static String serviceAccountUserId() {
        String clientUuid = adminGet("/admin/realms/app/clients?clientId=accounts").get(0).path("id").asString();
        return adminGet("/admin/realms/app/clients/" + clientUuid + "/service-account-user").path("id").asString();
    }

    private static List<String> clientRolesOfServiceAccount() {
        JsonNode mappings = adminGet("/admin/realms/app/users/" + serviceAccountUserId() + "/role-mappings");
        return names(mappings.path("clientMappings").path("realm-management").path("mappings"));
    }

    private static List<String> names(JsonNode roles) {
        List<String> names = new ArrayList<>();
        for (int i = 0; i < roles.size(); i++) {
            names.add(roles.get(i).path("name").asString());
        }
        return names;
    }
}
