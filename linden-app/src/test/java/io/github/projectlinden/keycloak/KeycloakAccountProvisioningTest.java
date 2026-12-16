package io.github.projectlinden.keycloak;

import io.github.projectlinden.core.account.AccountAlreadyExistsException;
import io.github.projectlinden.core.account.AccountProvisioningUnavailableException;
import io.github.projectlinden.core.account.EmailAddress;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/**
 * The Keycloak adapter without a Keycloak: what it sends (the service account's token request, then exactly three
 * fields for the new account) and how every answer becomes one of our own outcomes. Keycloak's answers and the email
 * never travel along in an exception (SEC-002, ENGINEERING.md § 7). The real Keycloak: {@code KeycloakAccountProvisioningIT}.
 */
class KeycloakAccountProvisioningTest {

    private static final String TOKEN_URI = "http://keycloak.test/realms/app/protocol/openid-connect/token";
    private static final String USERS_URI = "http://keycloak.test/admin/realms/app/users";
    // Obviously fake on purpose – gitleaks
    private static final String SECRET = "fake-client-secret-000";
    private static final String ACCESS_TOKEN = "fake-access-token-000";
    private static final EmailAddress NEWCOMER = new EmailAddress("newcomer@example.com");
    private static final KeycloakAdminSettings SETTINGS = new KeycloakAdminSettings(
            URI.create("http://keycloak.test/realms/app"), "accounts", SECRET, Duration.ofSeconds(2), Duration.ofSeconds(5));

    private MockRestServiceServer keycloak;
    private KeycloakAccountProvisioning provisioning;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        keycloak = MockRestServiceServer.bindTo(builder).build();
        provisioning = new KeycloakAccountProvisioning(builder, SETTINGS);
    }

    @Test
    @DisplayName("the service account gets its own token, then the account is created with exactly email, enabled and emailVerified")
    void createAccount_asksForAToken_thenSendsExactlyThreeFields() {
        // given
        expectTokenRequest();
        keycloak.expect(requestTo(USERS_URI))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Bearer " + ACCESS_TOKEN))
                .andExpect(content().json(
                        "{\"email\": \"newcomer@example.com\", \"enabled\": true, \"emailVerified\": false}",
                        JsonCompareMode.STRICT))   // strict: any other field – a name, a role, a password – fails
                .andRespond(withStatus(HttpStatus.CREATED));

        // when
        provisioning.createAccount(NEWCOMER);

        // then
        keycloak.verify();
    }

    @Test
    @DisplayName("Keycloak answers 409 → the email already has an account")
    void createAccount_whenTheEmailIsTaken_isAlreadyExists() {
        // given
        expectTokenRequest();
        keycloak.expect(requestTo(USERS_URI)).andRespond(withStatus(HttpStatus.CONFLICT)
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"errorMessage\": \"User exists with same email\"}"));

        // when
        Throwable thrown = catchThrowable(() -> provisioning.createAccount(NEWCOMER));

        // then
        assertThat(thrown).isInstanceOf(AccountAlreadyExistsException.class);
    }

    @Test
    @DisplayName("Keycloak fails with 500 → 'unavailable' – and neither its answer nor the email travels along")
    void createAccount_whenKeycloakFails_isUnavailable_withoutItsAnswer() {
        // given – an answer that names the email, the worst case
        expectTokenRequest();
        keycloak.expect(requestTo(USERS_URI)).andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR)
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"error\": \"could not create newcomer@example.com\"}"));

        // when
        Throwable thrown = catchThrowable(() -> provisioning.createAccount(NEWCOMER));

        // then
        assertThat(thrown).isInstanceOf(AccountProvisioningUnavailableException.class);
        assertNoEmailInTheChain(thrown);
    }

    @Test
    @DisplayName("Keycloak refuses the service account (401) → 'unavailable', no account request is sent")
    void createAccount_whenTheSecretIsWrong_isUnavailable() {
        // given
        keycloak.expect(requestTo(TOKEN_URI)).andRespond(withStatus(HttpStatus.UNAUTHORIZED)
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"error\": \"unauthorized_client\"}"));

        // when
        Throwable thrown = catchThrowable(() -> provisioning.createAccount(NEWCOMER));

        // then
        assertThat(thrown).isInstanceOf(AccountProvisioningUnavailableException.class);
        keycloak.verify();   // only the token request – the users endpoint was never called
    }

    @Test
    @DisplayName("a token answer without an access token → 'unavailable'")
    void createAccount_whenTheTokenAnswerIsOdd_isUnavailable() {
        // given
        keycloak.expect(requestTo(TOKEN_URI)).andRespond(withSuccess("{\"token_type\": \"Bearer\"}", MediaType.APPLICATION_JSON));

        // when
        Throwable thrown = catchThrowable(() -> provisioning.createAccount(NEWCOMER));

        // then
        assertThat(thrown).isInstanceOf(AccountProvisioningUnavailableException.class);
    }

    @Test
    @DisplayName("no connection or no answer in time → 'unavailable'")
    void createAccount_whenKeycloakCannotBeReached_isUnavailable() {
        // given
        keycloak.expect(requestTo(TOKEN_URI)).andRespond(withException(new IOException("Connection refused")));

        // when
        Throwable thrown = catchThrowable(() -> provisioning.createAccount(NEWCOMER));

        // then
        assertThat(thrown).isInstanceOf(AccountProvisioningUnavailableException.class);
        assertNoEmailInTheChain(thrown);
    }

    @Test
    @DisplayName("the addresses come from the issuer – realm and host are never written twice")
    void settings_deriveTheAddressesFromTheIssuer() {
        KeycloakAdminSettings https = new KeycloakAdminSettings(URI.create("https://login.dev.example.org/realms/app"),
                "accounts", SECRET, Duration.ofSeconds(2), Duration.ofSeconds(5));

        assertThat(https.tokenUri()).hasToString("https://login.dev.example.org/realms/app/protocol/openid-connect/token");
        assertThat(https.usersUri()).hasToString("https://login.dev.example.org/admin/realms/app/users");
    }

    @Test
    @DisplayName("the settings never show the secret")
    void settings_hideTheSecret() {
        assertThat(SETTINGS.toString()).doesNotContain(SECRET).contains("accounts");
    }

    private void expectTokenRequest() {
        keycloak.expect(requestTo(TOKEN_URI))
                .andExpect(method(HttpMethod.POST))
                // The secret goes in the Authorization header, never in the body – Spring logs bodies at DEBUG
                .andExpect(header("Authorization", "Basic " + Base64.getEncoder().encodeToString(
                        ("accounts:" + SECRET).getBytes(StandardCharsets.ISO_8859_1))))
                .andExpect(content().formData(new LinkedMultiValueMap<>(Map.of("grant_type", List.of("client_credentials")))))
                .andRespond(withSuccess("{\"access_token\": \"" + ACCESS_TOKEN + "\", \"expires_in\": 60}",
                        MediaType.APPLICATION_JSON));
    }

    private static void assertNoEmailInTheChain(Throwable thrown) {
        for (Throwable link = thrown; link != null; link = link.getCause()) {
            assertThat(String.valueOf(link.getMessage())).doesNotContain("newcomer").doesNotContain("@");
        }
    }
}
