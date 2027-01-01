package io.github.projectlinden.core.storage;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.UUID;

/**
 * The list of files still to be removed from object storage – emptied by a background job that retries.
 */
public interface FileToDeleteRepository extends JpaRepository<FileToDelete, String> {

    /**
     * Puts every uploaded photo file of the circle on the list – call it <b>before</b> the circle is deleted, in the
     * same transaction, because deleting the circle deletes its glimt and their file rows with it.
     *
     * <p>Builds the same address as {@code StorageKeys.photo}; if the two drift apart,
     * {@code CircleServiceIT.leaveCircle_asLastMember_putsEveryFileOfTheCircleOnTheDeleteList} turns red.
     * A file already on the list stays there once.
     *
     * @return how many files were added
     */
    @Modifying
    @Query(value = """
            INSERT INTO file_to_delete (storage_key)
            SELECT 'circles/' || p.circle_id || '/posts/' || p.id || '/' || f.position || '-' || f.size
            FROM post_file f
            JOIN post p ON p.id = f.post_id
            WHERE p.circle_id = :circleId
            ON CONFLICT (storage_key) DO NOTHING
            """, nativeQuery = true)
    int addEveryFileOfCircle(@Param("circleId") UUID circleId);
}
