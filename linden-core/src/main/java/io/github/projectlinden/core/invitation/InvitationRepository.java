package io.github.projectlinden.core.invitation;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Stores invitations. State changes happen only through single SQL statements with the database's clock.
 */
public interface InvitationRepository extends JpaRepository<Invitation, UUID> {

    /**
     * "Open": not used, not cancelled, not expired – by the database's clock. The one definition every query uses.
     */
    String OPEN = " used_at IS NULL AND cancelled_at IS NULL AND expires_at > now() ";

    /**
     * The circle's open invitations, oldest first (the id breaks ties, so the order never depends on chance).
     */
    @Query(nativeQuery = true,
            value = "SELECT * FROM invitation WHERE circle_id = :circleId AND" + OPEN + "ORDER BY created_at, id")
    List<Invitation> findOpenInvitations(@Param("circleId") UUID circleId);

    /**
     * Cancels the invitation if it belongs to this circle and is still open – in one statement, so a parallel
     * accept or cancel can't interleave.
     *
     * @return 1 if it was cancelled, 0 if there was nothing open to cancel
     */
    @Modifying
    @Query(nativeQuery = true, value = "UPDATE invitation SET cancelled_at = now() "
            + "WHERE id = :invitationId AND circle_id = :circleId AND" + OPEN)
    int cancelIfOpen(@Param("circleId") UUID circleId, @Param("invitationId") UUID invitationId);

    /**
     * Cancels every open invitation of the circle – after a member was removed (SEC-002, the "spare link" gap).
     */
    @Modifying
    @Query(nativeQuery = true,
            value = "UPDATE invitation SET cancelled_at = now() WHERE circle_id = :circleId AND" + OPEN)
    int cancelAllOpen(@Param("circleId") UUID circleId);

    /**
     * Cancels one inviter's open invitations in the circle – after a change of owner.
     */
    @Modifying
    @Query(nativeQuery = true, value = "UPDATE invitation SET cancelled_at = now() "
            + "WHERE circle_id = :circleId AND invited_by = :invitedBy AND" + OPEN)
    int cancelAllOpenBy(@Param("circleId") UUID circleId, @Param("invitedBy") UUID invitedBy);

    /**
     * The open invitation with this fingerprint – the only way an invitation is found from a link.
     */
    @Query(nativeQuery = true, value = "SELECT * FROM invitation WHERE token_hash = :tokenHash AND" + OPEN)
    Optional<Invitation> findOpenByTokenHash(@Param("tokenHash") byte[] tokenHash);

    /**
     * Uses the invitation up – only if it is still open, in one statement, so two accepts can't both win.
     *
     * @return 1 if this call claimed it, 0 if it was no longer open
     */
    @Modifying
    @Query(nativeQuery = true,
            value = "UPDATE invitation SET used_at = now() WHERE id = :invitationId AND" + OPEN)
    int claimIfOpen(@Param("invitationId") UUID invitationId);

    /**
     * Marks the open invitation "account requested" – once per link (SEC-002). 1 = marked, 0 = not open or already marked.
     */
    @Modifying
    @Query(nativeQuery = true, value = "UPDATE invitation SET account_requested_at = now() "
            + "WHERE token_hash = :tokenHash AND" + OPEN + "AND account_requested_at IS NULL")
    int markAccountRequested(@Param("tokenHash") byte[] tokenHash);

    /**
     * Undoes the mark when no account was made – the link works for another try.
     */
    @Modifying
    @Query(nativeQuery = true, value = "UPDATE invitation SET account_requested_at = NULL WHERE token_hash = :tokenHash")
    int clearAccountRequested(@Param("tokenHash") byte[] tokenHash);

}
