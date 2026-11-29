package io.github.projectlinden.core.invitation;

import io.github.projectlinden.core.circle.CircleService;
import io.github.projectlinden.core.circle.MemberRemovedEvent;
import io.github.projectlinden.core.circle.NotAMemberException;
import io.github.projectlinden.core.circle.NotCircleOwnerException;
import io.github.projectlinden.core.circle.OwnerChangedEvent;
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
}
