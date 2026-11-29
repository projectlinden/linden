package io.github.projectlinden.api.invitation;

import io.github.projectlinden.api.security.AuthenticatedUser;
import io.github.projectlinden.core.invitation.InvitationService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

/**
 * A circle's invitations, for whoever may invite (today: the owner). Every rule lives in {@link InvitationService};
 * this class only speaks HTTP. The login token is called {@code jwt} here – "token" means the invitation's.
 */
@RestController
@RequestMapping("/api/v1/circles/{circleId}/invitations")
class InvitationController {

    private final InvitationService invitationService;

    InvitationController(InvitationService invitationService) {
        this.invitationService = invitationService;
    }

    /**
     * Creates a one-time invitation. The response is the only time the token is ever sent – the web app puts it after
     * the {@code #} of the link. No Location header: an invitation can't be fetched on its own.
     */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    CreatedInvitationResponse createInvitation(@AuthenticationPrincipal Jwt jwt,
                                               @PathVariable("circleId") UUID circleId) {
        return CreatedInvitationResponse.from(
                invitationService.createInvitation(circleId, AuthenticatedUser.idOf(jwt)));
    }

    /**
     * The circle's open invitations, oldest first – without tokens.
     */
    @GetMapping
    InvitationListResponse listOpenInvitations(@AuthenticationPrincipal Jwt jwt,
                                               @PathVariable("circleId") UUID circleId) {
        return InvitationListResponse.from(
                invitationService.findOpenInvitations(circleId, AuthenticatedUser.idOf(jwt)));
    }

    /**
     * Cancels an open invitation – the link stops working at once.
     */
    @DeleteMapping("/{invitationId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void cancelInvitation(@AuthenticationPrincipal Jwt jwt, @PathVariable("circleId") UUID circleId,
                          @PathVariable("invitationId") UUID invitationId) {
        invitationService.cancelInvitation(circleId, invitationId, AuthenticatedUser.idOf(jwt));
    }
}
