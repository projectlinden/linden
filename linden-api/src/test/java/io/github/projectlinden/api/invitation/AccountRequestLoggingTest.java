package io.github.projectlinden.api.invitation;

import io.github.projectlinden.api.security.SecurityConfig;
import io.github.projectlinden.core.account.AccountProvisioningUnavailableException;
import io.github.projectlinden.core.invitation.AccountRequestService;
import io.github.projectlinden.core.invitation.InvitationNotFoundException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcPrint;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.willThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * The open endpoint never writes the email or the invitation token into a log line – on every path, even with DEBUG
 * on for our code and Spring's web layer (which logs request bodies and resolved exceptions at DEBUG). With a control
 * that DEBUG really was on.
 */
@WebMvcTest(AccountRequestController.class)
// MockMvc's own printout of the request is test scaffolding, not the app's log – it would print the body we check for
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@Import(SecurityConfig.class)
@ExtendWith(OutputCaptureExtension.class)
@TestPropertySource(properties = {
        "logging.level.org.springframework.web=DEBUG",
        "logging.level.io.github.projectlinden=DEBUG"
})
class AccountRequestLoggingTest {

    // Obviously fake on purpose – gitleaks
    private static final String TOKEN = "fake-token-22222222222222222222222222222222";
    private static final String EMAIL = "logged-person@example.com";

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    JwtDecoder jwtDecoder;

    @MockitoBean
    AccountRequestService accountRequestService;

    @Test
    @DisplayName("success → neither the email nor the token in the log – and Spring's DEBUG lines were written")
    void success_logsNeitherEmailNorToken(CapturedOutput output) throws Exception {
        send(TOKEN, EMAIL);

        // control: Spring logged the request body at DEBUG – through AccountRequest's toString, which hides both
        assertThat(output).as("control: Spring's web layer logged the body at DEBUG").contains("AccountRequest[token=hidden");
        assertClean(output);
    }

    @Test
    @DisplayName("a link that doesn't work → neither the email nor the token in the log")
    void notFound_logsNeitherEmailNorToken(CapturedOutput output) throws Exception {
        willThrow(new InvitationNotFoundException()).given(accountRequestService).requestAccount(anyString(), any());

        send(TOKEN, EMAIL);

        assertClean(output);
    }

    @Test
    @DisplayName("Keycloak can't be reached → the WARN line with its cause, but neither the email nor the token")
    void unavailable_logsNeitherEmailNorToken(CapturedOutput output) throws Exception {
        willThrow(new AccountProvisioningUnavailableException(new IllegalStateException("Keycloak answered 500")))
                .given(accountRequestService).requestAccount(anyString(), any());

        send(TOKEN, EMAIL);

        assertThat(output).as("control: the WARN line is there").contains("Keycloak answered 500");
        assertClean(output);
    }

    @Test
    @DisplayName("a malformed or too long email → refused without writing it into the log")
    void refusedEmails_areNeverLogged(CapturedOutput output) throws Exception {
        String tooLong = "logged-person-" + "a".repeat(230) + "@example.com";

        send(TOKEN, "logged-person example.com");
        send(TOKEN, tooLong);

        assertClean(output);
    }

    private void send(String token, String email) throws Exception {
        mockMvc.perform(post("/api/v1/invitations/account")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\": \"" + token + "\", \"email\": \"" + email + "\"}"));
    }

    private static void assertClean(CapturedOutput output) {
        assertThat(output).doesNotContain("logged-person").doesNotContain(TOKEN);
    }
}
