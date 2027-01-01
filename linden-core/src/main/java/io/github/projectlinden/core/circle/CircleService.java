package io.github.projectlinden.core.circle;

import io.github.projectlinden.core.storage.FileToDeleteRepository;
import io.github.projectlinden.core.user.AppUserRepository;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * The rules for circles: creating them and, later, who may see and change them.
 */
@Service
public class CircleService {

    private final CircleRepository circleRepository;
    private final CircleMemberRepository circleMemberRepository;
    private final AppUserRepository appUserRepository;
    private final ApplicationEventPublisher events;
    private final FileToDeleteRepository fileToDeleteRepository;

    public CircleService(CircleRepository circleRepository, CircleMemberRepository circleMemberRepository,
                         AppUserRepository appUserRepository, ApplicationEventPublisher events, FileToDeleteRepository fileToDeleteRepository) {
        this.circleRepository = circleRepository;
        this.circleMemberRepository = circleMemberRepository;
        this.appUserRepository = appUserRepository;
        this.events = events;
        this.fileToDeleteRepository = fileToDeleteRepository;
    }

    /**
     * Creates a circle with a sealed name and the id the creator's phone chose (SEC-024); its creator becomes its owner
     * and only member. Both rows are written in one transaction, so a circle never exists without its owner. The
     * creator's user row is created if this is their first request.
     *
     * <p>Safe to repeat: when the id exists already and the caller is still one of its members (the phone retried after
     * a lost answer), the stored circle is returned unchanged and the payload of the repeat is ignored. Anyone else –
     * also the creator after leaving – gets {@link CircleIdTakenException}; nothing is written.
     *
     * @param creatorId the creator's user id (the Keycloak {@code sub})
     * @param circleId  the id the phone chose – a UUID version 4, checked by the API
     * @param payload   the sealed circle name, 1 to {@link Circle#MAX_PAYLOAD_BYTES} bytes
     * @return the circle, and whether this call created it
     * @throws IllegalArgumentException if the payload is empty or too large – nothing is written
     * @throws CircleIdTakenException   if the id belongs to a circle the caller is not a member of
     */
    @Transactional
    public CreatedCircle createCircle(UUID creatorId, UUID circleId, byte[] payload) {
        Circle circle = new Circle(circleId, payload);   // validates the payload before anything is written
        appUserRepository.insertIfAbsent(creatorId);     // this may be the creator's very first request

        if (circleRepository.insertIfAbsent(circle.getId(), circle.getPayload()) == 1) {
            circleMemberRepository.save(new CircleMember(circleId, creatorId, CircleRole.OWNER));
            return new CreatedCircle(storedCircle(circleId), true);
        }
        if (!circleMemberRepository.existsById(new CircleMemberId(circleId, creatorId))) {
            throw new CircleIdTakenException();
        }
        return new CreatedCircle(storedCircle(circleId), false);
    }

    /**
     * The circle as stored, with its database values. Gone a moment after the membership check (the last member left
     * at the same time) counts as taken – the phone simply tries a new id.
     */
    private Circle storedCircle(UUID circleId) {
        return circleRepository.findById(circleId).orElseThrow(CircleIdTakenException::new);
    }

    /**
     * The circles a user is a member of (any role), oldest first. A user the app has never seen simply has none –
     * this only reads, it never creates a user row.
     */
    @Transactional(readOnly = true)
    public List<Circle> findCirclesOf(UUID userId) {
        return List.copyOf(circleRepository.findCirclesOfMember(userId));
    }

    /**
     * A circle, for one of its members.
     *
     * @throws NotAMemberException if the user is not a member – or the circle does not exist (deliberately the same)
     */
    @Transactional(readOnly = true)
    public Circle getCircle(UUID circleId, UUID userId) {
        getMembership(circleId, userId);
        return circleRepository.findById(circleId)
                // a membership guarantees the circle exists (foreign key) – unless it was deleted a moment ago,
                // and then "not a member" is exactly the right answer
                .orElseThrow(() -> new NotAMemberException(circleId));
    }

    /**
     * The user's membership in a circle – the check every circle operation starts with. The role inside it tells
     * whether the user may change the circle.
     *
     * @throws NotAMemberException if the user is not a member – or the circle does not exist (deliberately the same)
     */
    @Transactional(readOnly = true)
    public CircleMember getMembership(UUID circleId, UUID userId) {
        return circleMemberRepository.findById(new CircleMemberId(circleId, userId))
                .orElseThrow(() -> new NotAMemberException(circleId));
    }

    /**
     * Throws unless the user may invite people to the circle – <b>the one place</b> this rule lives (SEC-002): today
     * only the owner. When the owner can give members the invite right (option D), only this method changes.
     *
     * @throws NotAMemberException     if the user is not a member – or the circle does not exist
     * @throws NotCircleOwnerException if the user is a member, but may not invite
     */
    @Transactional(readOnly = true)
    public void requireMayInvite(UUID circleId, UUID userId) {
        if (getMembership(circleId, userId).getRole() != CircleRole.OWNER) {
            throw new NotCircleOwnerException(circleId);
        }
    }

