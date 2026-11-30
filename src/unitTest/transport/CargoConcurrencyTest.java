package transport;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;

import resources.SpaceportEventLog;
import testsupport.Concurrently;
import transport.collaborator.EventLogger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

// Many terminals changing cargo at the same time (two or more terminals
// attempting to modify the cargo quantity of the same transport at the same time).
// Cargo must stay between 0 and capacity, transfers must not lose or duplicate
// cargo and every successful operation is logged exactly once.
// The tests are repeated because a race does not happen on every run.
class CargoConcurrencyTest {
    private final TransportRegistry registry = new TransportRegistry();
    private final SpaceportEventLog log = new SpaceportEventLog();
    private final TransportService service = new TransportService(registry, log);

    private Transport dockedTransport(String id, int capacity, int cargo) {
        Transport transport = new Transport(id, capacity, "2099-01-01T00:00");
        transport.transitionTo(TransportState.DOCKED);
        transport.addCargo(cargo);
        registry.add(transport);
        return transport;
    }

    private long logEntriesContaining(String word) {
        return log.getEntries().stream().filter(entry -> entry.contains(word)).count();
    }

    private static int sum(List<Integer> numbers) {
        int total = 0;
        for (int number : numbers) {
            total += number;
        }
        return total;
    }

    // Loads "amount" units again and again until the transport is full.
    // Returns how many loads worked.
    private int loadUntilFull(String id, int amount) {
        int loads = 0;
        try {
            while (true) {
                service.loadCargo(id, amount);
                loads++;
            }
        } catch (IllegalArgumentException full) {
            return loads;
        }
    }

    // Unloads "amount" units again and again until there is not enough left.
    private int unloadUntilEmpty(String id, int amount) {
        int unloads = 0;
        try {
            while (true) {
                service.unloadCargo(id, amount);
                unloads++;
            }
        } catch (IllegalArgumentException empty) {
            return unloads;
        }
    }

    // Moves 1 unit at a time from one transport to another until the source is empty.
    private int transferUntilEmpty(String from, String to) {
        int transfers = 0;
        try {
            while (true) {
                service.transferCargo(from, to, 1);
                transfers++;
            }
        } catch (IllegalArgumentException empty) {
            return transfers;
        }
    }

    @RepeatedTest(5)
    void loadsRacingForTheLastSpaceNeverExceedCapacity() throws Exception {
        Transport transport = dockedTransport("T001", 1000, 0);

        // 12 terminals load 3 units at a time into the same transport until it is full.
        List<Callable<Integer>> terminals = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            terminals.add(() -> loadUntilFull("T001", 3));
        }
        int loads = sum(Concurrently.run(terminals));

        // 333 loads of 3 units fit into 1000; a 334th would go over the capacity.
        assertEquals(333, loads);
        assertEquals(999, transport.getCargoQuantity());
        assertEquals(333, logEntriesContaining("Loaded"));
    }

    @RepeatedTest(5)
    void unloadsRacingForTheLastUnitsNeverGoBelowZero() throws Exception {
        Transport transport = dockedTransport("T001", 1000, 1000);

        List<Callable<Integer>> terminals = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            terminals.add(() -> unloadUntilEmpty("T001", 3));
        }
        int unloads = sum(Concurrently.run(terminals));

        // 333 unloads of 3 leave 1 unit, which is not enough for another unload.
        assertEquals(333, unloads);
        assertEquals(1, transport.getCargoQuantity());
        assertEquals(333, logEntriesContaining("Unloaded"));
    }

    @RepeatedTest(5)
    void transfersOutOfTheSameTransportNeverLoseOrDuplicateCargo() throws Exception {
        Transport source = dockedTransport("T000", 100, 50);
        List<Transport> destinations = new ArrayList<>();
        for (int i = 1; i <= 10; i++) {
            destinations.add(dockedTransport("T10" + i, 100, 0));
        }

        // Ten terminals each move cargo from T000 into their own transport.
        List<Callable<Integer>> terminals = new ArrayList<>();
        for (Transport destination : destinations) {
            terminals.add(() -> transferUntilEmpty("T000", destination.getId()));
        }
        List<Integer> moved = Concurrently.run(terminals);

        // All 50 units left T000, and each destination holds exactly what its terminal moved.
        assertEquals(0, source.getCargoQuantity());
        assertEquals(50, sum(moved));
        for (int i = 0; i < destinations.size(); i++) {
            assertEquals(moved.get(i), destinations.get(i).getCargoQuantity());
        }
        assertEquals(50, logEntriesContaining("Transferred"));
    }

    // independent operations should progress without unnecessary blocking.
    // Each transport has its own lock, so an operation paused inside T001's lock
    // must not hold up an operation on T002.
    @Test
    void anOperationOnOneTransportDoesNotWaitForAnotherTransport() throws Exception {
        dockedTransport("T001", 100, 0);
        dockedTransport("T002", 100, 0);

        // An event logger that pauses when it logs a T001 operation. The service
        // logs while it still holds the transport's lock, so T001 stays locked.
        CountDownLatch insideT001 = new CountDownLatch(1);
        CountDownLatch releaseT001 = new CountDownLatch(1);
        EventLogger pausingLogger = message -> {
            if (message.contains("T001")) {
                insideT001.countDown();
                try {
                    releaseT001.await(10, TimeUnit.SECONDS);
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                }
            }
        };
        TransportService pausingService = new TransportService(registry, pausingLogger);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<String> loadT001 = pool.submit(() -> pausingService.loadCargo("T001", 10));
            assertTrue(insideT001.await(5, TimeUnit.SECONDS), "T001's load started");

            // T001 is still locked, but a load on T002 finishes straight away.
            Future<String> loadT002 = pool.submit(() -> pausingService.loadCargo("T002", 10));
            assertEquals("Loaded 10 units into T002", loadT002.get(5, TimeUnit.SECONDS));
            assertFalse(loadT001.isDone(), "T001's load is still paused");

            releaseT001.countDown();
            assertEquals("Loaded 10 units into T001", loadT001.get(5, TimeUnit.SECONDS));
        } finally {
            releaseT001.countDown();
            pool.shutdownNow();
        }
    }
}