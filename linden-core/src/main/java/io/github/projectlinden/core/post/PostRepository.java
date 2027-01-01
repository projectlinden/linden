package io.github.projectlinden.core.post;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.UUID;

/**
 * Stores glimt. Who may see them comes from the circle's membership table, checked in the same query.
 */
public interface PostRepository extends JpaRepository<Post, UUID> {

    /**
     * Creates the glimt – but only if its author is a member of the circle at this moment, and only if the id is new.
     * Both in one statement (threat model 1): there is no gap between "is a member" and the insert. Never overwrites –
     * an existing glimt keeps its author and its package. (Spring Data's {@code save} would merge, that is overwrite,
     * because the id comes from the phone.) Without photos, it is finished at once.
     *
     * <p>When another transaction is inserting the same id at the same moment, Postgres makes this one wait until the
     * other has finished: then this returns 0 if the other committed.
     *
     * @return 1 if the glimt was created; 0 if the author is not a member, or the id was already taken
     */
    @Modifying
    @Query(value = """
            INSERT INTO post (id, circle_id, author_id, payload, photo_count, finished_at)
            SELECT :id, :circleId, :authorId, :payload, :photoCount,
                   CASE WHEN :photoCount = 0 THEN now() END
            WHERE EXISTS (SELECT 1 FROM circle_member WHERE circle_id = :circleId AND user_id = :authorId)
            ON CONFLICT (id) DO NOTHING
            """, nativeQuery = true)
    int insertIfMemberAndAbsent(@Param("id") UUID id, @Param("circleId") UUID circleId,
                                @Param("authorId") UUID authorId, @Param("payload") byte[] payload,
                                @Param("photoCount") int photoCount);
}
