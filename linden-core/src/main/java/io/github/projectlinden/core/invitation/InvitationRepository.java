package io.github.projectlinden.core.invitation;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

/**
 * Stores invitations. "Open" means: not used, not cancelled, not expired – always judged by the database's clock.
 */
public interface InvitationRepository extends JpaRepository<Invitation, UUID> {

    /**
     * The circle's open invitations, oldest first (the id breaks ties, so the order never depends on chance).
     */
    @Query(nativeQuery = true, value = """
            SELECT * FROM invitation
            WHERE circle_id = :circleId
              AND used_at IS NULL AND cancelled_at IS NULL AND expires_at > now()
            ORDER BY created_at, id
            """)
    List<Invitation> findOpenInvitations(@Param("circleId") UUID circleId);
}
