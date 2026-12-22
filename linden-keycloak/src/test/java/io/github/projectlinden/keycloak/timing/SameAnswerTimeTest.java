package io.github.projectlinden.keycloak.timing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class SameAnswerTimeTest {

    private static final Duration FLOOR = Duration.ofMillis(300);

    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();
    private final SameAnswerTime sameAnswerTime = new SameAnswerTime(FLOOR, executor);

    @AfterEach
    void stopExecutor() {
        executor.shutdownNow();
    }

    @Test
    void run_quickWork_stillAnswersNoSoonerThanTheFloor() {
        long started = System.nanoTime();

        SameAnswerTime.Outcome outcome = sameAnswerTime.run(() -> {});

        assertThat(outcome).isEqualTo(SameAnswerTime.Outcome.DONE);
        assertThat(millisSince(started)).isGreaterThanOrEqualTo(FLOOR.toMillis());
    }

    @Test
    void run_slowWork_doesNotMakeTheAnswerSlower() {
        // A slow mail server must not make a real address answer later than an unknown one.
        long started = System.nanoTime();

        SameAnswerTime.Outcome outcome = sameAnswerTime.run(() -> sleep(Duration.ofSeconds(3)));

        assertThat(outcome).isEqualTo(SameAnswerTime.Outcome.STILL_RUNNING);
        assertThat(millisSince(started)).isLessThan(FLOOR.toMillis() + 700);
    }

    @Test
    void run_slowWork_keepsRunningAfterTheAnswer() throws InterruptedException {
        CountDownLatch finished = new CountDownLatch(1);

        sameAnswerTime.run(() -> {
            sleep(FLOOR.multipliedBy(2));
            finished.countDown();
        });

        assertThat(finished.await(5, TimeUnit.SECONDS)).isTrue();
    }

    @Test
    void run_failingWork_isReportedAndNeverThrown() {
        long started = System.nanoTime();

        SameAnswerTime.Outcome outcome = sameAnswerTime.run(() -> {
            throw new IllegalStateException("fake smtp failure for fake-person-000@example.org");
        });

        assertThat(outcome).isEqualTo(SameAnswerTime.Outcome.FAILED);
        assertThat(millisSince(started)).isGreaterThanOrEqualTo(FLOOR.toMillis());
    }

    @Test
    void run_whenTheExecutorIsShutDown_isFailedAndStillTakesTheFloor() {
        executor.shutdownNow();
        long started = System.nanoTime();

        SameAnswerTime.Outcome outcome = sameAnswerTime.run(() -> {});

        assertThat(outcome).isEqualTo(SameAnswerTime.Outcome.FAILED);
        assertThat(millisSince(started)).isGreaterThanOrEqualTo(FLOOR.toMillis());
    }

    @Test
    void run_actuallyRunsTheWork() {
        AtomicBoolean ran = new AtomicBoolean();

        sameAnswerTime.run(() -> ran.set(true));

        assertThat(ran).isTrue();
    }

    @Test
    void run_whenInterrupted_keepsTheInterruptFlag() {
        Thread.currentThread().interrupt();
        try {
            sameAnswerTime.run(() -> sleep(Duration.ofSeconds(3)));

            assertThat(Thread.currentThread().isInterrupted()).isTrue();
        } finally {
            Thread.interrupted(); // clear it, so the next test starts clean
        }
    }

    @Test
    void constructor_refusesAFloorOfZeroOrLess() {
        assertThatThrownBy(() -> new SameAnswerTime(Duration.ZERO, executor))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new SameAnswerTime(Duration.ofMillis(-1), executor))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private static long millisSince(long startedNanos) {
        return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedNanos);
    }

    private static void sleep(Duration duration) {
        try {
            Thread.sleep(duration);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
