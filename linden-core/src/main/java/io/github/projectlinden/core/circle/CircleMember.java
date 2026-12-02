package io.github.projectlinden.core.circle;

import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import org.jspecify.annotations.Nullable;

import java.time.Instant;
import java.util.UUID;

/**
 * A user's membership in a circle, with their role. Holds plain ids, not entity references: the membership check
 * only needs ids, and plain ids avoid lazy-loading surprises.
 */
@Entity
@Table(name = "circle_member")
public class CircleMember {

    /**
     * Same limit as the database check in V4 – a name (and later a nickname) is short; this stops megabytes "as a name".
     */
    public static final int MAX_PROFILE_BYTES = 4096;

    @EmbeddedId
    private CircleMemberId id;

    @Convert(converter = CircleRoleConverter.class)
    @Column(name = "role", nullable = false)
    private CircleRole role;

    @Column(name = "joined_at", nullable = false, insertable = false, updatable = false)
    private @Nullable Instant joinedAt;

    /**
     * The member's name for this circle, sealed on the phone (first byte: format version, 0 = fake lock). The server
     * never reads it. {@code null} until the member sets one – shown as "Member".
     */
    @Column(name = "profile")
    private byte @Nullable [] profile;

    /**
     * For JPA only.
     */
    protected CircleMember() {
    }

    public CircleMember(UUID circleId, UUID userId, CircleRole role) {
        this.id = new CircleMemberId(circleId, userId);
        this.role = role;
    }

    public CircleMemberId getId() {
        return id;
    }

    public CircleRole getRole() {
        return role;
    }

    /**
     * Set by the database on insert – {@code null} until the row has been read back from the database.
     */
    public @Nullable Instant getJoinedAt() {
        return joinedAt;
    }

    /**
     * A copy – changing the returned array never changes the membership. {@code null} if no profile is set yet.
     */
    public byte @Nullable [] getProfile() {
        return profile == null ? null : profile.clone();
    }

    /**
     * Sets or replaces the sealed profile – only through {@link CircleService}, for the member's own membership.
     *
     * @throws IllegalArgumentException if the profile is empty or larger than {@link #MAX_PROFILE_BYTES}
     */
    void changeProfile(byte[] newProfile) {
        if (newProfile.length == 0 || newProfile.length > MAX_PROFILE_BYTES) {
            // the size only – never the content
            throw new IllegalArgumentException(
                    "A member profile must be 1 to " + MAX_PROFILE_BYTES + " bytes, was " + newProfile.length);
        }
        this.profile = newProfile.clone();
    }

    /**
     * Makes this member the circle's owner – used when the owner leaves (the longest-standing member takes over).
     */
    void becomeOwner() {
        this.role = CircleRole.OWNER;
    }

}
