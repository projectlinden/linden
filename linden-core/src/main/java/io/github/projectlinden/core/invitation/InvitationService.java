package io.github.projectlinden.core.invitation;

import io.github.projectlinden.core.circle.AlreadyMemberException;
import io.github.projectlinden.core.circle.CircleService;
import io.github.projectlinden.core.circle.MemberRemovedEvent;
import io.github.projectlinden.core.circle.NotAMemberException;
import io.github.projectlinden.core.circle.NotCircleOwnerException;
import io.github.projectlinden.core.circle.OwnerChangedEvent;
import org.jspecify.annotations.Nullable;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * The rules for invitations: who may create, see and cancel them. Who may invite is decided in
 * {@link CircleService#requireMayInvite(UUID, UUID)} – not here.
 */
@Service
public class InvitationService {

    private final InvitationRepository invitationRepository;
    private final CircleService circleService;

    public InvitationService(InvitationRepository invitationRepository, CircleService circleService) {
        this.invitationRepository = invitationRepository;
        this.circleService = circleService;
    }

    /**
     * Creates a one-time invitation, valid for 72 hours (the database's clock).
     *
     * @return the invitation with its token – the only time the token is ever returned
     * @throws NotAMemberException     if the user is not a member – or the circle does not exist
     * @throws NotCircleOwnerException if the user may not invite
     */
    @Transactional
    public NewInvitation createInvitation(UUID circleId, UUID actingUserId) {
        circleService.lockCircle(circleId);   // the same lock as a change of owner – see CircleService#lockCircle
        circleService.requireMayInvite(circleId, actingUserId);

        InvitationToken token = InvitationToken.generate();
        Invitation saved = invitationRepository.saveAndFlush(
                new Invitation(UUID.randomUUID(), circleId, actingUserId, token));
        // saveAndFlush runs the INSERT now, so @Generated has read expires_at back
        return new NewInvitation(saved.getId(), token, Objects.requireNonNull(saved.getExpiresAt()));
    }

    /**
     * The circle's open invitations, oldest first – for whoever may invite.
     *
     * @throws NotAMemberException     if the user is not a member – or the circle does not exist
     * @throws NotCircleOwnerException if the user may not invite
     */
    @Transactional(readOnly = true)
    public List<Invitation> findOpenInvitations(UUID circleId, UUID actingUserId) {
        circleService.requireMayInvite(circleId, actingUserId);
        return List.copyOf(invitationRepository.findOpenInvitations(circleId));
    }

    /**
     * Cancels an open invitation of this circle.
     *
     * @throws NotAMemberException         if the user is not a member – or the circle does not exist
     * @throws NotCircleOwnerException     if the user may not invite
     * @throws InvitationNotFoundException if no open invitation with this id belongs to the circle
     */
    @Transactional
    public void cancelInvitation(UUID circleId, UUID invitationId, UUID actingUserId) {
        circleService.requireMayInvite(circleId, actingUserId);
        if (invitationRepository.cancelIfOpen(circleId, invitationId) == 0) {
            throw new InvitationNotFoundException();
        }
    }

    /**
     * A removed member must not come back through a "spare link": all open invitations of the circle are cancelled
     * (SEC-002). Runs inside the removal's transaction.
     */
    @EventListener
    @Transactional(propagation = Propagation.MANDATORY)
    public void onMemberRemoved(MemberRemovedEvent event) {
        invitationRepository.cancelAllOpen(event.circleId());
    }

    /**
     * A person who is no longer the owner must not keep live links: their open invitations are cancelled (SEC-002).
     * Runs inside the transaction that changed the owner.
     */
    @EventListener
    @Transactional(propagation = Propagation.MANDATORY)
    public void onOwnerChanged(OwnerChangedEvent event) {
        invitationRepository.cancelAllOpenBy(event.circleId(), event.previousOwnerId());
    }

    /**
     * A logged-in person accepts an invitation and becomes a member – the only way into a circle (ADR-0010). Who joins
     * comes only from the login token (the caller passes it), never from the request body.
     *
     * @param rawToken the token from the link, as text – malformed counts as unknown
     * @param profile  the joining member's sealed profile, or {@code null}
     * @return the circle's id – the web app then shows the circle as it really is (SEC-002 9.1c)
     * @throws InvitationNotFoundException if the token is malformed, unknown, expired, used or cancelled, or the circle
     *                                     is gone – always the same answer
     * @throws AlreadyMemberException      if the user is already a member – the link stays open
     */
    @Transactional
    public UUID acceptInvitation(String rawToken, byte @Nullable [] profile, UUID userId) {
        InvitationToken token;
        try {
            token = new InvitationToken(rawToken);
        } catch (IllegalArgumentException _) {
            throw new InvitationNotFoundException();   // malformed looks exactly like unknown
        }
        Invitation invitation = invitationRepository.findOpenByTokenHash(token.fingerprint())
                .orElseThrow(InvitationNotFoundException::new);
        UUID circleId = invitation.getCircleId();

        try {
            circleService.lockCircle(circleId);
        } catch (NotAMemberException _) {
            throw new InvitationNotFoundException();   // the circle was deleted meanwhile
        }
        if (circleService.isMember(circleId, userId)) {
            throw new AlreadyMemberException(circleId);   // checked before anything changes: the link stays open
        }
        if (invitationRepository.claimIfOpen(invitation.getId()) == 0) {
            throw new InvitationNotFoundException();   // someone else was faster
        }
        circleService.addMember(circleId, userId, profile);
        return circleId;
    }
}
