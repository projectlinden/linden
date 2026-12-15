package io.github.projectlinden.api.invitation;

import io.github.projectlinden.api.security.SecurityConfig;
import io.github.projectlinden.core.account.AccountProvisioningUnavailableException;
import io.github.projectlinden.core.account.EmailAddress;
import io.github.projectlinden.core.invitation.AccountRequestService;
import io.github.projectlinden.core.invitation.InvitationNotFoundException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The one endpoint without a login (SEC-002 pull request 3): a new person asks for an account through an invitation.
 * It answers as little as possible – 202 with an empty body whatever the service found – and never echoes the email
 * or the token.
 */
@WebMvcTest(AccountRequestController.class)
@Import(SecurityConfig.class)
class AccountRequestControllerTest {

    private static final String ACCOUNT_URL = "/api/v1/invitations/account";
    // Obviously fake on purpose: a random-looking value next to the word "token" trips gitleaks
    private static final String TOKEN = "fake-token-00000000000000000000000000000000";
    private static final String EMAIL = "Newcomer@Example.com";

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    JwtDecoder jwtDecoder;

    @MockitoBean
    AccountRequestService accountRequestService;

    @Test
    @DisplayName("without a login → 202 with an empty body; the service gets the token and the normalised email")
    void requestAccount_withoutALogin_returns202WithAnEmptyBody() throws Exception {
        mockMvc.perform(accountRequest(body(TOKEN, EMAIL)))
                .andExpect(status().isAccepted())
                .andExpect(content().string(""));

        verify(accountRequestService).requestAccount(TOKEN, new EmailAddress("newcomer@example.com"));
    }

    @Test
    @DisplayName("a link that doesn't work → 404 invitation_not_found, the same as for accept – without the token or the email")
    void requestAccount_throughALinkThatDoesNotWork_isNotFound() throws Exception {
        // given
        willThrow(new InvitationNotFoundException()).given(accountRequestService).requestAccount(anyString(), any());

        // when + then
        mockMvc.perform(accountRequest(body(TOKEN, EMAIL)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("invitation_not_found"))
                .andExpect(content().string(not(containsString(TOKEN))))
                .andExpect(content().string(not(containsString("ewcomer"))));
    }

    @Test
    @DisplayName("Keycloak can't be reached → 503 service_unavailable ('try again'), without the email")
    void requestAccount_whileKeycloakIsDown_isServiceUnavailable() throws Exception {
        // given
        willThrow(new AccountProvisioningUnavailableException(new RuntimeException("fake outage")))
                .given(accountRequestService).requestAccount(anyString(), any());

        // when + then
        mockMvc.perform(accountRequest(body(TOKEN, EMAIL)))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("service_unavailable"))
                .andExpect(content().string(not(containsString("ewcomer"))))
                .andExpect(content().string(not(containsString("fake outage"))));
    }

    @Test
    @DisplayName("a malformed email → 400, never echoed back, and the service is never asked")
    void requestAccount_withAMalformedEmail_isBadRequest() throws Exception {
        for (String malformed : new String[] {"not-an-address", "two@at@example.com", "with space@example.com"}) {
            mockMvc.perform(accountRequest(body(TOKEN, malformed)))
                    .andExpect(status().isBadRequest())
                    .andExpect(content().string(not(containsString(malformed))));
        }
        verify(accountRequestService, never()).requestAccount(anyString(), any());
    }

    @Test
    @DisplayName("token or email missing or blank → 400 naming the field; the service is never asked")
    void requestAccount_withoutTokenOrEmail_isBadRequest() throws Exception {
        mockMvc.perform(accountRequest("{\"email\": \"" + EMAIL + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("token"));
        mockMvc.perform(accountRequest(body(TOKEN, " ")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("email"));
        verify(accountRequestService, never()).requestAccount(anyString(), any());
    }

    @Test
    @DisplayName("an email longer than 254 characters → 400, checked by EmailAddress – never echoed back")
    void requestAccount_withATooLongEmail_isBadRequest() throws Exception {
        String tooLong = "a".repeat(243) + "@example.com";

        mockMvc.perform(accountRequest(body(TOKEN, tooLong)))
                .andExpect(status().isBadRequest())
                .andExpect(content().string(not(containsString(tooLong))));
        verify(accountRequestService, never()).requestAccount(anyString(), any());
    }

    @Test
    @DisplayName("only this one endpoint is open – accept, other methods and other paths still need a login")
    void everythingElse_stillNeedsALogin() throws Exception {
        mockMvc.perform(post("/api/v1/invitations/accept").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get(ACCOUNT_URL))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post(ACCOUNT_URL + "/more").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("control: with a login, the open endpoint answers the same – a login neither helps nor hurts")
    void requestAccount_withALogin_answersTheSame() throws Exception {
        mockMvc.perform(accountRequest(body(TOKEN, EMAIL)).with(jwt()))
                .andExpect(status().isAccepted())
                .andExpect(content().string(""));
    }

    private static MockHttpServletRequestBuilder accountRequest(String json) {
        return post(ACCOUNT_URL).contentType(MediaType.APPLICATION_JSON).content(json);
    }

    private static String body(String token, String email) {
        return "{\"token\": \"" + token + "\", \"email\": \"" + email + "\"}";
    }
}
