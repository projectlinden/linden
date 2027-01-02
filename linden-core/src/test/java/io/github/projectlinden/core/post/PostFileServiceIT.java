package io.github.projectlinden.core.post;

import io.github.projectlinden.core.PostgresTestConfiguration;
import io.github.projectlinden.core.circle.CircleMember;
import io.github.projectlinden.core.circle.CircleMemberRepository;
import io.github.projectlinden.core.circle.CircleRole;
import io.github.projectlinden.core.circle.CircleService;
import io.github.projectlinden.core.storage.FileStorage;
import io.github.projectlinden.core.storage.FileStorageUnavailableException;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.transaction.TestTransaction;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.*;

/**
 * Uploading photo files against a real Postgres – the storage is a map in memory, so the database's part (who may,
 * which slot, when finished) is what is tested here. GarageStorageIT checks the real storage.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({PostgresTestConfiguration.class, CircleService.class, PostService.class, PostFileService.class,
        PostFileServiceIT.StorageInMemory.class})
class PostFileServiceIT {

    private static final UUID AUTHOR_ID = UUID.fromString("8b2d4f60-1a3c-4e5f-9b7d-2c4e6f8a0b1d");
    private static final UUID OTHER_MEMBER_ID = UUID.fromString("d4f6a8b0-2c1e-4a3b-8d5f-7e9a1b3c5d70");
    private static final UUID STRANGER_ID = UUID.fromString("a1b3c5d7-e9f0-4a2b-8c4d-6e8f0a2b4c6d");
    private static final UUID CIRCLE_ID = UUID.fromString("5f0c2b7e-3d4a-4c1b-9e8f-1a2b3c4d5e6f");
    private static final UUID POST_ID = UUID.fromString("7e3a9c51-2b4d-4f6e-8a1c-3d5e7f9b0a2c");
    private static final byte[] CIRCLE_PAYLOAD = {0, 70, 97, 109};
    private static final byte[] PAYLOAD = {0, 72, 101, 106};
    private static final byte[] SEALED_FILE = {0, 1, 2, 3, 4, 5};
    private static final byte[] OTHER_SEALED_FILE = {0, 9, 9, 9};
    private static final int RACE_ROUNDS = 20;

    @Autowired
    private PostFileService postFileService;

    @Autowired
    private PostService postService;

    @Autowired
    private CircleService circleService;

    @Autowired
    private CircleMemberRepository circleMemberRepository;

    @Autowired
    private PostRepository postRepository;

    @Autowired
    private InMemoryFileStorage storage;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private EntityManager entityManager;

    /**
     * A circle owned by AUTHOR_ID with OTHER_MEMBER_ID as a member, and AUTHOR_ID's glimt with 2 photos – 4 files
     * to come. STRANGER_ID has a user row, but no membership.
     */
    @BeforeEach
    void glimtWaitingForTwoPhotos() {
        storage.clear();
        circleService.createCircle(AUTHOR_ID, CIRCLE_ID, CIRCLE_PAYLOAD);
        jdbcTemplate.update("INSERT INTO app_user (id) VALUES (?), (?) ON CONFLICT DO NOTHING", OTHER_MEMBER_ID, STRANGER_ID);
        circleMemberRepository.save(new CircleMember(CIRCLE_ID, OTHER_MEMBER_ID, CircleRole.MEMBER));
        postService.createPost(AUTHOR_ID, CIRCLE_ID, POST_ID, PAYLOAD, 2);
        if (TestTransaction.isActive()) {   // the race test runs without one – each call commits on its own there
            entityManager.flush();
            entityManager.clear();
        }
    }

    @Test
    @DisplayName("a non-member, or a member who was removed → 'not found', and nothing is stored")
    void uploadFile_byANonMember_orARemovedMember_isNotFound() {
        // given – OTHER_MEMBER_ID's own glimt, then the owner removes them
        UUID ownPostId = UUID.fromString("2c4e6a8b-0d1f-4a3c-9e5b-7d9f1b3c5e7a");
        postService.createPost(OTHER_MEMBER_ID, CIRCLE_ID, ownPostId, PAYLOAD, 1);
        circleService.removeMember(CIRCLE_ID, AUTHOR_ID, OTHER_MEMBER_ID);
        entityManager.flush();
        entityManager.clear();

        // when / then
        assertThatExceptionOfType(PostNotFoundException.class)
                .as("never a member")
                .isThrownBy(() -> postFileService.uploadFile(STRANGER_ID, POST_ID, 1, PhotoSize.PREVIEW, SEALED_FILE));
        assertThatExceptionOfType(PostNotFoundException.class)
                .as("removed a moment ago – even for their own glimt")
                .isThrownBy(() -> postFileService.uploadFile(OTHER_MEMBER_ID, ownPostId, 1, PhotoSize.PREVIEW, SEALED_FILE));
        assertThat(filesStoredFor(POST_ID) + filesStoredFor(ownPostId)).as("file rows").isZero();
        assertThat(storage.keys()).as("files in storage").isEmpty();
    }

    // Threat model 2: only the author uploads – a member slipping a photo into someone else's glimt would go unnoticed
    @Test
    @DisplayName("a member who isn't the author → 'not found', the same as a glimt that doesn't exist")
    void uploadFile_byAMemberWhoIsNotTheAuthor_isNotFound() {
        // when / then
        assertThatExceptionOfType(PostNotFoundException.class)
                .isThrownBy(() -> postFileService.uploadFile(OTHER_MEMBER_ID, POST_ID, 1, PhotoSize.PREVIEW, SEALED_FILE));
        assertThatExceptionOfType(PostNotFoundException.class)
                .as("control: a glimt that doesn't exist looks exactly the same")
                .isThrownBy(() -> postFileService.uploadFile(AUTHOR_ID, UUID.randomUUID(), 1, PhotoSize.PREVIEW, SEALED_FILE));
        assertThat(filesStoredFor(POST_ID)).as("file rows").isZero();
        assertThat(storage.keys()).as("files in storage").isEmpty();
    }

    // Threat model 2: a file is stored once – never overwritten, not even by its author
    @Test
    @DisplayName("the same slot twice → refused, and the first file stays as it was")
    void uploadFile_sameSlotTwice_isRefused_andKeepsTheFirst() {
        // given
        postFileService.uploadFile(AUTHOR_ID, POST_ID, 1, PhotoSize.PREVIEW, SEALED_FILE);

        // when / then
        assertThatExceptionOfType(FileSlotTakenException.class)
                .isThrownBy(() -> postFileService.uploadFile(AUTHOR_ID, POST_ID, 1, PhotoSize.PREVIEW, OTHER_SEALED_FILE));
        assertThat(storage.read(previewKey(1))).as("the stored file").isEqualTo(SEALED_FILE);
        assertThat(filesStoredFor(POST_ID)).as("file rows").isEqualTo(1);
    }

    // Threat model 2: a glimt with 2 photos has exactly 4 slots
    @Test
    @DisplayName("a position beyond the glimt's photo count → refused, and nothing is stored")
    void uploadFile_positionBeyondTheDeclaredPhotoCount_isRefused() {
        // when / then
        assertThatIllegalArgumentException()
                .isThrownBy(() -> postFileService.uploadFile(AUTHOR_ID, POST_ID, 3, PhotoSize.PREVIEW, SEALED_FILE));
        assertThat(filesStoredFor(POST_ID)).as("file rows").isZero();
        assertThat(storage.keys()).as("files in storage").isEmpty();
    }

    // Threat model 6: a half-uploaded glimt must never show up in Stuen
    @Test
    @DisplayName("the glimt is finished with its last file – not one file earlier")
    void uploadFile_theLastFile_finishesTheGlimt_andNotOneBefore() {
        // when – 4 files, the last one last
        List<FileUpload> uploads = List.of(
                postFileService.uploadFile(AUTHOR_ID, POST_ID, 1, PhotoSize.PREVIEW, SEALED_FILE),
                postFileService.uploadFile(AUTHOR_ID, POST_ID, 1, PhotoSize.FULL, SEALED_FILE),
                postFileService.uploadFile(AUTHOR_ID, POST_ID, 2, PhotoSize.PREVIEW, SEALED_FILE),
                postFileService.uploadFile(AUTHOR_ID, POST_ID, 2, PhotoSize.FULL, SEALED_FILE));
        entityManager.flush();
        entityManager.clear();

        // then
        assertThat(uploads).extracting(FileUpload::glimtFinished).containsExactly(false, false, false, true);
        assertThat(postRepository.findById(POST_ID).orElseThrow().isFinished()).as("finished").isTrue();
        assertThat(storage.keys()).as("the addresses, built from ids").containsExactlyInAnyOrder(
                previewKey(1), StorageKeys.photo(CIRCLE_ID, POST_ID, 1, PhotoSize.FULL),
                previewKey(2), StorageKeys.photo(CIRCLE_ID, POST_ID, 2, PhotoSize.FULL));
    }

    // The failure that matters: after a failed upload the phone says "Try again" – that must work
    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)   // each call commits or rolls back on its own, like requests
    @DisplayName("storage fails → nothing is kept, and the same slot can be uploaded again")
    void uploadFile_whenStorageFails_storesNothing_andTheSlotStaysFree() {
        try {
            // given
            storage.failNextPut();

            // when
            assertThatExceptionOfType(FileStorageUnavailableException.class)
                    .isThrownBy(() -> postFileService.uploadFile(AUTHOR_ID, POST_ID, 1, PhotoSize.PREVIEW, SEALED_FILE));

            // then
            assertThat(filesStoredFor(POST_ID)).as("file rows after the failure").isZero();
            assertThatNoException().as("Try again")
                    .isThrownBy(() -> postFileService.uploadFile(AUTHOR_ID, POST_ID, 1, PhotoSize.PREVIEW, SEALED_FILE));
            assertThat(storage.read(previewKey(1))).as("the file, stored by the second try").isEqualTo(SEALED_FILE);
        } finally {
            deleteCommittedData();
        }
    }

    // Reading: a finished glimt's photos are for everyone in its kreds – not only its author
    @Test
    @DisplayName("another member reads a photo of a finished glimt → the stored bytes")
    void readFile_byAnotherMemberOfTheKreds_returnsTheStoredBytes() {
        // given
        uploadAllFourFiles();

        // when
        byte[] read = postFileService.readFile(OTHER_MEMBER_ID, POST_ID, 2, PhotoSize.FULL);

        // then
        assertThat(read).isEqualTo(SEALED_FILE);
    }

    @Test
    @DisplayName("a non-member, or a member who was removed → 'not found', like a file that doesn't exist")
    void readFile_byANonMember_orARemovedMember_isNotFound() {
        // given
        uploadAllFourFiles();
        circleService.removeMember(CIRCLE_ID, AUTHOR_ID, OTHER_MEMBER_ID);
        entityManager.flush();
        entityManager.clear();

        // when / then
        assertThatExceptionOfType(PostNotFoundException.class)
                .as("never a member")
                .isThrownBy(() -> postFileService.readFile(STRANGER_ID, POST_ID, 1, PhotoSize.PREVIEW));
        assertThatExceptionOfType(PostNotFoundException.class)
                .as("removed a moment ago")
                .isThrownBy(() -> postFileService.readFile(OTHER_MEMBER_ID, POST_ID, 1, PhotoSize.PREVIEW));
        assertThatNoException().as("control: the author still reads it")
                .isThrownBy(() -> postFileService.readFile(AUTHOR_ID, POST_ID, 1, PhotoSize.PREVIEW));
    }

    // Threat model 6: a half-uploaded glimt stays invisible – also through its files
    @Test
    @DisplayName("a file of a glimt that isn't finished → 'not found', for everyone")
    void readFile_ofAGlimtThatIsNotFinished_isNotFound() {
        // given – 3 of 4 files
        postFileService.uploadFile(AUTHOR_ID, POST_ID, 1, PhotoSize.PREVIEW, SEALED_FILE);
        postFileService.uploadFile(AUTHOR_ID, POST_ID, 1, PhotoSize.FULL, SEALED_FILE);
        postFileService.uploadFile(AUTHOR_ID, POST_ID, 2, PhotoSize.PREVIEW, SEALED_FILE);

        // when / then
        assertThatExceptionOfType(PostNotFoundException.class)
                .isThrownBy(() -> postFileService.readFile(OTHER_MEMBER_ID, POST_ID, 1, PhotoSize.PREVIEW));
        assertThatExceptionOfType(PostNotFoundException.class)
                .as("not even its author – the phone shows what it just sealed from its own memory")
                .isThrownBy(() -> postFileService.readFile(AUTHOR_ID, POST_ID, 1, PhotoSize.PREVIEW));
    }

    // Threat model 2: a double tap or a retry racing the first upload – one file, the other "taken", never a 500
    @Timeout(value = 60, unit = TimeUnit.SECONDS, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)   // each call commits on its own, like real requests
    @DisplayName("two uploads of the same slot at the same moment → exactly one file, the other is refused")
    void uploadFile_twoAtOnceForTheSameSlot_exactlyOneWins_neverAnError() throws Exception {
        try (ExecutorService threads = Executors.newFixedThreadPool(2)) {
            for (int round = 1; round <= RACE_ROUNDS; round++) {
                // given – a fresh glimt each round, committed
                UUID postId = UUID.randomUUID();
                postService.createPost(AUTHOR_ID, CIRCLE_ID, postId, PAYLOAD, 1);
                CountDownLatch startTogether = new CountDownLatch(1);
                Future<FileUpload> first = threads.submit(() -> {
                    startTogether.await();
                    return postFileService.uploadFile(AUTHOR_ID, postId, 1, PhotoSize.PREVIEW, SEALED_FILE);
                });
                Future<FileUpload> second = threads.submit(() -> {
                    startTogether.await();
                    return postFileService.uploadFile(AUTHOR_ID, postId, 1, PhotoSize.PREVIEW, OTHER_SEALED_FILE);
                });

                // when
                startTogether.countDown();

                // then
                assertThat(List.of(outcomeOf(first), outcomeOf(second))).as("round %d", round)
                        .containsExactlyInAnyOrder("stored", "taken");
                assertThat(filesStoredFor(postId)).as("file rows after round %d", round).isEqualTo(1);
            }
        } finally {
            deleteCommittedData();
        }
    }

    private static String outcomeOf(Future<FileUpload> call) throws InterruptedException {
        try {
            call.get();
            return "stored";
        } catch (ExecutionException failure) {
            if (failure.getCause() instanceof FileSlotTakenException) {
                return "taken";
            }
            throw new AssertionError("an error other than 'taken'", failure.getCause());
        }
    }

    /**
     * The tests without a transaction commit – clean up, so the others start from an empty database (the circle takes
     * its glimt and their file rows with it).
     */
    private void deleteCommittedData() {
        jdbcTemplate.update("DELETE FROM circle WHERE id = ?", CIRCLE_ID);
        jdbcTemplate.update("DELETE FROM app_user WHERE id IN (?, ?, ?)", AUTHOR_ID, OTHER_MEMBER_ID, STRANGER_ID);
    }

    private void uploadAllFourFiles() {
        for (int position = 1; position <= 2; position++) {
            postFileService.uploadFile(AUTHOR_ID, POST_ID, position, PhotoSize.PREVIEW, SEALED_FILE);
            postFileService.uploadFile(AUTHOR_ID, POST_ID, position, PhotoSize.FULL, SEALED_FILE);
        }
        entityManager.flush();
        entityManager.clear();
    }

    private int filesStoredFor(UUID postId) {
        if (TestTransaction.isActive()) {
            entityManager.flush();
        }
        Integer count = jdbcTemplate.queryForObject("SELECT count(*) FROM post_file WHERE post_id = ?", Integer.class, postId);
        return count == null ? 0 : count;
    }

    private static String previewKey(int position) {
        return StorageKeys.photo(CIRCLE_ID, POST_ID, position, PhotoSize.PREVIEW);
    }

    /**
     * Object storage as a map – it can be told to fail the next put, like an unreachable Garage.
     */
    static class InMemoryFileStorage implements FileStorage {

        private final Map<String, byte[]> files = new ConcurrentHashMap<>();
        private volatile boolean failNextPut;

        @Override
        public void put(String key, byte[] content) {
            if (failNextPut) {
                failNextPut = false;
                throw new FileStorageUnavailableException("Garage couldn't store a file (test)", new RuntimeException());
            }
            files.put(key, content.clone());
        }

        @Override
        public byte[] read(String key) {
            return files.get(key).clone();
        }

        void failNextPut() {
            failNextPut = true;
        }

        Set<String> keys() {
            return files.keySet();
        }

        void clear() {
            files.clear();
            failNextPut = false;
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class StorageInMemory {

        @Bean
        InMemoryFileStorage inMemoryFileStorage() {
            return new InMemoryFileStorage();
        }
    }
}
