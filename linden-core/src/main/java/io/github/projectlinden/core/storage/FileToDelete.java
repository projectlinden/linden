package io.github.projectlinden.core.storage;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.jspecify.annotations.Nullable;

import java.time.Instant;

/**
 * One file in object storage that is still to be removed. No foreign keys on purpose: the rows it came from are gone.
 */
@Entity
@Table(name = "file_to_delete")
public class FileToDelete {

    @Id
    @Column(name = "storage_key")
    private String storageKey;

    @Nullable
    @Column(name = "added_at", nullable = false, insertable = false, updatable = false)
    private Instant addedAt;

    @Column(name = "attempts", nullable = false, insertable = false)
    private int attempts;

    /**
     * For JPA only – rows are added by the queries in {@link FileToDeleteRepository}.
     */
    protected FileToDelete() {
    }

    public String getStorageKey() {
        return storageKey;
    }

    public @Nullable Instant getAddedAt() {
        return addedAt;
    }

    public int getAttempts() {
        return attempts;
    }
}
