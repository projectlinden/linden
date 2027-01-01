package io.github.projectlinden.core.circle;

import io.github.projectlinden.core.PostgresTestConfiguration;
import io.github.projectlinden.core.post.PhotoSize;
import io.github.projectlinden.core.post.StorageKeys;
import io.github.projectlinden.core.user.AppUserRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.*;

/**
 * The circle rules against a real Postgres – the foreign keys and the CHECK constraints take part.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({PostgresTestConfiguration.class, CircleService.class})
class CircleServiceIT {

    private static final UUID CREATOR_ID = UUID.fromString("8b2d4f60-1a3c-4e5f-9b7d-2c4e6f8a0b1d");
    private static final UUID OTHER_USER_ID = UUID.fromString("d4f6a8b0-2c1e-4a3b-8d5f-7e9a1b3c5d70");
    private static final UUID THIRD_USER_ID = UUID.fromString("a1b3c5d7-e9f0-4a2b-8c4d-6e8f0a2b4c6d");
    private static final byte[] PAYLOAD = {0, 70, 97, 109};
    private static final byte[] OTHER_PAYLOAD = {0, 66, 97, 100};
    private static final UUID CIRCLE_ID = UUID.fromString("5f0c2b7e-3d4a-4c1b-9e8f-1a2b3c4d5e6f");
    private static final int RACE_ROUNDS = 20;

    @Autowired
    private CircleService circleService;

    @Autowired
    private CircleRepository circleRepository;

    @Autowired
    private CircleMemberRepository circleMemberRepository;

    @Autowired
    private AppUserRepository appUserRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private EntityManager entityManager;

    @Test
    @DisplayName("create a circle with the phone's id → the circle is stored under that id, its creator its only member, as owner")
    void createCircle_withANewId_storesTheCircleWithTheCreatorAsOwner() {
        // given
        appUserRepository.insertIfAbsent(CREATOR_ID);

        // when
        CreatedCircle created = circleService.createCircle(CREATOR_ID, CIRCLE_ID, PAYLOAD);
        entityManager.flush();
        entityManager.clear();

        // then
        assertThat(created.created()).as("created by this call").isTrue();
        assertThat(created.circle().getId()).as("the phone's id").isEqualTo(CIRCLE_ID);
        assertThat(circleRepository.findById(CIRCLE_ID)).as("the circle in the database").isPresent();

        CircleMember owner = circleMemberRepository.findById(new CircleMemberId(CIRCLE_ID, CREATOR_ID)).orElseThrow();
        assertThat(owner.getRole()).isEqualTo(CircleRole.OWNER);
        assertThat(circleMemberRepository.count()).as("memberships – only the creator's").isEqualTo(1);
    }

    // SEC-024: a lost answer and a second tap must never make a second circle – or change the first
    @Test
    @DisplayName("the same id again, from the same person, still a member → the stored circle, unchanged")
    void createCircle_sameIdSamePersonStillAMember_returnsTheStoredCircleUnchanged() {
        // given
        circleService.createCircle(CREATOR_ID, CIRCLE_ID, PAYLOAD);
        entityManager.flush();
        entityManager.clear();

        // when – the retry carries a different payload, as a real one would (every seal is new)
        CreatedCircle repeat = circleService.createCircle(CREATOR_ID, CIRCLE_ID, OTHER_PAYLOAD);
        entityManager.flush();
        entityManager.clear();

        // then
        assertThat(repeat.created()).as("created by the repeat").isFalse();
        assertThat(repeat.circle().getId()).isEqualTo(CIRCLE_ID);
        assertThat(circleRepository.findById(CIRCLE_ID).orElseThrow().getPayload()).as("the stored name").isEqualTo(PAYLOAD);
        assertThat(circleRepository.count()).as("circles").isEqualTo(1);
        assertThat(circleMemberRepository.count()).as("memberships").isEqualTo(1);
    }

    // SEC-024: someone else's id can never be used to overwrite a circle's name or to join it
    @Test
    @DisplayName("the same id from someone else → refused, and the circle is untouched")
    void createCircle_sameIdSomeoneElse_isRefusedAndChangesNothing() {
        // given
        circleService.createCircle(CREATOR_ID, CIRCLE_ID, PAYLOAD);
        entityManager.flush();
        entityManager.clear();

        // when / then
        assertThatExceptionOfType(CircleIdTakenException.class)
                .isThrownBy(() -> circleService.createCircle(OTHER_USER_ID, CIRCLE_ID, OTHER_PAYLOAD));
        entityManager.flush();
        entityManager.clear();
        assertThat(circleRepository.findById(CIRCLE_ID).orElseThrow().getPayload()).as("the stored name").isEqualTo(PAYLOAD);
        assertThat(circleMemberRepository.findById(new CircleMemberId(CIRCLE_ID, OTHER_USER_ID))).as("the stranger's membership").isEmpty();
        assertThat(circleMemberRepository.count()).as("memberships – only the creator's").isEqualTo(1);
    }

    // SEC-024: the retry path checks membership now, not who created the circle once
    @Test
    @DisplayName("the creator repeats the id after leaving → refused like anyone else")
    void createCircle_sameIdCreatorAfterLeaving_isRefused() {
        // given – a circle the creator has left; another member keeps it alive
        circleService.createCircle(CREATOR_ID, CIRCLE_ID, PAYLOAD);
        appUserRepository.insertIfAbsent(OTHER_USER_ID);
        circleMemberRepository.save(new CircleMember(CIRCLE_ID, OTHER_USER_ID, CircleRole.MEMBER));
        entityManager.flush();
        circleService.leaveCircle(CIRCLE_ID, CREATOR_ID);
        entityManager.flush();
        entityManager.clear();

        // when / then
        assertThatExceptionOfType(CircleIdTakenException.class)
                .isThrownBy(() -> circleService.createCircle(CREATOR_ID, CIRCLE_ID, OTHER_PAYLOAD));
    }

    @Test
    @DisplayName("a creator without an app_user row yet (never called /api/v1/me) → the circle is created, and the user row too")
    void createCircle_forACreatorWithoutAUserRow_createsTheUserRowToo() {
        // given – deliberately no insertIfAbsent: this user has never been seen by the app

        // when
        Circle created = circleService.createCircle(CREATOR_ID, UUID.randomUUID(), PAYLOAD).circle();
        entityManager.flush();
        entityManager.clear();

        // then
        assertThat(appUserRepository.findById(CREATOR_ID)).as("the creator's user row").isPresent();
        assertThat(circleMemberRepository.findById(new CircleMemberId(created.getId(), CREATOR_ID)))
                .as("the owner membership").isPresent();
    }

    @Test
    @DisplayName("list my circles → only the circles I am a member of (any role), oldest first")
    void findCirclesOf_returnsOnlyMyCircles_oldestFirst() {
        // given – created in the opposite order to the expected result
        Circle mineAndNewer = circleService.createCircle(CREATOR_ID, UUID.randomUUID(), PAYLOAD).circle();         // I own it
        Circle mineAndOlder = circleService.createCircle(OTHER_USER_ID, UUID.randomUUID(), PAYLOAD).circle();      // someone else owns it …
        circleMemberRepository.save(new CircleMember(mineAndOlder.getId(), CREATOR_ID, CircleRole.MEMBER)); // … I'm a member
        Circle notMine = circleService.createCircle(OTHER_USER_ID, UUID.randomUUID(), PAYLOAD).circle();           // I'm not in it
        entityManager.flush();
        setCreatedAt(mineAndNewer.getId(), "2026-11-02T10:00:00Z");
        setCreatedAt(mineAndOlder.getId(), "2026-11-01T10:00:00Z");
        setCreatedAt(notMine.getId(), "2026-10-31T10:00:00Z");   // the oldest of all – first in line if the filter fails
        entityManager.clear();

        // when
        List<Circle> mine = circleService.findCirclesOf(CREATOR_ID);

        // then
        assertThat(mine).extracting(Circle::getId).containsExactly(mineAndOlder.getId(), mineAndNewer.getId());
    }

    /**
     * now() is the same for every row in one transaction – tests that care about order set the time themselves.
     */
    private void setCreatedAt(UUID circleId, String isoTime) {
        jdbcTemplate.update("UPDATE circle SET created_at = ? WHERE id = ?", OffsetDateTime.parse(isoTime), circleId);
    }

    @Test
    @DisplayName("get a circle as a member → the circle")
    void getCircle_asMember_returnsTheCircle() {
        // given
        Circle created = circleService.createCircle(CREATOR_ID, UUID.randomUUID(), PAYLOAD).circle();
        entityManager.flush();
        entityManager.clear();

        // when
        Circle found = circleService.getCircle(created.getId(), CREATOR_ID);

        // then
        assertThat(found.getId()).isEqualTo(created.getId());
    }

    @Test
    @DisplayName("get a circle I am not in → NotAMemberException")
    void getCircle_asNonMember_throwsNotAMember() {
        // given – the circle exists, but belongs to someone else
        Circle othersCircle = circleService.createCircle(OTHER_USER_ID, UUID.randomUUID(), PAYLOAD).circle();
        entityManager.flush();
        entityManager.clear();

        // when + then
        assertThatExceptionOfType(NotAMemberException.class)
                .isThrownBy(() -> circleService.getCircle(othersCircle.getId(), CREATOR_ID));
    }

    @Test
    @DisplayName("get a circle that does not exist → the same NotAMemberException, so nobody learns which circles exist")
    void getCircle_thatDoesNotExist_throwsNotAMember() {
        // given
        UUID unknownCircleId = UUID.fromString("0f1e2d3c-4b5a-4968-8776-a5b4c3d2e1f0");

        // when + then
        assertThatExceptionOfType(NotAMemberException.class)
                .isThrownBy(() -> circleService.getCircle(unknownCircleId, CREATOR_ID));
    }

    @Test
    @DisplayName("a member leaves → only their membership is gone; the owner, the circle and the user row stay")
    void leaveCircle_asMember_removesOnlyMyMembership() {
        // given – CREATOR_ID owns the circle, OTHER_USER_ID is a member
        Circle circle = circleService.createCircle(CREATOR_ID, UUID.randomUUID(), PAYLOAD).circle();
        appUserRepository.insertIfAbsent(OTHER_USER_ID);
        circleMemberRepository.save(new CircleMember(circle.getId(), OTHER_USER_ID, CircleRole.MEMBER));
        entityManager.flush();
        entityManager.clear();

        // when
        circleService.leaveCircle(circle.getId(), OTHER_USER_ID);
        entityManager.flush();
        entityManager.clear();

        // then
        assertThat(circleMemberRepository.findById(new CircleMemberId(circle.getId(), OTHER_USER_ID)))
                .as("the leaver's membership").isEmpty();
        CircleMember owner = circleMemberRepository.findById(new CircleMemberId(circle.getId(), CREATOR_ID)).orElseThrow();
        assertThat(owner.getRole()).as("the owner stays owner").isEqualTo(CircleRole.OWNER);
        assertThat(circleRepository.findById(circle.getId())).as("the circle").isPresent();
        assertThat(appUserRepository.findById(OTHER_USER_ID)).as("the leaver's user row").isPresent();
    }

    @Test
    @DisplayName("leave a circle I am not in → NotAMemberException, nothing changes")
    void leaveCircle_asNonMember_throwsNotAMember() {
        // given – the circle exists, but OTHER_USER_ID is not in it
        Circle circle = circleService.createCircle(CREATOR_ID, UUID.randomUUID(), PAYLOAD).circle();
        entityManager.flush();
        entityManager.clear();

        // when + then
        assertThatExceptionOfType(NotAMemberException.class)
                .isThrownBy(() -> circleService.leaveCircle(circle.getId(), OTHER_USER_ID));
        assertThat(circleMemberRepository.count()).as("memberships – the owner's is untouched").isEqualTo(1);
    }

    @Test
    @DisplayName("the owner leaves while others remain → the longest-standing member becomes owner, the rest stay members")
    void leaveCircle_asOwnerWithOthers_longestStandingMemberBecomesOwner() {
        // given – added in the opposite order to their join times: THIRD_USER_ID is added last, but joined first
        Circle circle = circleService.createCircle(CREATOR_ID, UUID.randomUUID(), PAYLOAD).circle();
        appUserRepository.insertIfAbsent(OTHER_USER_ID);
        appUserRepository.insertIfAbsent(THIRD_USER_ID);
        circleMemberRepository.save(new CircleMember(circle.getId(), OTHER_USER_ID, CircleRole.MEMBER));
        circleMemberRepository.save(new CircleMember(circle.getId(), THIRD_USER_ID, CircleRole.MEMBER));
        entityManager.flush();
        setJoinedAt(circle.getId(), CREATOR_ID, "2026-10-01T10:00:00Z");
        setJoinedAt(circle.getId(), OTHER_USER_ID, "2026-11-02T10:00:00Z");
        setJoinedAt(circle.getId(), THIRD_USER_ID, "2026-11-01T10:00:00Z");   // the longest-standing after the owner
        entityManager.clear();

        // when
        circleService.leaveCircle(circle.getId(), CREATOR_ID);
        entityManager.flush();
        entityManager.clear();

        // then
        assertThat(circleMemberRepository.findById(new CircleMemberId(circle.getId(), CREATOR_ID)))
                .as("the old owner's membership").isEmpty();
        assertThat(roleOf(circle.getId(), THIRD_USER_ID)).as("the longest-standing member").isEqualTo(CircleRole.OWNER);
        assertThat(roleOf(circle.getId(), OTHER_USER_ID)).as("the newer member").isEqualTo(CircleRole.MEMBER);
    }

    /**
     * now() is the same for every row in one transaction – tests that care about order set the time themselves.
     */
    private void setJoinedAt(UUID circleId, UUID userId, String isoTime) {
        jdbcTemplate.update("UPDATE circle_member SET joined_at = ? WHERE circle_id = ? AND user_id = ?",
                OffsetDateTime.parse(isoTime), circleId, userId);
    }

    private CircleRole roleOf(UUID circleId, UUID userId) {
        return circleMemberRepository.findById(new CircleMemberId(circleId, userId)).orElseThrow().getRole();
    }

    @Test
    @DisplayName("the last member leaves → the circle is deleted; the user row stays")
    void leaveCircle_asLastMember_deletesTheCircle() {
        // given – the creator is the only member (and therefore the owner)
        Circle circle = circleService.createCircle(CREATOR_ID, UUID.randomUUID(), PAYLOAD).circle();
        entityManager.flush();
        entityManager.clear();

        // when
        circleService.leaveCircle(circle.getId(), CREATOR_ID);
        entityManager.flush();
        entityManager.clear();

        // then
        assertThat(circleRepository.findById(circle.getId())).as("the circle").isEmpty();
        assertThat(circleMemberRepository.count()).as("memberships").isZero();
        assertThat(appUserRepository.findById(CREATOR_ID)).as("the user row").isPresent();
    }

    // Threat model 6: the database deletes a circle's glimt with the circle – their photos in object storage must not
    // stay behind for ever, where nobody could ever reach (or remove) them again
    @Test
    @DisplayName("the last member leaves → every uploaded photo of the circle goes onto the files-to-delete list")
    void leaveCircle_asLastMember_putsEveryFileOfTheCircleOnTheDeleteList() {
        // given – one glimt with two photos: the first one complete, of the second only the preview has arrived
        Circle circle = circleService.createCircle(CREATOR_ID, UUID.randomUUID(), PAYLOAD).circle();
        UUID postId = UUID.randomUUID();
        jdbcTemplate.update("INSERT INTO post (id, circle_id, author_id, payload, photo_count) VALUES (?, ?, ?, ?, 2)",
                postId, circle.getId(), CREATOR_ID, PAYLOAD);
        jdbcTemplate.update("""
                INSERT INTO post_file (post_id, position, size, byte_count)
                VALUES (?, 1, 'preview', 100), (?, 1, 'full', 2000), (?, 2, 'preview', 100)
                """, postId, postId, postId);
        entityManager.flush();
        entityManager.clear();

        // when
        circleService.leaveCircle(circle.getId(), CREATOR_ID);
        entityManager.flush();
        entityManager.clear();

        // then
        assertThat(jdbcTemplate.queryForList("SELECT storage_key FROM file_to_delete", String.class))
                .as("the files to delete – exactly the ones that were uploaded")
                .containsExactlyInAnyOrder(
                        StorageKeys.photo(circle.getId(), postId, 1, PhotoSize.PREVIEW),
                        StorageKeys.photo(circle.getId(), postId, 1, PhotoSize.FULL),
                        StorageKeys.photo(circle.getId(), postId, 2, PhotoSize.PREVIEW));
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM post", Integer.class)).as("glimt").isZero();
    }

    // A deadlock or a lost wake-up must fail the test, not hang the build: the test runs in its own thread and is
    // abandoned after a minute – a normal run takes a few seconds (moved here from web item 3, 2026-12-03)
    @Timeout(value = 60, unit = TimeUnit.SECONDS, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)   // each call commits on its own, like real requests
    @DisplayName("the last two members leave at the same moment → the circle is deleted, never left empty")
    void leaveCircle_lastTwoMembersAtTheSameMoment_deleteTheCircle() throws Exception {
        List<UUID> circleIds = new ArrayList<>();
        jdbcTemplate.update("INSERT INTO app_user (id) VALUES (?) ON CONFLICT DO NOTHING", OTHER_USER_ID);
        try (ExecutorService threads = Executors.newFixedThreadPool(2)) {
            for (int round = 1; round <= RACE_ROUNDS; round++) {
                // given – a fresh circle with exactly two members
                Circle circle = circleService.createCircle(CREATOR_ID, UUID.randomUUID(), PAYLOAD).circle();
                circleIds.add(circle.getId());
                circleMemberRepository.save(new CircleMember(circle.getId(), OTHER_USER_ID, CircleRole.MEMBER));
                CountDownLatch startTogether = new CountDownLatch(1);
                Future<?> ownerLeaves = threads.submit(() -> {
                    startTogether.await();
                    circleService.leaveCircle(circle.getId(), CREATOR_ID);
                    return null;
                });
                Future<?> memberLeaves = threads.submit(() -> {
                    startTogether.await();
                    circleService.leaveCircle(circle.getId(), OTHER_USER_ID);
                    return null;
                });

                // when
                startTogether.countDown();
                ownerLeaves.get();    // rethrows an error from the thread – a failed leave fails the test
                memberLeaves.get();

                // then
                assertThat(circleRepository.existsById(circle.getId())).as("circle still there after round %d", round).isFalse();
            }
        } finally {
            // this test commits – clean up, so the other tests start from an empty database
            circleIds.forEach(id -> jdbcTemplate.update("DELETE FROM circle WHERE id = ?", id));
            jdbcTemplate.update("DELETE FROM app_user WHERE id IN (?, ?)", CREATOR_ID, OTHER_USER_ID);
        }
    }

    // SEC-024: two phones with the same id at the same moment – the unique key decides, and the one that loses gets
    // "taken", never a database error (a 500)
    @Timeout(value = 60, unit = TimeUnit.SECONDS, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)   // each call commits on its own, like real requests
    @DisplayName("two people create a circle with the same id at the same moment → exactly one circle, the other is refused")
    void createCircle_twoPeopleSameIdAtOnce_exactlyOneCircleNeverAnError() throws Exception {
        List<UUID> circleIds = new ArrayList<>();
        try (ExecutorService threads = Executors.newFixedThreadPool(2)) {
            for (int round = 1; round <= RACE_ROUNDS; round++) {
                // given – a fresh id for each round
                UUID circleId = UUID.randomUUID();
                circleIds.add(circleId);
                CountDownLatch startTogether = new CountDownLatch(1);
                Future<CreatedCircle> creator = threads.submit(() -> {
                    startTogether.await();
                    return circleService.createCircle(CREATOR_ID, circleId, PAYLOAD);
                });
                Future<CreatedCircle> other = threads.submit(() -> {
                    startTogether.await();
                    return circleService.createCircle(OTHER_USER_ID, circleId, OTHER_PAYLOAD);
                });

                // when
                startTogether.countDown();

                // then
                assertThat(List.of(outcomeOf(creator), outcomeOf(other))).as("round %d", round)
                        .containsExactlyInAnyOrder("created", "taken");
                Integer members = jdbcTemplate.queryForObject(
                        "SELECT count(*) FROM circle_member WHERE circle_id = ?", Integer.class, circleId);
                assertThat(members).as("members after round %d", round).isEqualTo(1);
            }
        } finally {
            // this test commits – clean up, so the other tests start from an empty database
            circleIds.forEach(id -> jdbcTemplate.update("DELETE FROM circle WHERE id = ?", id));
            jdbcTemplate.update("DELETE FROM app_user WHERE id IN (?, ?)", CREATOR_ID, OTHER_USER_ID);
        }
    }

    /**
     * What one create call ended in – "created", "returned" (an own retry) or "taken". Any other error fails the test.
     */
    private static String outcomeOf(Future<CreatedCircle> call) throws InterruptedException {
        try {
            return call.get().created() ? "created" : "returned";
        } catch (ExecutionException failure) {
            if (failure.getCause() instanceof CircleIdTakenException) {
                return "taken";
            }
            throw new AssertionError("an error other than 'taken'", failure.getCause());
        }
    }

    /**
     * A circle owned by CREATOR_ID, with OTHER_USER_ID and THIRD_USER_ID as members.
     */
    private Circle circleWithOwnerAndTwoMembers() {
        Circle circle = circleService.createCircle(CREATOR_ID, UUID.randomUUID(), PAYLOAD).circle();
        appUserRepository.insertIfAbsent(OTHER_USER_ID);
        appUserRepository.insertIfAbsent(THIRD_USER_ID);
        circleMemberRepository.save(new CircleMember(circle.getId(), OTHER_USER_ID, CircleRole.MEMBER));
        circleMemberRepository.save(new CircleMember(circle.getId(), THIRD_USER_ID, CircleRole.MEMBER));
        entityManager.flush();
        entityManager.clear();
        return circle;
    }

    @Test
    @DisplayName("the owner removes a member → only that membership is gone; owner, other member and circle stay")
    void removeMember_byOwner_removesOnlyThatMember() {
        // given
        Circle circle = circleWithOwnerAndTwoMembers();

        // when
        circleService.removeMember(circle.getId(), CREATOR_ID, OTHER_USER_ID);
        entityManager.flush();
        entityManager.clear();

        // then
        assertThat(circleMemberRepository.findById(new CircleMemberId(circle.getId(), OTHER_USER_ID)))
                .as("the removed member").isEmpty();
        assertThat(roleOf(circle.getId(), CREATOR_ID)).as("the owner").isEqualTo(CircleRole.OWNER);
        assertThat(roleOf(circle.getId(), THIRD_USER_ID)).as("the other member").isEqualTo(CircleRole.MEMBER);
        assertThat(appUserRepository.findById(OTHER_USER_ID)).as("the removed member's user row").isPresent();
    }

    @Test
    @DisplayName("a member who is not the owner tries to remove someone → NotCircleOwnerException, nothing changes")
    void removeMember_byMemberWhoIsNotOwner_throwsNotCircleOwner() {
        // given
        Circle circle = circleWithOwnerAndTwoMembers();

        // when + then
        assertThatExceptionOfType(NotCircleOwnerException.class)
                .isThrownBy(() -> circleService.removeMember(circle.getId(), OTHER_USER_ID, THIRD_USER_ID));
        assertThat(circleMemberRepository.count()).as("memberships").isEqualTo(3);
    }

    @Test
    @DisplayName("someone outside the circle tries to remove a member → NotAMemberException (strangers learn nothing)")
    void removeMember_byNonMember_throwsNotAMember() {
        // given – a circle CREATOR_ID owns alone; OTHER_USER_ID is a stranger to it
        Circle circle = circleService.createCircle(CREATOR_ID, UUID.randomUUID(), PAYLOAD).circle();
        appUserRepository.insertIfAbsent(OTHER_USER_ID);
        entityManager.flush();
        entityManager.clear();

        // when + then
        assertThatExceptionOfType(NotAMemberException.class)
                .isThrownBy(() -> circleService.removeMember(circle.getId(), OTHER_USER_ID, CREATOR_ID));
    }

    @Test
    @DisplayName("the owner names someone who is not in the circle → MemberNotFoundException")
    void removeMember_whoIsNotAMember_throwsMemberNotFound() {
        // given – OTHER_USER_ID exists as a user, but is not in this circle
        Circle circle = circleService.createCircle(CREATOR_ID, UUID.randomUUID(), PAYLOAD).circle();
        appUserRepository.insertIfAbsent(OTHER_USER_ID);
        entityManager.flush();
        entityManager.clear();

        // when + then
        assertThatExceptionOfType(MemberNotFoundException.class)
                .isThrownBy(() -> circleService.removeMember(circle.getId(), CREATOR_ID, OTHER_USER_ID));
    }

    @Test
    @DisplayName("the owner tries to remove themselves → CannotRemoveYourselfException (that is leaving, with its own rules)")
    void removeMember_ownerRemovesThemselves_throwsCannotRemoveYourself() {
        // given
        Circle circle = circleWithOwnerAndTwoMembers();

        // when + then
        assertThatExceptionOfType(CannotRemoveYourselfException.class)
                .isThrownBy(() -> circleService.removeMember(circle.getId(), CREATOR_ID, CREATOR_ID));
        assertThat(roleOf(circle.getId(), CREATOR_ID)).as("still the owner").isEqualTo(CircleRole.OWNER);
    }

    @Test
    @DisplayName("a member sets their profile → the sealed bytes are stored exactly as sent; a new membership has none")
    void setOwnProfile_asMember_storesTheSealedBytesUnchanged() {
        // given
        appUserRepository.insertIfAbsent(CREATOR_ID);
        appUserRepository.insertIfAbsent(OTHER_USER_ID);
        UUID circleId = circleService.createCircle(CREATOR_ID, UUID.randomUUID(), PAYLOAD).circle().getId();
        circleMemberRepository.save(new CircleMember(circleId, OTHER_USER_ID, CircleRole.MEMBER));
        assertThat(circleService.getMembership(circleId, OTHER_USER_ID).getProfile()).isNull();
        byte[] profile = {0, 69, 114, 105, 107};

        // when
        circleService.setOwnProfile(circleId, OTHER_USER_ID, profile);
        entityManager.flush();

        // then
        assertThat(storedProfile(circleId, OTHER_USER_ID)).isEqualTo(profile);
        assertThat(storedProfile(circleId, CREATOR_ID)).as("the owner's profile is untouched").isNull();
    }

    @ParameterizedTest(name = "{0} bytes")
    @ValueSource(ints = {1, CircleMember.MAX_PROFILE_BYTES})
    @DisplayName("a profile at the limits (1 and 4096 bytes) is accepted by Java and by the database")
    void setOwnProfile_atTheLimits_isStored(int size) {
        // given
        appUserRepository.insertIfAbsent(CREATOR_ID);
        UUID circleId = circleService.createCircle(CREATOR_ID, UUID.randomUUID(), PAYLOAD).circle().getId();

        // when
        circleService.setOwnProfile(circleId, CREATOR_ID, new byte[size]);
        entityManager.flush();

        // then
        assertThat(storedProfile(circleId, CREATOR_ID)).hasSize(size);
    }

    @ParameterizedTest(name = "{0} bytes")
    @ValueSource(ints = {0, CircleMember.MAX_PROFILE_BYTES + 1})
    @DisplayName("an empty or too large profile is refused – the message names the size, never the content")
    void setOwnProfile_emptyOrTooLarge_isRefused(int size) {
        // given
        appUserRepository.insertIfAbsent(CREATOR_ID);
        UUID circleId = circleService.createCircle(CREATOR_ID, UUID.randomUUID(), PAYLOAD).circle().getId();

        // when + then
        assertThatIllegalArgumentException()
                .isThrownBy(() -> circleService.setOwnProfile(circleId, CREATOR_ID, new byte[size]))
                .withMessage("A member profile must be 1 to 4096 bytes, was " + size);
    }

    @Test
    @DisplayName("a non-member, or a circle that does not exist → not a member; nothing is stored")
    void setOwnProfile_asNonMember_orForAMissingCircle_throwsNotAMember() {
        // given
        appUserRepository.insertIfAbsent(CREATOR_ID);
        UUID circleId = circleService.createCircle(CREATOR_ID, UUID.randomUUID(), PAYLOAD).circle().getId();

        // when + then
        assertThatExceptionOfType(NotAMemberException.class)
                .isThrownBy(() -> circleService.setOwnProfile(circleId, OTHER_USER_ID, new byte[]{0, 65}));
        assertThatExceptionOfType(NotAMemberException.class)
                .isThrownBy(() -> circleService.setOwnProfile(UUID.randomUUID(), CREATOR_ID, new byte[]{0, 65}));
    }

    private byte[] storedProfile(UUID circleId, UUID userId) {
        return jdbcTemplate.queryForObject(
                "SELECT profile FROM circle_member WHERE circle_id = ? AND user_id = ?",
                byte[].class, circleId, userId);
    }

    @Test
    @DisplayName("a member sees every member, oldest first – with role, join time and sealed profile (or none)")
    void findMembers_asMember_returnsEveryoneOldestFirst() {
        // given – join order (CREATOR, OTHER, THIRD) differs from id order (8b…, a1…, d4… = CREATOR, THIRD, OTHER),
        // so only ordering by join time gives the expected list
        Circle circle = circleService.createCircle(CREATOR_ID, UUID.randomUUID(), PAYLOAD).circle();
        appUserRepository.insertIfAbsent(OTHER_USER_ID);
        appUserRepository.insertIfAbsent(THIRD_USER_ID);
        circleMemberRepository.save(new CircleMember(circle.getId(), OTHER_USER_ID, CircleRole.MEMBER));
        circleMemberRepository.save(new CircleMember(circle.getId(), THIRD_USER_ID, CircleRole.MEMBER));
        circleService.setOwnProfile(circle.getId(), THIRD_USER_ID, new byte[]{0, 76, 97, 114, 115});
        entityManager.flush();
        setJoinedAt(circle.getId(), CREATOR_ID, "2026-10-01T10:00:00Z");
        setJoinedAt(circle.getId(), OTHER_USER_ID, "2026-11-01T10:00:00Z");
        setJoinedAt(circle.getId(), THIRD_USER_ID, "2026-11-02T10:00:00Z");
        entityManager.clear();   // forget the cached rows – the next read must see the database's join times

        // when – asked by a plain member, not the owner
        List<CircleMember> members = circleService.findMembers(circle.getId(), OTHER_USER_ID);

        // then
        assertThat(members).extracting(m -> m.getId().userId())
                .containsExactly(CREATOR_ID, OTHER_USER_ID, THIRD_USER_ID);
        assertThat(members).extracting(CircleMember::getRole)
                .containsExactly(CircleRole.OWNER, CircleRole.MEMBER, CircleRole.MEMBER);
        assertThat(members.get(0).getJoinedAt()).isEqualTo(java.time.Instant.parse("2026-10-01T10:00:00Z"));
        assertThat(members.get(1).getProfile()).isNull();
        assertThat(members.get(2).getProfile()).isEqualTo(new byte[]{0, 76, 97, 114, 115});
    }

    @Test
    @DisplayName("a non-member and a circle that does not exist get the same 'not a member'")
    void findMembers_asNonMember_orForAMissingCircle_throwsNotAMember() {
        // given
        Circle circle = circleService.createCircle(CREATOR_ID, UUID.randomUUID(), PAYLOAD).circle();

        // when + then
        assertThatExceptionOfType(NotAMemberException.class)
                .isThrownBy(() -> circleService.findMembers(circle.getId(), OTHER_USER_ID));
        assertThatExceptionOfType(NotAMemberException.class)
                .isThrownBy(() -> circleService.findMembers(UUID.randomUUID(), CREATOR_ID));
    }

    @Test
    @DisplayName("right after being removed, the list is closed to that person")
    void findMembers_rightAfterBeingRemoved_throwsNotAMember() {
        // given
        Circle circle = circleService.createCircle(CREATOR_ID, UUID.randomUUID(), PAYLOAD).circle();
        appUserRepository.insertIfAbsent(OTHER_USER_ID);
        circleMemberRepository.save(new CircleMember(circle.getId(), OTHER_USER_ID, CircleRole.MEMBER));
        circleService.removeMember(circle.getId(), CREATOR_ID, OTHER_USER_ID);
        entityManager.flush();

        // when + then
        assertThatExceptionOfType(NotAMemberException.class)
                .isThrownBy(() -> circleService.findMembers(circle.getId(), OTHER_USER_ID));
        assertThat(circleService.findMembers(circle.getId(), CREATOR_ID))
                .extracting(m -> m.getId().userId())
                .containsExactly(CREATOR_ID);
    }

}
