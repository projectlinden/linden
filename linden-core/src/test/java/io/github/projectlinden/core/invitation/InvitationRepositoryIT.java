package io.github.projectlinden.core.invitation;

import io.github.projectlinden.core.PostgresTestConfiguration;
import io.github.projectlinden.core.circle.Circle;
import io.github.projectlinden.core.circle.CircleRepository;
import io.github.projectlinden.core.user.AppUserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(PostgresTestConfiguration.class)
class InvitationRepositoryIT {

    private static final UUID CIRCLE_ID = UUID.fromString("5b8e1c3a-9d2f-4a6b-8c1e-3f5a7b9d1e2c");
    private static final UUID OTHER_CIRCLE_ID = UUID.fromString("a2c4e6f8-1b3d-4f5a-9c7e-0d2f4a6c8e1b");
    private static final UUID OWNER_ID = UUID.fromString("7d9f1b3c-5e2a-4c8d-a6f0-2b4d6f8a1c3e");
    private static final byte[] PAYLOAD = {0, 70, 97, 109};

    @Autowired
    private InvitationRepository invitationRepository;

    @Autowired
    private CircleRepository circleRepository;

    @Autowired
    private AppUserRepository appUserRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void createOwnerAndCircles() {
        // the circle and the inviter must exist first (foreign keys)
        appUserRepository.insertIfAbsent(OWNER_ID);
        circleRepository.save(new Circle(CIRCLE_ID, PAYLOAD));
        circleRepository.save(new Circle(OTHER_CIRCLE_ID, PAYLOAD));
    }

    @Test
    @DisplayName("only the token's fingerprint is stored, and the database sets created_at and expires_at = created_at + 72 h")
    void save_storesOnlyTheFingerprint_andTheDatabaseSetsBothTimes() {
        // given
        InvitationToken token = InvitationToken.generate();
        UUID id = UUID.fromString("1e3a5c7e-9b2d-4f6a-8c0e-2a4c6e8a0b2d");

        // when
        Invitation saved = invitationRepository.saveAndFlush(new Invitation(id, CIRCLE_ID, OWNER_ID, token));

        // then – Hibernate read the database's times back (@Generated)
        assertThat(saved.getCreatedAt()).isNotNull();
        assertThat(saved.getExpiresAt()).isNotNull();

        Map<String, Object> row = jdbcTemplate.queryForMap("SELECT * FROM invitation WHERE id = ?", id);
        assertThat((byte[]) row.get("token_hash")).isEqualTo(token.fingerprint());
        assertThat(row.values()).noneMatch(value -> String.valueOf(value).contains(token.value()));

        Instant createdAt = ((java.sql.Timestamp) row.get("created_at")).toInstant();
        Instant expiresAt = ((java.sql.Timestamp) row.get("expires_at")).toInstant();
        assertThat(Duration.between(createdAt, expiresAt)).isEqualTo(Duration.ofHours(72));
    }

    @Test
    @DisplayName("open invitations of one circle, oldest first – used, cancelled, expired and other circles' are left out")
    void findOpenInvitations_returnsOnlyOpenOnesOfThisCircle_oldestFirst() {
        // given – the newer one has the smaller id, so only created_at can put the older one first
        UUID older = UUID.fromString("f0000000-0000-4000-8000-000000000001");
        UUID newer = UUID.fromString("10000000-0000-4000-8000-000000000002");
        UUID used = UUID.fromString("20000000-0000-4000-8000-000000000003");
        UUID cancelled = UUID.fromString("30000000-0000-4000-8000-000000000004");
        UUID expired = UUID.fromString("40000000-0000-4000-8000-000000000005");
        UUID otherCircle = UUID.fromString("50000000-0000-4000-8000-000000000006");
        for (UUID id : new UUID[]{older, newer, used, cancelled, expired}) {
            invitationRepository.saveAndFlush(new Invitation(id, CIRCLE_ID, OWNER_ID, InvitationToken.generate()));
        }
        invitationRepository.saveAndFlush(
                new Invitation(otherCircle, OTHER_CIRCLE_ID, OWNER_ID, InvitationToken.generate()));

        jdbcTemplate.update("UPDATE invitation SET created_at = now() - interval '2 hours' WHERE id = ?", older);
        jdbcTemplate.update("UPDATE invitation SET used_at = now() WHERE id = ?", used);
        jdbcTemplate.update("UPDATE invitation SET cancelled_at = now() WHERE id = ?", cancelled);
        // expires_at must stay after created_at (CHECK), so both move into the past
        jdbcTemplate.update("""
                UPDATE invitation
                SET created_at = now() - interval '4 days', expires_at = now() - interval '1 day'
                WHERE id = ?""", expired);

        // when
        var open = invitationRepository.findOpenInvitations(CIRCLE_ID);

        // then
        assertThat(open).extracting(Invitation::getId).containsExactly(older, newer);
    }

    @Test
    @DisplayName("two invitations with the same fingerprint are refused by the database – never a silent duplicate")
    void save_withAnAlreadyStoredFingerprint_isRefused() {
        // given
        InvitationToken token = InvitationToken.generate();
        invitationRepository.saveAndFlush(new Invitation(UUID.randomUUID(), CIRCLE_ID, OWNER_ID, token));

        // when / then
        assertThatThrownBy(() -> invitationRepository.saveAndFlush(
                new Invitation(UUID.randomUUID(), CIRCLE_ID, OWNER_ID, token)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
