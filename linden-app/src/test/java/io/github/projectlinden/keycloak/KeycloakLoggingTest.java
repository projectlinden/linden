package io.github.projectlinden.keycloak;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import io.github.projectlinden.core.account.EmailAddress;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.slf4j.LoggerFactory;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.ResponseCreator;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.net.URI;
import java.time.Duration;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/**
 * Neither the email, nor the service account's secret, nor its access token ever reaches a log line – on every path
 * through the Keycloak adapter, even with DEBUG switched on for our code <b>and</b> Spring's web client (which writes
 * request bodies at DEBUG). With a control that DEBUG really was on.
 */
@ExtendWith(OutputCaptureExtension.class)
class KeycloakLoggingTest {

    private static final String TOKEN_URI = "http://keycloak.test/realms/app/protocol/openid-connect/token";
    private static final String USERS_URI = "http://keycloak.test/admin/realms/app/users";
    // Obviously fake on purpose – gitleaks
    private static final String SECRET = "fake-client-secret-000";
    private static final String ACCESS_TOKEN = "fake-access-token-000";
    private static final String EMAIL = "logged-person@example.com";
    private static final String[] LOGGERS = {"org.springframework.web", "io.github.projectlinden"};

    private final Map<String, Level> levelsBefore = new java.util.HashMap<>();
    private MockRestServiceServer keycloak;
    private KeycloakAccountProvisioning provisioning;

    @BeforeEach
    void debugOn() {
        for (String name : LOGGERS) {
            Logger logger = (Logger) LoggerFactory.getLogger(name);
            levelsBefore.put(name, logger.getLevel());
            logger.setLevel(Level.DEBUG);
        }
        RestClient.Builder builder = RestClient.builder();
        keycloak = MockRestServiceServer.bindTo(builder).build();
        provisioning = new KeycloakAccountProvisioning(builder, new KeycloakAdminSettings(
                URI.create("http://keycloak.test/realms/app"), "accounts", SECRET, Duration.ofSeconds(2), Duration.ofSeconds(5)));
    }

    @AfterEach
    void debugOff() {
        levelsBefore.forEach((name, level) -> ((Logger) LoggerFactory.getLogger(name)).setLevel(level));
    }

    @Test
    @DisplayName("an account is created → nothing personal or secret in the log – and Spring's body logging was on")
    void createAccount_logsNothingPersonal(CapturedOutput output) {
        whenUsersAnswer(withStatus(HttpStatus.CREATED));

        provisioning.createAccount(new EmailAddress(EMAIL));

        assertThat(output).as("control: Spring wrote request bodies at DEBUG").contains("Writing [");
        assertNothingPersonalOrSecret(output);
    }

    @Test
    @DisplayName("the email already has an account → nothing personal or secret in the log")
    void createAccount_existing_logsNothingPersonal(CapturedOutput output) {
        whenUsersAnswer(withStatus(HttpStatus.CONFLICT).contentType(MediaType.APPLICATION_JSON)
                .body("{\"errorMessage\": \"User exists with same email " + EMAIL + "\"}"));

        tryToCreate();

        assertNothingPersonalOrSecret(output);
    }

    @Test
    @DisplayName("Keycloak fails and names the email in its answer → still nothing personal or secret in the log")
    void createAccount_keycloakFails_logsNothingPersonal(CapturedOutput output) {
        whenUsersAnswer(withStatus(HttpStatus.INTERNAL_SERVER_ERROR).contentType(MediaType.APPLICATION_JSON)
                .body("{\"error\": \"could not create " + EMAIL + "\"}"));

        tryToCreate();

        assertNothingPersonalOrSecret(output);
    }

    @Test
    @DisplayName("Keycloak refuses the service account → the ERROR line names the setting, not the secret")
    void createAccount_wrongSecret_logsNoSecret(CapturedOutput output) {
        keycloak.expect(requestTo(TOKEN_URI)).andRespond(withStatus(HttpStatus.UNAUTHORIZED)
                .contentType(MediaType.APPLICATION_JSON).body("{\"error\": \"unauthorized_client\"}"));

        tryToCreate();

        assertThat(output).as("control: the ERROR line is there").contains("LINDEN_ACCOUNTS_CLIENT_SECRET");
        assertNothingPersonalOrSecret(output);
    }

    @Test
    @DisplayName("no connection → nothing personal or secret in the log")
    void createAccount_noConnection_logsNothingPersonal(CapturedOutput output) {
        keycloak.expect(requestTo(TOKEN_URI)).andRespond(withException(new IOException("Connection refused")));

        tryToCreate();

        assertNothingPersonalOrSecret(output);
    }

    private void whenUsersAnswer(ResponseCreator answer) {
        keycloak.expect(requestTo(TOKEN_URI)).andRespond(
                withSuccess("{\"access_token\": \"" + ACCESS_TOKEN + "\", \"expires_in\": 60}", MediaType.APPLICATION_JSON));
        keycloak.expect(requestTo(USERS_URI)).andRespond(answer);
    }

    private void tryToCreate() {
        try {
            provisioning.createAccount(new EmailAddress(EMAIL));
        } catch (RuntimeException expected) {
            // the outcome is tested elsewhere – here only the log counts
        }
    }

    private static void assertNothingPersonalOrSecret(CapturedOutput output) {
        assertThat(output)
                .doesNotContain("logged-person")
                .doesNotContain(SECRET)
                .doesNotContain(ACCESS_TOKEN);
    }
}
