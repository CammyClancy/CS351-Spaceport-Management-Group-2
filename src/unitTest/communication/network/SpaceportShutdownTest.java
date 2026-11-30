package communication.network;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

// Tests SpaceportShutdown which the server's shutdown hook runs: stop the
// terminals and the departure monitor, then save. It must save even when the
// shutdown is not clean, and it must never hang.
class SpaceportShutdownTest {
    private static final Duration WAIT = Duration.ofSeconds(2);

    private final ByteArrayOutputStream out = new ByteArrayOutputStream();
    private final ByteArrayOutputStream err = new ByteArrayOutputStream();
    private final AtomicInteger saves = new AtomicInteger();

    // Stands in for the departure monitor: it runs until it is interrupted.
    private final Thread departureThread = new Thread(() -> {
        try {
            Thread.sleep(60_000);
        } catch (InterruptedException exception) {
            // Stops, like DepartureMonitor does.
        }
    });

    @BeforeEach
    void startDepartureThread() {
        departureThread.start();
    }

    @AfterEach
    void stopDepartureThread() throws InterruptedException {
        departureThread.interrupt();
        departureThread.join(2000);
    }

    // clientsStopInTime is what server.stop() would return.
    private SpaceportShutdown shutdown(boolean clientsStopInTime, SpaceportShutdown.SaveAction save) {
        return new SpaceportShutdown(() -> clientsStopInTime, departureThread, save, WAIT, WAIT,
                new PrintStream(out, true), new PrintStream(err, true));
    }

    @Test
    void aCleanShutdownSaves() {
        SpaceportShutdown.Result result = shutdown(true, saves::incrementAndGet).shutDown();

        assertEquals(SpaceportShutdown.Result.SAVED, result);
        assertEquals(1, saves.get());
        assertFalse(departureThread.isAlive(), "the departure monitor was stopped");
        assertTrue(out.toString().contains("Spaceport data saved"));
    }

    // The old shutdown hook skipped the save in this case, losing every change
    // made since the server started.
    @Test
    void stillSavesWhenClientThreadsDoNotStopInTime() {
        SpaceportShutdown.Result result = shutdown(false, saves::incrementAndGet).shutDown();

        assertEquals(SpaceportShutdown.Result.SAVED_AFTER_UNCLEAN_STOP, result);
        assertEquals(1, saves.get());
        assertTrue(err.toString().contains("client threads still running"));
    }

    // A save that never finishes, e.g. waiting for a lock held by a stuck thread.
    @Test
    void aStuckSaveDoesNotHangShutdown() {
        CountDownLatch neverReleased = new CountDownLatch(1);
        SpaceportShutdown.SaveAction stuckSave = () -> {
            try {
                neverReleased.await();
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
            }
        };

        try {
            // Fails if shutDown() takes longer than 5 seconds.
            SpaceportShutdown.Result result = assertTimeoutPreemptively(Duration.ofSeconds(5),
                    () -> shutdown(true, stuckSave).shutDown());

            assertEquals(SpaceportShutdown.Result.SAVE_TIMED_OUT, result);
            assertTrue(err.toString().contains("Saving did not finish within " + WAIT.toMillis() + " ms"));
        } finally {
            neverReleased.countDown();
        }
    }

    @Test
    void aFailedSaveIsReported() {
        SpaceportShutdown.Result result = shutdown(true, () -> {
            throw new IOException("disk full");
        }).shutDown();

        assertEquals(SpaceportShutdown.Result.SAVE_FAILED, result);
        assertTrue(err.toString().contains("Could not save spaceport data: disk full"));
    }
}