package io.github.projectlinden.core.circle;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Stores circles. Who is in which circle lives in the membership table.
 */
public interface CircleRepository extends JpaRepository<Circle, UUID> {

    /**
     * The circles a user is a member of (any role), oldest first. The name is encrypted, so the server can only order
     * by time; the id breaks ties, so the order never depends on chance.
     */
    @Query("""
            SELECT c FROM Circle c
            JOIN CircleMember m ON m.id.circleId = c.id
            WHERE m.id.userId = :userId
            ORDER BY c.createdAt, c.id
            """)
    List<Circle> findCirclesOfMember(@Param("userId") UUID userId);

    /**
     * The circle, with its row locked until the transaction ends ({@code SELECT … FOR UPDATE}). Membership changes take
     * this lock first, so two of them on the same circle happen one after the other – never interleaved.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM Circle c WHERE c.id = :circleId")
    Optional<Circle> findByIdForUpdate(@Param("circleId") UUID circleId);

    /**
     * Creates the circle unless one with this id exists already – atomically. Never overwrites: an existing circle,
     * whoever made it, keeps its name. (Spring Data's {@code save} would merge – that is, overwrite – a circle whose
     * id is already taken, because the id now comes from the phone.)
     *
     * <p>When another transaction is inserting the same id at the same moment, Postgres makes this one wait until the
     * other has finished: then this returns 0 if the other committed.
     *
     * @return 1 if the circle was created, 0 if the id was already taken
     */
    @Modifying
    @Query(value = "INSERT INTO circle (id, payload) VALUES (:id, :payload) ON CONFLICT (id) DO NOTHING",
            nativeQuery = true)
    int insertIfAbsent(@Param("id") UUID id, @Param("payload") byte[] payload);
}
