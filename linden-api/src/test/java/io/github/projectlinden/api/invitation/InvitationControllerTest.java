package io.github.projectlinden.api.invitation;

import io.github.projectlinden.api.security.SecurityConfig;
import io.github.projectlinden.core.circle.NotAMemberException;
import io.github.projectlinden.core.circle.NotCircleOwnerException;
import io.github.projectlinden.core.invitation.*;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(InvitationController.class)
@Import(SecurityConfig.class)
class InvitationControllerTest {

    private static final UUID USER_ID = UUID.fromString("2f4a6c8e-0b1d-4e3f-9a5c-7e9b1d3f5a7c");
    private static final UUID CIRCLE_ID = UUID.fromString("5b8e1c3a-9d2f-4a6b-8c1e-3f5a7b9d1e2c");
    private static final UUID INVITATION_ID = UUID.fromString("1e3a5c7e-9b2d-4f6a-8c0e-2a4c6e8a0b2d");
    private static final String INVITATIONS_URL = "/api/v1/circles/" + CIRCLE_ID + "/invitations";
    // Obviously fake on purpose: a random-looking value next to the word "token" trips gitleaks
    private static final String TOKEN = "fake-token-00000000000000000000000000000000";
    private static final Instant CREATED_AT = Instant.parse("2026-11-29T12:00:00Z");
    private static final Instant EXPIRES_AT = Instant.parse("2026-12-02T12:00:00Z");

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    JwtDecoder jwtDecoder;

    @MockitoBean
    InvitationService invitationService;

    @Test
    @DisplayName("create → 201 with id, token and expiry; the response is never cached")
    void create_byTheOwner_returns201WithTheToken_andNoStore() throws Exception {
        // given
        given(invitationService.createInvitation(CIRCLE_ID, USER_ID))
                .willReturn(new NewInvitation(INVITATION_ID, new InvitationToken(TOKEN), EXPIRES_AT));

        // when + then
        mockMvc.perform(post(INVITATIONS_URL).with(loggedIn()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(INVITATION_ID.toString()))
                .andExpect(jsonPath("$.token").value(TOKEN))
                .andExpect(jsonPath("$.expiresAt").value("2026-12-02T12:00:00Z"))
                .andExpect(header().string("Cache-Control", containsString("no-store")));
    }

    @Test
    @DisplayName("create by a member who is not the owner → 403 not_circle_owner")
    void create_byAMemberWhoIsNotTheOwner_returns403() throws Exception {
        // given
        given(invitationService.createInvitation(CIRCLE_ID, USER_ID))
                .willThrow(new NotCircleOwnerException(CIRCLE_ID));

        // when + then
        mockMvc.perform(post(INVITATIONS_URL).with(loggedIn()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("not_circle_owner"));
    }

    @Test
    @DisplayName("create by a non-member (or for no such circle) → 404 circle_not_found")
    void create_byANonMember_returns404CircleNotFound() throws Exception {
        // given
        given(invitationService.createInvitation(CIRCLE_ID, USER_ID))
                .willThrow(new NotAMemberException(CIRCLE_ID));

        // when + then
        mockMvc.perform(post(INVITATIONS_URL).with(loggedIn()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("circle_not_found"));
    }

    @Test
    @DisplayName("create without a login → 401, the service is never called")
    void create_withoutToken_returns401() throws Exception {
        // when + then
        mockMvc.perform(post(INVITATIONS_URL))
                .andExpect(status().isUnauthorized());
        verify(invitationService, org.mockito.Mockito.never()).createInvitation(CIRCLE_ID, USER_ID);
    }

    @Test
    @DisplayName("list → 200; each invitation has exactly id, createdAt and expiresAt – never a token")
    void list_returnsExactlyThreeFieldsPerInvitation() throws Exception {
        // given – an entity's times come from the database, so a mock stands in for a loaded row
        Invitation open = mock(Invitation.class);
        given(open.getId()).willReturn(INVITATION_ID);
        given(open.getCreatedAt()).willReturn(CREATED_AT);
        given(open.getExpiresAt()).willReturn(EXPIRES_AT);
        given(invitationService.findOpenInvitations(CIRCLE_ID, USER_ID)).willReturn(List.of(open));

        // when + then
        mockMvc.perform(get(INVITATIONS_URL).with(loggedIn()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.invitations.length()").value(1))
                .andExpect(jsonPath("$.invitations[0]",
                        allOf(aMapWithSize(3), hasKey("id"), hasKey("createdAt"), hasKey("expiresAt"))))
                .andExpect(jsonPath("$.invitations[0].id").value(INVITATION_ID.toString()))
                .andExpect(jsonPath("$.invitations[0].expiresAt").value("2026-12-02T12:00:00Z"));
    }

    @Test
    @DisplayName("cancel → 204, and the service was asked to cancel exactly this invitation")
    void cancel_byTheOwner_returns204() throws Exception {
        // when + then
        mockMvc.perform(delete(INVITATIONS_URL + "/" + INVITATION_ID).with(loggedIn()))
                .andExpect(status().isNoContent());
        verify(invitationService).cancelInvitation(CIRCLE_ID, INVITATION_ID, USER_ID);
    }

    @Test
    @DisplayName("cancel an invitation that is not open → 404 invitation_not_found with the calm text")
    void cancel_whenNotOpen_returns404InvitationNotFound() throws Exception {
        // given
        willThrow(new InvitationNotFoundException())
                .given(invitationService).cancelInvitation(CIRCLE_ID, INVITATION_ID, USER_ID);

        // when + then
        mockMvc.perform(delete(INVITATIONS_URL + "/" + INVITATION_ID).with(loggedIn()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("invitation_not_found"))
                .andExpect(jsonPath("$.title").value("Invitation not found"))
                .andExpect(jsonPath("$.correlationId").exists());
    }

    @Test
    @DisplayName("the created-invitation response never shows the token in toString()")
    void createdInvitationResponse_toString_hidesTheToken() {
        CreatedInvitationResponse response = new CreatedInvitationResponse(INVITATION_ID, TOKEN, EXPIRES_AT);

        assertThat(response.toString()).doesNotContain(TOKEN).contains(INVITATION_ID.toString());
    }

    private JwtRequestPostProcessor loggedIn() {
        return jwt().jwt(token -> token.subject(USER_ID.toString()));
    }
}
