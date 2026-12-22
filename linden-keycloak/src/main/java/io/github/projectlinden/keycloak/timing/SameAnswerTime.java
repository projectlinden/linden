package io.github.projectlinden.keycloak.timing;

import java.time.Duration;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Runs work and answers after a fixed time – never sooner, and never later because the work is slow.
 */
public final class SameAnswerTime {

    public enum Outcome {
        DONE,
        FAILED,
        /**
         * The floor was reached first; the work goes on without us waiting.
         */
        STILL_RUNNING
    }

    private final Duration floor;
    private final ExecutorService executor;

    public SameAnswerTime(Duration floor, ExecutorService executor) {
        if (floor.isZero() || floor.isNegative()) {
            throw new IllegalArgumentException("The floor must be longer than zero");
        }
        this.floor = floor;
        this.executor = executor;
    }

    public Outcome run(Runnable work) {
        long deadline = System.nanoTime() + floor.toNanos();
        Outcome outcome;
        try {
            Future<?> running = executor.submit(work);
            outcome = waitUntilDoneOrDeadline(running, deadline);
        } catch (RejectedExecutionException executorStopped) {
            outcome = Outcome.FAILED;
        }
        sleepUntil(deadline);
        return outcome;
    }

    private static Outcome waitUntilDoneOrDeadline(Future<?> running, long deadline) {
        try {
            running.get(nanosLeft(deadline), TimeUnit.NANOSECONDS);
            return Outcome.DONE;
        } catch (ExecutionException workFailed) {
            return Outcome.FAILED;
        } catch (TimeoutException tooSlow) {
            return Outcome.STILL_RUNNING;
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            return Outcome.STILL_RUNNING;
        }
    }

    private static void sleepUntil(long deadline) {
        long left = nanosLeft(deadline);
        if (left == 0 || Thread.currentThread().isInterrupted()) {
            return;
        }
        try {
            TimeUnit.NANOSECONDS.sleep(left);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    }

    private static long nanosLeft(long deadline) {
        return Math.max(0, deadline - System.nanoTime());
    }
}
