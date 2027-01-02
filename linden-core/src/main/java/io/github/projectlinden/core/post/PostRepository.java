package io.github.projectlinden.core.post;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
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

    /**
     * One circle's feed: its finished glimt older than the given position, newest first (the server's time, then id).
     * The caller's membership is part of the same query (threat model 1) – someone removed a moment ago gets nothing,
     * never another circle's glimt. Which circle is read comes only from {@code circleId}, never from the position
     * (threat model 7).
     *
     * @param afterTime the position to continue after – for the first page, a time later than any glimt
     * @param limit     how many rows at most – one more than the page size, to know whether there is more
     */
    @Query(value = """
            SELECT p.* FROM post p
            WHERE p.circle_id = :circleId
              AND p.finished_at IS NOT NULL
              AND EXISTS (SELECT 1 FROM circle_member m WHERE m.circle_id = p.circle_id AND m.user_id = :userId)
              AND (p.created_at, p.id) < (:afterTime, :afterId)
            ORDER BY p.created_at DESC, p.id DESC
            LIMIT :limit
            """, nativeQuery = true)
    List<Post> findCirclePage(@Param("userId") UUID userId, @Param("circleId") UUID circleId,
                              @Param("afterTime") Instant afterTime, @Param("afterId") UUID afterId,
                              @Param("limit") int limit);

    /**
     * The All feed: the finished glimt of every circle the caller is in <b>now</b>, older than the given position,
     * newest first. Leaving a circle takes its glimt out of the next page at once.
     *
     * @param afterTime the position to continue after – for the first page, a time later than any glimt
     * @param limit     how many rows at most – one more than the page size, to know whether there is more
     */
    @Query(value = """
            SELECT p.* FROM post p
            JOIN circle_member m ON m.circle_id = p.circle_id AND m.user_id = :userId
            WHERE p.finished_at IS NOT NULL
              AND (p.created_at, p.id) < (:afterTime, :afterId)
            ORDER BY p.created_at DESC, p.id DESC
            LIMIT :limit
            """, nativeQuery = true)
    List<Post> findAllPage(@Param("userId") UUID userId,
                           @Param("afterTime") Instant afterTime, @Param("afterId") UUID afterId,
                           @Param("limit") int limit);

    /**
     * The glimt a photo file is for – only if the caller is its author <b>and</b> a member of its circle now, in one
     * query (threat model 1: not found and not yours look the same). Locks the row until the transaction ends, so the
     * uploads of one glimt follow each other: two files can never both think they were the last.
     */
    @Query(value = """
            SELECT p.* FROM post p
            WHERE p.id = :postId
              AND p.author_id = :userId
              AND EXISTS (SELECT 1 FROM circle_member m WHERE m.circle_id = p.circle_id AND m.user_id = :userId)
            FOR UPDATE
            """, nativeQuery = true)
    Optional<Post> findOwnPostForUpload(@Param("postId") UUID postId, @Param("userId") UUID userId);

    /**
     * Claims one slot of a glimt (position and size) – never overwrites: the primary key allows each slot once.
     *
     * @return 1 if the slot was free and is now taken; 0 if it was taken already
     */
    @Modifying
    @Query(value = """
            INSERT INTO post_file (post_id, position, size, byte_count)
            VALUES (:postId, :position, :size, :byteCount)
            ON CONFLICT DO NOTHING
            """, nativeQuery = true)
    int insertFileIfAbsent(@Param("postId") UUID postId, @Param("position") int position,
                           @Param("size") String size, @Param("byteCount") int byteCount);

    /**
     * How many files of a glimt have arrived.
     */
    @Query(value = "SELECT count(*) FROM post_file WHERE post_id = :postId", nativeQuery = true)
    int countFiles(@Param("postId") UUID postId);

    /**
     * Marks a glimt finished – from now on it shows in the feed. Only once: a finished glimt keeps its time.
     */
    @Modifying
    @Query(value = "UPDATE post SET finished_at = now() WHERE id = :postId AND finished_at IS NULL", nativeQuery = true)
    int markFinished(@Param("postId") UUID postId);

    /**
     * The circle of a photo file the caller may read: the file has arrived, its glimt is finished (threat model 6)
     * and the caller is a member of its circle now (threat model 1) – all in one query. Empty for every other case,
     * deliberately alike.
     */
    @Query(value = """
            SELECT p.circle_id FROM post p
            JOIN post_file f ON f.post_id = p.id AND f.position = :position AND f.size = :size
            WHERE p.id = :postId
              AND p.finished_at IS NOT NULL
              AND EXISTS (SELECT 1 FROM circle_member m WHERE m.circle_id = p.circle_id AND m.user_id = :userId)
            """, nativeQuery = true)
    Optional<UUID> findCircleOfReadableFile(@Param("postId") UUID postId, @Param("position") int position,
                                            @Param("size") String size, @Param("userId") UUID userId);
}
