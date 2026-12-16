package io.github.projectlinden.core.invitation;

import io.github.projectlinden.core.PostgresTestConfiguration;
import io.github.projectlinden.core.circle.AlreadyMemberException;
import io.github.projectlinden.core.circle.CircleMember;
import io.github.projectlinden.core.circle.CircleMemberRepository;
import io.github.projectlinden.core.circle.CircleRole;
import io.github.projectlinden.core.circle.CircleService;
import io.github.projectlinden.core.circle.NotAMemberException;
import io.github.projectlinden.core.circle.NotCircleOwnerException;
import io.github.projectlinden.core.user.AppUserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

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
    private static final int RACE_ROUNDS = 20;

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

    @Autowired
    private jakarta.persistence.EntityManager entityManager;


    private UUID circleId;

    @BeforeEach
    void ownerHasACircleWithOneMoreMember() {
        // JdbcTemplate, not insertIfAbsent: the race test runs without a transaction,
        // and a @Modifying query refuses to run outside one
        for (UUID userId : List.of(OWNER_ID, MEMBER_ID, STRANGER_ID)) {
            jdbcTemplate.update("INSERT INTO app_user (id) VALUES (?) ON CONFLICT DO NOTHING", userId);
        }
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

    @Test
    @DisplayName("removing a member cancels every open invitation of the circle – other circles' stay open")
    void removeMember_cancelsAllOpenInvitationsOfTheCircle_only() {
        // given
        invitationService.createInvitation(circleId, OWNER_ID);
        invitationService.createInvitation(circleId, OWNER_ID);
        UUID otherCircleId = circleService.createCircle(STRANGER_ID, PAYLOAD).getId();
        NewInvitation otherCircles = invitationService.createInvitation(otherCircleId, STRANGER_ID);

        // when
        circleService.removeMember(circleId, OWNER_ID, MEMBER_ID);

        // then
        assertThat(invitationService.findOpenInvitations(circleId, OWNER_ID)).isEmpty();
        assertThat(invitationService.findOpenInvitations(otherCircleId, STRANGER_ID))
                .extracting(Invitation::getId)
                .containsExactly(otherCircles.id());
    }

    @Test
    @DisplayName("a refused removal cancels nothing")
    void removeMember_refused_leavesTheInvitationsOpen() {
        // given
        NewInvitation created = invitationService.createInvitation(circleId, OWNER_ID);

        // when – a member who is not the owner tries to remove the owner
        assertThatExceptionOfType(NotCircleOwnerException.class)
                .isThrownBy(() -> circleService.removeMember(circleId, MEMBER_ID, OWNER_ID));

        // then
        assertThat(invitationService.findOpenInvitations(circleId, OWNER_ID))
                .extracting(Invitation::getId)
                .containsExactly(created.id());
    }

    @Test
    @DisplayName("the owner leaves → their open invitations are cancelled; the new owner can invite again")
    void leaveCircle_byTheOwner_cancelsTheOldOwnersInvitations() {
        // given
        invitationService.createInvitation(circleId, OWNER_ID);

        // when – the member is the longest-standing other member and becomes owner
        circleService.leaveCircle(circleId, OWNER_ID);
        NewInvitation fresh = invitationService.createInvitation(circleId, MEMBER_ID);

        // then
        assertThat(invitationService.findOpenInvitations(circleId, MEMBER_ID))
                .extracting(Invitation::getId)
                .containsExactly(fresh.id());
    }

    @Test
    @DisplayName("a member who is not the owner leaves → the owner's invitations stay open")
    void leaveCircle_byAMember_leavesTheOwnersInvitationsOpen() {
        // given
        NewInvitation created = invitationService.createInvitation(circleId, OWNER_ID);

        // when
        circleService.leaveCircle(circleId, MEMBER_ID);

        // then
        assertThat(invitationService.findOpenInvitations(circleId, OWNER_ID))
                .extracting(Invitation::getId)
                .containsExactly(created.id());
    }

    // A deadlock or a lost wake-up must fail the test, not hang the build: the test runs in its own thread and is
    // abandoned after a minute – a normal run takes a few seconds (moved here from web item 3, 2026-12-03)
    @Timeout(value = 60, unit = TimeUnit.SECONDS, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)   // each call commits on its own, like real requests
    @DisplayName("the owner creates an invitation while leaving → no open invitation of the old owner survives")
    void createInvitation_whileTheOwnerLeaves_leavesNoOpenInvitation() throws Exception {
        List<UUID> circleIds = new ArrayList<>(List.of(circleId));   // @BeforeEach committed its circle too
        try (ExecutorService threads = Executors.newFixedThreadPool(2)) {
            for (int round = 1; round <= RACE_ROUNDS; round++) {
                // given – a fresh circle with the owner and one member
                UUID raceCircleId = circleService.createCircle(OWNER_ID, PAYLOAD).getId();
                circleIds.add(raceCircleId);
                circleMemberRepository.save(new CircleMember(raceCircleId, MEMBER_ID, CircleRole.MEMBER));
                CountDownLatch startTogether = new CountDownLatch(1);
                Future<?> ownerInvites = threads.submit(() -> {
                    startTogether.await();
                    try {
                        invitationService.createInvitation(raceCircleId, OWNER_ID);
                    } catch (NotAMemberException alreadyLeft) {
                        // the leave came first – refusing is a correct outcome
                    }
                    return null;
                });
                Future<?> ownerLeaves = threads.submit(() -> {
                    startTogether.await();
                    circleService.leaveCircle(raceCircleId, OWNER_ID);
                    return null;
                });

                // when
                startTogether.countDown();
                ownerInvites.get();   // rethrows any other error from the thread
                ownerLeaves.get();

                // then – either created first and cancelled by the leave, or refused
                Integer open = jdbcTemplate.queryForObject(
                        "SELECT count(*) FROM invitation WHERE circle_id = ? AND" + InvitationRepository.OPEN,
                        Integer.class, raceCircleId);
                assertThat(open).as("open invitations after round %d", round).isZero();
            }
        } finally {
            // this test commits – clean up, so the other tests start from an empty database
            circleIds.forEach(id -> jdbcTemplate.update("DELETE FROM circle WHERE id = ?", id));
            jdbcTemplate.update("DELETE FROM app_user WHERE id IN (?, ?, ?)", OWNER_ID, MEMBER_ID, STRANGER_ID);
        }
    }

    @Test
    @DisplayName("a logged-in person accepts → member with role member, sealed profile stored, link used up, circle id returned")
    void acceptInvitation_makesThemAMember_andUsesUpTheLink() {
        // given
        NewInvitation invitation = invitationService.createInvitation(circleId, OWNER_ID);
        byte[] profile = {0, 69, 114, 105, 107};

        // when
        UUID joined = invitationService.acceptInvitation(invitation.token().value(), profile, STRANGER_ID);
        entityManager.flush();

        // then
        assertThat(joined).isEqualTo(circleId);
        Map<String, Object> membership = jdbcTemplate.queryForMap(
                "SELECT role, profile FROM circle_member WHERE circle_id = ? AND user_id = ?", circleId, STRANGER_ID);
        assertThat(membership.get("role")).isEqualTo("member");
        assertThat((byte[]) membership.get("profile")).isEqualTo(profile);
        assertThat(usedAt(invitation.id())).isNotNull();
    }

    @Test
    @DisplayName("accept without a profile → a member without one (shown as \"Member\")")
    void acceptInvitation_withoutProfile_makesAMemberWithoutOne() {
        // given
        NewInvitation invitation = invitationService.createInvitation(circleId, OWNER_ID);

        // when
        invitationService.acceptInvitation(invitation.token().value(), null, STRANGER_ID);
        entityManager.flush();

        // then
        byte[] stored = jdbcTemplate.queryForObject(
                "SELECT profile FROM circle_member WHERE circle_id = ? AND user_id = ?", byte[].class,
                circleId, STRANGER_ID);
        assertThat(stored).isNull();
    }

    @Test
    @DisplayName("malformed, unknown, cancelled, expired and used links all get the same 'not found'")
    void acceptInvitation_malformedUnknownCancelledExpiredOrUsed_isNotFound() {
        // given
        NewInvitation cancelled = invitationService.createInvitation(circleId, OWNER_ID);
        invitationService.cancelInvitation(circleId, cancelled.id(), OWNER_ID);

        NewInvitation expired = invitationService.createInvitation(circleId, OWNER_ID);
        jdbcTemplate.update("""
                UPDATE invitation
                SET created_at = now() - interval '4 days', expires_at = now() - interval '1 day'
                WHERE id = ?""", expired.id());

        NewInvitation used = invitationService.createInvitation(circleId, OWNER_ID);
        invitationService.acceptInvitation(used.token().value(), null, STRANGER_ID);
        UUID latecomer = UUID.fromString("4b6d8f0a-2c4e-4f6a-8b0d-2e4f6a8c0e2b");

        // when + then
        for (String token : List.of("not-a-token", InvitationToken.generate().value(), cancelled.token().value(),
                expired.token().value(), used.token().value())) {
            assertThatExceptionOfType(InvitationNotFoundException.class)
                    .isThrownBy(() -> invitationService.acceptInvitation(token, null, latecomer));
        }
        assertThat(invitationService.findOpenInvitations(circleId, OWNER_ID)).isEmpty();
    }

    @Test
    @DisplayName("a member accepts a link to their own circle → already a member; the link stays open")
    void acceptInvitation_byAMember_isAlreadyMember_andTheLinkStaysOpen() {
        // given
        NewInvitation invitation = invitationService.createInvitation(circleId, OWNER_ID);

        // when + then
        assertThatExceptionOfType(AlreadyMemberException.class)
                .isThrownBy(() -> invitationService.acceptInvitation(invitation.token().value(), null, MEMBER_ID));
        assertThat(usedAt(invitation.id())).isNull();
    }

    @Test
    @DisplayName("an invitation whose circle was deleted → not found, like any other dead link")
    void acceptInvitation_whenTheCircleWasDeleted_isNotFound() {
        // given
        NewInvitation invitation = invitationService.createInvitation(circleId, OWNER_ID);
        jdbcTemplate.update("DELETE FROM circle WHERE id = ?", circleId);   // its invitations go by cascade

        // when + then
        assertThatExceptionOfType(InvitationNotFoundException.class)
                .isThrownBy(() -> invitationService.acceptInvitation(invitation.token().value(), null, STRANGER_ID));
    }

    @Test
    @DisplayName("an account was already requested through the link → it can still be accepted (ADR-0010)")
    void acceptInvitation_afterAnAccountWasRequested_stillWorks() {
        // given
        NewInvitation invitation = invitationService.createInvitation(circleId, OWNER_ID);
        jdbcTemplate.update("UPDATE invitation SET account_requested_at = now() WHERE id = ?", invitation.id());

        // when
        invitationService.acceptInvitation(invitation.token().value(), null, STRANGER_ID);

        // then
        assertThat(circleService.isMember(circleId, STRANGER_ID)).isTrue();
    }

    @Test
    @DisplayName("a person's very first request is the accept → their user row is created too")
    void acceptInvitation_byAUserWithoutAUserRow_createsTheUserRow() {
        // given
        NewInvitation invitation = invitationService.createInvitation(circleId, OWNER_ID);
        UUID brandNew = UUID.fromString("7a9c1e3b-5d7f-4b9d-8f1a-3c5e7a9c1e3b");

        // when
        invitationService.acceptInvitation(invitation.token().value(), null, brandNew);
        entityManager.flush();

        // then
        Integer users = jdbcTemplate.queryForObject("SELECT count(*) FROM app_user WHERE id = ?", Integer.class, brandNew);
        assertThat(users).isOne();
    }

    private Timestamp usedAt(UUID invitationId) {
        return jdbcTemplate.queryForObject("SELECT used_at FROM invitation WHERE id = ?", Timestamp.class, invitationId);
    }

    // A deadlock or a lost wake-up must fail the test, not hang the build: the test runs in its own thread and is
    // abandoned after a minute – a normal run takes a few seconds (moved here from web item 3, 2026-12-03)
    @Timeout(value = 60, unit = TimeUnit.SECONDS, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)   // each call commits on its own, like real requests
    @DisplayName("two people accept the same link at the same moment → exactly one joins, the other gets 'not found'")
    void acceptInvitation_twoPeopleSameLinkSameMoment_exactlyOneJoins() throws Exception {
        UUID latecomer = UUID.fromString("5c7e9a1b-3d5f-4c7e-9a1b-3d5f7a9c1e3d");
        List<UUID> circleIds = new ArrayList<>(List.of(circleId));   // @BeforeEach committed its circle too
        try (ExecutorService threads = Executors.newFixedThreadPool(2)) {
            for (int round = 1; round <= RACE_ROUNDS; round++) {
                // given – a fresh circle with one open invitation
                UUID raceCircleId = circleService.createCircle(OWNER_ID, PAYLOAD).getId();
                circleIds.add(raceCircleId);
                String token = invitationService.createInvitation(raceCircleId, OWNER_ID).token().value();
                CountDownLatch startTogether = new CountDownLatch(1);
                Future<Boolean> first = threads.submit(() -> joins(startTogether, token, STRANGER_ID));
                Future<Boolean> second = threads.submit(() -> joins(startTogether, token, latecomer));

                // when
                startTogether.countDown();
                int winners = (first.get() ? 1 : 0) + (second.get() ? 1 : 0);   // get() rethrows any other error

                // then
                Integer newMembers = jdbcTemplate.queryForObject(
                        "SELECT count(*) FROM circle_member WHERE circle_id = ? AND role = 'member'",
                        Integer.class, raceCircleId);
                assertThat(winners).as("people who joined in round %d", round).isOne();
                assertThat(newMembers).as("new members in round %d", round).isOne();
            }
        } finally {
            // this test commits – clean up, so the other tests start from an empty database
            circleIds.forEach(id -> jdbcTemplate.update("DELETE FROM circle WHERE id = ?", id));
            jdbcTemplate.update("DELETE FROM app_user WHERE id IN (?, ?, ?, ?)",
                    OWNER_ID, MEMBER_ID, STRANGER_ID, latecomer);
        }
    }

    private boolean joins(CountDownLatch startTogether, String token, UUID userId) throws InterruptedException {
        startTogether.await();
        try {
            invitationService.acceptInvitation(token, null, userId);
            return true;
        } catch (InvitationNotFoundException _) {
            return false;   // the other one was faster – a correct outcome
        }
    }
}
