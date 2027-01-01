package io.github.projectlinden.core.post;

import io.github.projectlinden.core.PostgresTestConfiguration;
import io.github.projectlinden.core.circle.CircleMember;
import io.github.projectlinden.core.circle.CircleMemberRepository;
import io.github.projectlinden.core.circle.CircleRole;
import io.github.projectlinden.core.circle.CircleService;
import io.github.projectlinden.core.circle.NotAMemberException;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.transaction.TestTransaction;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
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
 * Posting a glimt against a real Postgres – the foreign keys and the CHECK constraints take part.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({PostgresTestConfiguration.class, CircleService.class, PostService.class})
class PostServiceIT {

    private static final UUID AUTHOR_ID = UUID.fromString("8b2d4f60-1a3c-4e5f-9b7d-2c4e6f8a0b1d");
    private static final UUID OTHER_MEMBER_ID = UUID.fromString("d4f6a8b0-2c1e-4a3b-8d5f-7e9a1b3c5d70");
    private static final UUID STRANGER_ID = UUID.fromString("a1b3c5d7-e9f0-4a2b-8c4d-6e8f0a2b4c6d");
    private static final UUID CIRCLE_ID = UUID.fromString("5f0c2b7e-3d4a-4c1b-9e8f-1a2b3c4d5e6f");
    private static final UUID POST_ID = UUID.fromString("7e3a9c51-2b4d-4f6e-8a1c-3d5e7f9b0a2c");
    private static final UUID OTHER_POST_ID = UUID.fromString("2c4e6a8b-0d1f-4a3c-9e5b-7d9f1b3c5e7a");
    private static final byte[] CIRCLE_PAYLOAD = {0, 70, 97, 109};
    private static final byte[] PAYLOAD = {0, 72, 101, 106};
    private static final byte[] OTHER_PAYLOAD = {0, 66, 97, 100};
    private static final int RACE_ROUNDS = 20;

    @Autowired
    private PostService postService;

    @Autowired
    private CircleService circleService;

    @Autowired
    private CircleMemberRepository circleMemberRepository;

    @Autowired
    private PostRepository postRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private EntityManager entityManager;

    /**
     * A circle owned by AUTHOR_ID, with OTHER_MEMBER_ID as a member. STRANGER_ID has a user row, but no membership.
     */
    @BeforeEach
    void circleWithTwoMembers() {
        circleService.createCircle(AUTHOR_ID, CIRCLE_ID, CIRCLE_PAYLOAD);
        jdbcTemplate.update("INSERT INTO app_user (id) VALUES (?), (?) ON CONFLICT DO NOTHING", OTHER_MEMBER_ID, STRANGER_ID);
        circleMemberRepository.save(new CircleMember(CIRCLE_ID, OTHER_MEMBER_ID, CircleRole.MEMBER));
        if (TestTransaction.isActive()) {   // the race test runs without one – each call commits on its own there
            entityManager.flush();
            entityManager.clear();
        }
    }

    @Test
    @DisplayName("post a glimt with the phone's id → stored under that id, the caller its author, the server's time; finished only when it has no photos to wait for")
    void createPost_newId_storesIt_withTheCallerAsAuthor_andTheServersTime() {
        // when
        CreatedPost withoutPhotos = postService.createPost(AUTHOR_ID, CIRCLE_ID, POST_ID, PAYLOAD, 0);
        CreatedPost withPhotos = postService.createPost(AUTHOR_ID, CIRCLE_ID, OTHER_POST_ID, PAYLOAD, 2);
        entityManager.flush();
        entityManager.clear();

        // then
        assertThat(withoutPhotos.created()).as("created by this call").isTrue();
        Post stored = postRepository.findById(POST_ID).orElseThrow();
        assertThat(stored.getCircleId()).as("its kreds").isEqualTo(CIRCLE_ID);
        assertThat(stored.getAuthorId()).as("its author").isEqualTo(AUTHOR_ID);
        assertThat(stored.getPayload()).as("the sealed package, byte for byte").isEqualTo(PAYLOAD);
        assertThat(stored.getCreatedAt()).as("set by the server, now")
                .isCloseTo(Instant.now(), within(1, ChronoUnit.MINUTES));
        assertThat(stored.isFinished()).as("no photos → finished at once").isTrue();

        assertThat(withPhotos.created()).isTrue();
        Post waiting = postRepository.findById(OTHER_POST_ID).orElseThrow();
        assertThat(waiting.getPhotoCount()).isEqualTo(2);
        assertThat(waiting.isFinished()).as("photos still to come → not finished, shown in no feed").isFalse();
    }

    // SEC-024: a lost answer and a second tap must never make a second glimt – or change the first
    @Test
    @DisplayName("the same id again, from the same person, still a member → the stored glimt, unchanged")
    void createPost_sameIdSamePerson_returnsTheStoredGlimt_unchanged() {
        // given
        postService.createPost(AUTHOR_ID, CIRCLE_ID, POST_ID, PAYLOAD, 0);
        entityManager.flush();
        entityManager.clear();

        // when – the retry carries a different payload, as a real one would (every seal is new)
        CreatedPost repeat = postService.createPost(AUTHOR_ID, CIRCLE_ID, POST_ID, OTHER_PAYLOAD, 0);
        entityManager.flush();
        entityManager.clear();

        // then
        assertThat(repeat.created()).as("created by the repeat").isFalse();
        assertThat(repeat.post().getId()).isEqualTo(POST_ID);
        assertThat(postRepository.findById(POST_ID).orElseThrow().getPayload()).as("the stored package").isEqualTo(PAYLOAD);
        assertThat(postRepository.count()).as("glimt").isEqualTo(1);
    }

