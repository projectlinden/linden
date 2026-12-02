package io.github.projectlinden.api.invitation;

import io.github.projectlinden.api.security.AuthenticatedUser;
import io.github.projectlinden.core.invitation.InvitationService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Objects;

/**
 * Accepting an invitation – the only way into a circle (ADR-0010). Not under a circle's path: whoever accepts doesn't
 * know the circle yet, only the token does. The login token is called {@code jwt} here – "token" means the invitation's.
 */
@RestController
@RequestMapping("/api/v1/invitations")
class AcceptInvitationController {

    private final InvitationService invitationService;

    AcceptInvitationController(InvitationService invitationService) {
        this.invitationService = invitationService;
    }

    /**
     * The logged-in person accepts and becomes a member. Who joins comes only from the login token.
     */
    @PostMapping("/accept")
    AcceptedInvitationResponse accept(@AuthenticationPrincipal Jwt jwt,
                                      @Valid @RequestBody AcceptInvitationRequest request) {
        // @Valid has checked: token present and not blank; profile absent or 1 to MAX_PROFILE_BYTES bytes
        String token = Objects.requireNonNull(request.token());
        return new AcceptedInvitationResponse(
                invitationService.acceptInvitation(token, request.profile(), AuthenticatedUser.idOf(jwt)));
    }
}
