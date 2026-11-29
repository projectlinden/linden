package io.github.projectlinden.core.invitation;

import io.github.projectlinden.core.PostgresTestConfiguration;
import io.github.projectlinden.core.circle.*;
import io.github.projectlinden.core.user.AppUserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import java.sql.Timestamp;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

/**
 * The invitation rules against a real Postgres – the lock, the foreign keys and the database's clock take part.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({PostgresTestConfiguration.class, CircleService.class, InvitationService.class})
class InvitationServiceIT {

    private static final UUID OWNER_ID = UUID.fromString("2f4a6c8e-0b1d-4e3f-9a5c-7e9b1d3f5a7c");
    private static final UUID MEMBER_ID = UUID.fromString("6c8e0a2b-4d6f-4a1c-8e3b-5d7f9a1c3e5b");
    private static final UUID STRANGER_ID = UUID.fromString("9e1b3d5f-7a2c-4b4d-a6e8-0c2e4a6c8e0f");
    private static final byte[] PAYLOAD = {0, 70, 97, 109};

    @Autowired
    private InvitationService invitationService;

    @Autowired
    private CircleService circleService;

    @Autowired
    private CircleMemberRepository circleMemberRepository;

    @Autowired
    private InvitationRepository invitationRepository;

    @Autowired
    private AppUserRepository appUserRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private UUID circleId;

    @BeforeEach
    void ownerHasACircleWithOneMoreMember() {
        appUserRepository.insertIfAbsent(OWNER_ID);
        appUserRepository.insertIfAbsent(MEMBER_ID);
        appUserRepository.insertIfAbsent(STRANGER_ID);
        circleId = circleService.createCircle(OWNER_ID, PAYLOAD).getId();
        circleMemberRepository.save(new CircleMember(circleId, MEMBER_ID, CircleRole.MEMBER));
    }

    @Test
    @DisplayName("the owner creates an invitation → only the fingerprint is stored; the token comes back once, with the database's expiry")
    void createInvitation_byTheOwner_storesOnlyTheFingerprint_andReturnsTheToken() {
        // when
        NewInvitation created = invitationService.createInvitation(circleId, OWNER_ID);

        // then
        Map<String, Object> row = jdbcTemplate.queryForMap("SELECT * FROM invitation WHERE id = ?", created.id());
        assertThat((byte[]) row.get("token_hash")).isEqualTo(created.token().fingerprint());
        assertThat(row.get("circle_id")).isEqualTo(circleId);
        assertThat(row.get("invited_by")).isEqualTo(OWNER_ID);
        assertThat(row.values()).noneMatch(value -> String.valueOf(value).contains(created.token().value()));
        assertThat(created.expiresAt()).isEqualTo(((Timestamp) row.get("expires_at")).toInstant());
    }

    @Test
    @DisplayName("a member who is not the owner can't create an invitation – nothing is stored")
    void createInvitation_byAMemberWhoIsNotTheOwner_isRefused() {
        assertThatExceptionOfType(NotCircleOwnerException.class)
                .isThrownBy(() -> invitationService.createInvitation(circleId, MEMBER_ID));
        assertThat(invitationRepository.count()).isZero();
    }

    @Test
    @DisplayName("a non-member and a circle that does not exist get the same answer")
    void createInvitation_byANonMember_orForAMissingCircle_isNotAMember() {
        assertThatExceptionOfType(NotAMemberException.class)
                .isThrownBy(() -> invitationService.createInvitation(circleId, STRANGER_ID));
        assertThatExceptionOfType(NotAMemberException.class)
                .isThrownBy(() -> invitationService.createInvitation(UUID.randomUUID(), OWNER_ID));
        assertThat(invitationRepository.count()).isZero();
    }

    @Test
    @DisplayName("the owner sees the open invitations – a cancelled one is gone from the list")
    void findOpenInvitations_byTheOwner_leavesOutTheCancelledOnes() {
        // given
        NewInvitation cancelled = invitationService.createInvitation(circleId, OWNER_ID);
        NewInvitation open = invitationService.createInvitation(circleId, OWNER_ID);
        invitationService.cancelInvitation(circleId, cancelled.id(), OWNER_ID);

        // when / then
        assertThat(invitationService.findOpenInvitations(circleId, OWNER_ID))
                .extracting(Invitation::getId)
                .containsExactly(open.id());
    }

    @Test
    @DisplayName("only whoever may invite sees the open invitations")
    void findOpenInvitations_byAMemberOrANonMember_isRefused() {
        assertThatExceptionOfType(NotCircleOwnerException.class)
                .isThrownBy(() -> invitationService.findOpenInvitations(circleId, MEMBER_ID));
        assertThatExceptionOfType(NotAMemberException.class)
                .isThrownBy(() -> invitationService.findOpenInvitations(circleId, STRANGER_ID));
    }

    @Test
    @DisplayName("the owner cancels an invitation → it is marked cancelled by the database's clock")
    void cancelInvitation_byTheOwner_marksItCancelled() {
        // given
        NewInvitation created = invitationService.createInvitation(circleId, OWNER_ID);

        // when
        invitationService.cancelInvitation(circleId, created.id(), OWNER_ID);

        // then
        Timestamp cancelledAt = jdbcTemplate.queryForObject(
                "SELECT cancelled_at FROM invitation WHERE id = ?", Timestamp.class, created.id());
        assertThat(cancelledAt).isNotNull();
    }

    @Test
    @DisplayName("cancelling twice, an unknown id or another circle's invitation all get the same 'not found'")
    void cancelInvitation_alreadyCancelled_unknown_orFromAnotherCircle_isNotFound() {
        // given
        NewInvitation created = invitationService.createInvitation(circleId, OWNER_ID);
        invitationService.cancelInvitation(circleId, created.id(), OWNER_ID);

        UUID otherCircleId = circleService.createCircle(STRANGER_ID, PAYLOAD).getId();
        NewInvitation otherCircles = invitationService.createInvitation(otherCircleId, STRANGER_ID);

        // when / then
        assertThatExceptionOfType(InvitationNotFoundException.class)
                .isThrownBy(() -> invitationService.cancelInvitation(circleId, created.id(), OWNER_ID));
        assertThatExceptionOfType(InvitationNotFoundException.class)
                .isThrownBy(() -> invitationService.cancelInvitation(circleId, UUID.randomUUID(), OWNER_ID));
        assertThatExceptionOfType(InvitationNotFoundException.class)
                .isThrownBy(() -> invitationService.cancelInvitation(circleId, otherCircles.id(), OWNER_ID));

        assertThat(invitationService.findOpenInvitations(otherCircleId, STRANGER_ID))
                .as("the other circle's invitation is untouched")
                .extracting(Invitation::getId)
                .containsExactly(otherCircles.id());
    }

    @Test
    @DisplayName("a member who is not the owner can't cancel – the invitation stays open")
    void cancelInvitation_byAMemberWhoIsNotTheOwner_isRefused() {
        // given
        NewInvitation created = invitationService.createInvitation(circleId, OWNER_ID);

        // when / then
        assertThatExceptionOfType(NotCircleOwnerException.class)
                .isThrownBy(() -> invitationService.cancelInvitation(circleId, created.id(), MEMBER_ID));
        assertThat(invitationService.findOpenInvitations(circleId, OWNER_ID))
                .extracting(Invitation::getId)
                .containsExactly(created.id());
    }
}