    /**
     * Sets or replaces the user's own sealed profile in this circle. Takes the circle's lock, so a removal at the same
     * moment is seen as "not a member" instead of failing on a row that is gone.
     *
     * @throws NotAMemberException      if the user is not a member – or the circle does not exist
     * @throws IllegalArgumentException if the profile is empty or larger than {@link CircleMember#MAX_PROFILE_BYTES}
     */
    @Transactional
    public void setOwnProfile(UUID circleId, UUID userId, byte[] profile) {
        lockCircle(circleId);
        getMembership(circleId, userId).changeProfile(profile);
    }

    /**
     * Whether the user is a member of the circle – a pure read.
     */
    @Transactional(readOnly = true)
    public boolean isMember(UUID circleId, UUID userId) {
        return circleMemberRepository.existsById(new CircleMemberId(circleId, userId));
    }

    /**
     * The circle's members, longest-standing first – for a member only. The web app shows this list right after joining
     * (the circle as it really is, never the names from the link – SEC-002 9.1c) and on the circle's own screen.
     *
     * @throws NotAMemberException if the user is not a member – or the circle does not exist
     */
    @Transactional(readOnly = true)
    public List<CircleMember> findMembers(UUID circleId, UUID actingUserId) {
        getMembership(circleId, actingUserId);   // members only – everyone else gets "not a member"
        return List.copyOf(circleMemberRepository.findMembersLongestStandingFirst(circleId));
    }

    /**
     * Adds a member with role {@code member} (and their sealed profile, if given). Only for a flow that has already
     * decided who may join – today accepting an invitation. {@code MANDATORY}: runs inside the caller's transaction,
     * after {@link #lockCircle}. Creates the user row on their very first request (decided 2026-11-25, option A).
     *
     * @throws AlreadyMemberException   if the user is already a member – a second guard, so an owner is never
     *                                  overwritten as a plain member
     * @throws IllegalArgumentException if the profile is empty or larger than {@link CircleMember#MAX_PROFILE_BYTES}
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void addMember(UUID circleId, UUID userId, byte @Nullable [] profile) {
        if (circleMemberRepository.existsById(new CircleMemberId(circleId, userId))) {
            throw new AlreadyMemberException(circleId);
        }
        appUserRepository.insertIfAbsent(userId);
        CircleMember member = new CircleMember(circleId, userId, CircleRole.MEMBER);
        if (profile != null) {
            member.changeProfile(profile);
        }
        circleMemberRepository.save(member);
    }

    /**
     * The user leaves the circle – any member, at any time (VISION.md § 5). When the owner leaves while others remain,
     * the longest-standing member becomes owner; when the last member leaves, the circle is deleted.
     *
     * @throws NotAMemberException if the user is not a member – or the circle does not exist (deliberately the same)
     */
    @Transactional
    public void leaveCircle(UUID circleId, UUID userId) {
        // One membership change per circle at a time: two members leaving at once must not both think
        // "someone else is still here" (decided 2026-11-25)
        lockCircle(circleId);

        CircleMember membership = getMembership(circleId, userId);
        List<CircleMember> others = circleMemberRepository.findOtherMembersLongestStandingFirst(circleId, userId);

        if (membership.getRole() == CircleRole.OWNER && !others.isEmpty()) {
            CircleMember newOwner = others.getFirst();
            newOwner.becomeOwner();   // a circle always has an owner
            events.publishEvent(new OwnerChangedEvent(circleId, userId, newOwner.getId().userId()));
        }
        circleMemberRepository.delete(membership);
        if (others.isEmpty()) {
            // the circle's glimt go with it – their photos in object storage must not be left behind (threat model 6)
            fileToDeleteRepository.addEveryFileOfCircle(circleId);
            circleRepository.deleteById(circleId);   // nobody could ever reach it again
        }
    }

    /**
     * The owner removes a member. Takes effect on the member's next request (VISION.md § 5).
     *
     * @throws NotAMemberException           if the acting user is not a member – or the circle does not exist
     * @throws NotCircleOwnerException       if the acting user is a member, but not the owner
     * @throws CannotRemoveYourselfException if the owner names themselves – that is leaving, with its own rules
     * @throws MemberNotFoundException       if the person to remove is not a member
     */
    @Transactional
    public void removeMember(UUID circleId, UUID actingUserId, UUID memberId) {
        lockCircle(circleId);
        CircleMember acting = getMembership(circleId, actingUserId);
        if (acting.getRole() != CircleRole.OWNER) {
            throw new NotCircleOwnerException(circleId);
        }
        if (actingUserId.equals(memberId)) {
            throw new CannotRemoveYourselfException(circleId);
        }
        CircleMember member = circleMemberRepository.findById(new CircleMemberId(circleId, memberId))
                .orElseThrow(() -> new MemberNotFoundException(circleId, memberId));
        circleMemberRepository.delete(member);
        events.publishEvent(new MemberRemovedEvent(circleId, memberId));
    }

    /**
     * Locks the circle's row until the transaction ends – every membership change starts here, so two changes to the
     * same circle happen one after the other (decided 2026-11-25). Creating an invitation takes the same lock, so a
     * change of owner can't slip in between "is the owner" and the insert.
     * <p>
     * {@code MANDATORY}: a lock outside a transaction would be released at once, so calling it without one fails.
     *
     * @throws NotAMemberException if the circle does not exist
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void lockCircle(UUID circleId) {
        circleRepository.findByIdForUpdate(circleId).orElseThrow(() -> new NotAMemberException(circleId));
    }
}
