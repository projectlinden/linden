package io.github.projectlinden.core.invitation;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.Generated;
import org.jspecify.annotations.Nullable;

import java.time.Instant;
import java.util.UUID;

/**
 * A one-time invitation to a circle. Only the token's SHA-256 fingerprint is stored – never the token.
 * <p>
 * {@code used_at}, {@code cancelled_at} and {@code account_requested_at} are deliberately not mapped: they change only
 * through single SQL statements in {@link InvitationRepository}, with the database's clock.
 */
@Entity
@Table(name = "invitation")
public class Invitation {

    @Id
    private UUID id;

    @Column(name = "circle_id", nullable = false, updatable = false)
    private UUID circleId;

    /**
     * The actual inviter – today always the owner, later maybe a member with the invite right.
     */
    @Column(name = "invited_by", nullable = false, updatable = false)
    private UUID invitedBy;

    /**
     * No getter on purpose: the fingerprint never leaves the core module.
     */
    @Column(name = "token_hash", nullable = false, updatable = false)
    private byte[] tokenHash;

    @Generated
    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private @Nullable Instant createdAt;

    @Generated
    @Column(name = "expires_at", nullable = false, insertable = false, updatable = false)
    private @Nullable Instant expiresAt;

    /**
     * For JPA only.
     */
    protected Invitation() {
    }

    public Invitation(UUID id, UUID circleId, UUID invitedBy, InvitationToken token) {
        this.id = id;
        this.circleId = circleId;
        this.invitedBy = invitedBy;
        this.tokenHash = token.fingerprint();
    }

    public UUID getId() {
        return id;
    }

    public UUID getCircleId() {
        return circleId;
    }

    public UUID getInvitedBy() {
        return invitedBy;
    }

    /**
     * Set by the database on insert – read back by Hibernate after the insert has been flushed.
     */
    public @Nullable Instant getCreatedAt() {
        return createdAt;
    }

    /**
     * {@code created_at + 72 hours}, set by the database on insert – read back after the insert has been flushed.
     */
    public @Nullable Instant getExpiresAt() {
        return expiresAt;
    }
}
