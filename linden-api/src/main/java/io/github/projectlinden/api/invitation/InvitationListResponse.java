package io.github.projectlinden.api.invitation;

import io.github.projectlinden.core.invitation.Invitation;

import java.util.List;

/**
 * A circle's open invitations, oldest first. An object around the list, so fields can be added later without
 * breaking clients.
 */
public record InvitationListResponse(List<InvitationResponse> invitations) {

    static InvitationListResponse from(List<Invitation> invitations) {
        return new InvitationListResponse(invitations.stream().map(InvitationResponse::from).toList());
    }
}
