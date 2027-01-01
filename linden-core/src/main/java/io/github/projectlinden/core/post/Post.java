package io.github.projectlinden.core.post;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.jspecify.annotations.Nullable;

import java.time.Instant;
import java.util.UUID;

/**
 * A glimt. Its text, tiny blurs, photo keys and mentions are sealed on the phone and stored as an opaque
 * {@code payload} (first byte: format version, {@code 0} = fake lock) – the server never reads it.
 */
@Entity
@Table(name = "post")
public class Post {

    /**
     * Same limit as the database check in V5 (decided 2026-12-31) – text and a few small blurs fit easily.
     */
    public static final int MAX_PAYLOAD_BYTES = 64 * 1024;

    /**
     * Same limit as the database check in V5.
     */
    public static final int MAX_PHOTOS = 4;

    @Id
    private UUID id;

    @Column(name = "circle_id", nullable = false, updatable = false)
    private UUID circleId;

    @Nullable   // empty once the author's account is deleted – shown as "Former member"
    @Column(name = "author_id", updatable = false)
    private UUID authorId;

    @Column(name = "payload", nullable = false, updatable = false)
    private byte[] payload;

    @Column(name = "photo_count", nullable = false, updatable = false)
    private int photoCount;

    @Nullable
    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private Instant createdAt;

    @Nullable
    @Column(name = "finished_at", insertable = false, updatable = false)
    private Instant finishedAt;

    /**
     * For JPA only.
     */
    protected Post() {
    }

    /**
     * @throws IllegalArgumentException if the payload is empty or the photo count is not 0 to {@link #MAX_PHOTOS}
     * @throws PostTooLargeException    if the payload is larger than {@link #MAX_PAYLOAD_BYTES}
     */
    public Post(UUID id, UUID circleId, UUID authorId, byte[] payload, int photoCount) {
        if (payload.length == 0) {
            throw new IllegalArgumentException("A post payload must not be empty");
        }
        if (payload.length > MAX_PAYLOAD_BYTES) {
            throw new PostTooLargeException();
        }
        if (photoCount < 0 || photoCount > MAX_PHOTOS) {
            throw new IllegalArgumentException("A post has 0 to " + MAX_PHOTOS + " photos, was " + photoCount);
        }
        this.id = id;
        this.circleId = circleId;
        this.authorId = authorId;
        this.payload = payload.clone();
        this.photoCount = photoCount;
    }

    public UUID getId() {
        return id;
    }

    public UUID getCircleId() {
        return circleId;
    }

    public @Nullable UUID getAuthorId() {
        return authorId;
    }

    /**
     * A copy – changing the returned array never changes the glimt.
     */
    public byte[] getPayload() {
        return payload.clone();
    }

    public int getPhotoCount() {
        return photoCount;
    }

    /**
     * Set by the database on insert – the server's clock, never the phone's.
     */
    public @Nullable Instant getCreatedAt() {
        return createdAt;
    }

    /**
     * Whether every photo has arrived (at once without photos). An unfinished glimt is shown in nobody's feed.
     */
    public boolean isFinished() {
        return finishedAt != null;
    }
}