    // SEC-024: someone else's id can never be used to overwrite a glimt or to learn that it exists
    @Test
    @DisplayName("the same id from another member → refused, and the glimt is untouched")
    void createPost_sameIdSomeoneElse_isRefused_andChangesNothing() {
        // given
        postService.createPost(AUTHOR_ID, CIRCLE_ID, POST_ID, PAYLOAD, 0);
        entityManager.flush();
        entityManager.clear();

        // when / then
        assertThatExceptionOfType(PostIdTakenException.class)
                .isThrownBy(() -> postService.createPost(OTHER_MEMBER_ID, CIRCLE_ID, POST_ID, OTHER_PAYLOAD, 0));
        entityManager.flush();
        entityManager.clear();
        Post stored = postRepository.findById(POST_ID).orElseThrow();
        assertThat(stored.getAuthorId()).as("the author").isEqualTo(AUTHOR_ID);
        assertThat(stored.getPayload()).as("the stored package").isEqualTo(PAYLOAD);
    }

    // Threat model 1: only members post – checked now, also for someone who was removed a moment ago
    @Test
    @DisplayName("a non-member, or a member who was removed → 'not a member', and nothing is stored")
    void createPost_byANonMember_orARemovedMember_isNotFound() {
        // given – the owner removes the other member
        circleService.removeMember(CIRCLE_ID, AUTHOR_ID, OTHER_MEMBER_ID);
        entityManager.flush();
        entityManager.clear();

        // when / then
        assertThatExceptionOfType(NotAMemberException.class)
                .as("never a member")
                .isThrownBy(() -> postService.createPost(STRANGER_ID, CIRCLE_ID, POST_ID, PAYLOAD, 0));
        assertThatExceptionOfType(NotAMemberException.class)
                .as("removed a moment ago")
                .isThrownBy(() -> postService.createPost(OTHER_MEMBER_ID, CIRCLE_ID, OTHER_POST_ID, PAYLOAD, 0));
        entityManager.flush();
        assertThat(postRepository.count()).as("glimt").isZero();
    }

    // SEC-024: two phones with the same id at the same moment – the primary key decides, and the one that loses gets
    // "taken", never a database error (a 500). A deadlock must fail the test, not hang the build.
    @Timeout(value = 60, unit = TimeUnit.SECONDS, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)   // each call commits on its own, like real requests
    @DisplayName("two members post with the same id at the same moment → exactly one glimt, the other is refused")
    void createPost_twoAtOnceWithTheSameId_exactlyOne_neverAnError() throws Exception {
        // given – @BeforeEach ran without a transaction too, so its circle is committed: cleaned up below
        try (ExecutorService threads = Executors.newFixedThreadPool(2)) {
            for (int round = 1; round <= RACE_ROUNDS; round++) {
                UUID postId = UUID.randomUUID();
                CountDownLatch startTogether = new CountDownLatch(1);
                Future<CreatedPost> author = threads.submit(() -> {
                    startTogether.await();
                    return postService.createPost(AUTHOR_ID, CIRCLE_ID, postId, PAYLOAD, 0);
                });
                Future<CreatedPost> other = threads.submit(() -> {
                    startTogether.await();
                    return postService.createPost(OTHER_MEMBER_ID, CIRCLE_ID, postId, OTHER_PAYLOAD, 0);
                });

                // when
                startTogether.countDown();

                // then
                assertThat(List.of(outcomeOf(author), outcomeOf(other))).as("round %d", round)
                        .containsExactlyInAnyOrder("created", "taken");
                Integer stored = jdbcTemplate.queryForObject(
                        "SELECT count(*) FROM post WHERE id = ?", Integer.class, postId);
                assertThat(stored).as("glimt after round %d", round).isEqualTo(1);
            }
        } finally {
            // this test commits – clean up, so the other tests start from an empty database (the posts go with it)
            jdbcTemplate.update("DELETE FROM circle WHERE id = ?", CIRCLE_ID);
            jdbcTemplate.update("DELETE FROM app_user WHERE id IN (?, ?, ?)", AUTHOR_ID, OTHER_MEMBER_ID, STRANGER_ID);
        }
    }

    /**
     * What one create call ended in – "created", "returned" (an own retry) or "taken". Any other error fails the test.
     */
    private static String outcomeOf(Future<CreatedPost> call) throws InterruptedException {
        try {
            return call.get().created() ? "created" : "returned";
        } catch (ExecutionException failure) {
            if (failure.getCause() instanceof PostIdTakenException) {
                return "taken";
            }
            throw new AssertionError("an error other than 'taken'", failure.getCause());
        }
    }
}
