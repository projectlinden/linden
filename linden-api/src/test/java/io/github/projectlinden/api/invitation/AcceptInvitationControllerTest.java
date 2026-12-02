package io.github.projectlinden.api.invitation;

import io.github.projectlinden.api.security.SecurityConfig;
import io.github.projectlinden.core.circle.AlreadyMemberException;
import io.github.projectlinden.core.circle.CircleMember;
import io.github.projectlinden.core.invitation.InvitationNotFoundException;
import io.github.projectlinden.core.invitation.InvitationService;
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

import java.util.Base64;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.AdditionalMatchers.aryEq;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(AcceptInvitationController.class)
@Import(SecurityConfig.class)
class AcceptInvitationControllerTest {

    private static final String ACCEPT_URL = "/api/v1/invitations/accept";
    private static final UUID USER_ID = UUID.fromString("9e1b3d5f-7a2c-4b4d-a6e8-0c2e4a6c8e0f");
    private static final UUID OTHER_USER_ID = UUID.fromString("6c8e0a2b-4d6f-4a1c-8e3b-5d7f9a1c3e5b");
    private static final UUID CIRCLE_ID = UUID.fromString("5b8e1c3a-9d2f-4a6b-8c1e-3f5a7b9d1e2c");
    // Obviously fake on purpose: a random-looking value next to the word "token" trips gitleaks
    private static final String TOKEN = "fake-token-00000000000000000000000000000000";
    private static final String OTHER_TOKEN = "fake-token-11111111111111111111111111111111";
    private static final byte[] PROFILE = {0, 69, 114, 105, 107};
    private static final String PROFILE_BASE64 = "AEVyaWs=";

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    JwtDecoder jwtDecoder;

    @MockitoBean
    InvitationService invitationService;

    @Test
    @DisplayName("accept → 200 with the circle's id; the service gets the token, the profile and my id from the login")
    void accept_returns200WithTheCircleId() throws Exception {
        // given
        given(invitationService.acceptInvitation(eq(TOKEN), aryEq(PROFILE), eq(USER_ID))).willReturn(CIRCLE_ID);

        // when + then
        mockMvc.perform(acceptRequest("{\"token\": \"" + TOKEN + "\", \"profile\": \"" + PROFILE_BASE64 + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.circleId").value(CIRCLE_ID.toString()));
    }

    @Test
    @DisplayName("accept without a profile → the service gets null for it")
    void accept_withoutProfile_passesNull() throws Exception {
        // given
        given(invitationService.acceptInvitation(eq(TOKEN), isNull(), eq(USER_ID))).willReturn(CIRCLE_ID);

        // when + then
        mockMvc.perform(acceptRequest("{\"token\": \"" + TOKEN + "\"}"))
                .andExpect(status().isOk());
        verify(invitationService).acceptInvitation(eq(TOKEN), isNull(), eq(USER_ID));
    }

    @Test
    @DisplayName("a userId smuggled into the body is ignored – who joins comes only from the login")
    void accept_withAUserIdInTheBody_usesTheLoginsId() throws Exception {
        // given
        given(invitationService.acceptInvitation(eq(TOKEN), isNull(), eq(USER_ID))).willReturn(CIRCLE_ID);

        // when + then
        mockMvc.perform(acceptRequest("{\"token\": \"" + TOKEN + "\", \"userId\": \"" + OTHER_USER_ID + "\"}"))
                .andExpect(status().isOk());
        verify(invitationService, never()).acceptInvitation(any(), any(), eq(OTHER_USER_ID));
    }

    @Test
    @DisplayName("two different dead links → identical 404 invitation_not_found bodies; the token is never echoed")
    void accept_deadLinks_getIdenticalAnswers_withoutTheToken() throws Exception {
        // given
        given(invitationService.acceptInvitation(any(), any(), eq(USER_ID))).willThrow(new InvitationNotFoundException());

        // when
        String first = mockMvc.perform(acceptRequest("{\"token\": \"" + TOKEN + "\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("invitation_not_found"))
                .andExpect(content().string(not(containsString(TOKEN))))
                .andReturn().getResponse().getContentAsString();
        String second = mockMvc.perform(acceptRequest("{\"token\": \"" + OTHER_TOKEN + "\"}"))
                .andExpect(status().isNotFound())
                .andExpect(content().string(not(containsString(OTHER_TOKEN))))
                .andReturn().getResponse().getContentAsString();

        // then – the same answer apart from the request's own correlation id
        assertThat(withoutCorrelationId(first)).isEqualTo(withoutCorrelationId(second));
    }

    @Test
    @DisplayName("already a member → 409 already_member; the token is never echoed")
    void accept_whenAlreadyAMember_returns409() throws Exception {
        // given
        given(invitationService.acceptInvitation(any(), any(), eq(USER_ID))).willThrow(new AlreadyMemberException(CIRCLE_ID));

        // when + then
        mockMvc.perform(acceptRequest("{\"token\": \"" + TOKEN + "\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("already_member"))
                .andExpect(content().string(not(containsString(TOKEN))));
    }

    @Test
    @DisplayName("token missing or blank → 400 naming the field; the service is never called")
    void accept_withoutToken_returns400NamingTheField() throws Exception {
        // when + then
        mockMvc.perform(acceptRequest("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("token"));
        mockMvc.perform(acceptRequest("{\"token\": \"   \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("token"));
        verify(invitationService, never()).acceptInvitation(any(), any(), any());
    }

    @Test
    @DisplayName("profile empty or too large → 400 naming the field; the service is never called")
    void accept_withAWrongSizedProfile_returns400() throws Exception {
        // given
        String tooLarge = Base64.getEncoder().encodeToString(new byte[CircleMember.MAX_PROFILE_BYTES + 1]);

        // when + then
        mockMvc.perform(acceptRequest("{\"token\": \"" + TOKEN + "\", \"profile\": \"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("profile"));
        mockMvc.perform(acceptRequest("{\"token\": \"" + TOKEN + "\", \"profile\": \"" + tooLarge + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("profile"));
        verify(invitationService, never()).acceptInvitation(any(), any(), any());
    }

    @Test
    @DisplayName("no login → 401; the service is never called")
    void accept_withoutLogin_returns401() throws Exception {
        // when + then
        mockMvc.perform(post(ACCEPT_URL).contentType(MediaType.APPLICATION_JSON).content("{\"token\": \"" + TOKEN + "\"}"))
                .andExpect(status().isUnauthorized());
        verify(invitationService, never()).acceptInvitation(any(), any(), any());
    }

    @Test
    @DisplayName("the request record never shows the token in toString()")
    void acceptInvitationRequest_toString_hidesTheToken() {
        assertThat(new AcceptInvitationRequest(TOKEN, PROFILE).toString()).doesNotContain(TOKEN);
    }

    private MockHttpServletRequestBuilder acceptRequest(String json) {
        return post(ACCEPT_URL)
                .with(jwt().jwt(login -> login.subject(USER_ID.toString())))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json);
    }

    private static String withoutCorrelationId(String problemJson) {
        return problemJson.replaceAll("\"correlationId\":\"[^\"]*\"", "");
    }
}
