package resources;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicBoolean;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import testsupport.Concurrently;
import transport.Transport;
import transport.TransportRegistry;
import transport.TransportService;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static testsupport.SpaceportInvariants.assertConsistent;

// Saving while terminals are still transferring cargo, which is what happens
// when shutdown is not clean. Every save must show one moment in time: the same
// total cargo, and an event log that matches the saved cargo.
// This test failed before ResourceService.save locked every transport as well.
class SaveConsistencyTest {
    private static final int SAVES = 15;

    @TempDir
    Path folder;

    private final TransportRegistry registry = new TransportRegistry();
    private final SpaceportEventLog log = new SpaceportEventLog();
    private final SpaceportData data = new SpaceportData(registry,
            List.of(new DockingBay("BAY_01"), new DockingBay("BAY_02"),
                    new DockingBay("BAY_03"), new DockingBay("BAY_04")),
            List.of(new MaintenanceTeam("TEAM_A")), log);
    private final ResourceService service = new ResourceService(data.getBays(), data.getTeams(),
            registry, log, message -> {});
    private final TransportService cargo = new TransportService(registry, log);
    private final AtomicBoolean saving = new AtomicBoolean(true);

    private Path saveFile(int number) {
        return folder.resolve("save-" + number + ".ser");
    }

    private int saveRepeatedly() throws IOException {
        for (int i = 0; i < SAVES; i++) {
            service.save(saveFile(i), data);
        }
        saving.set(false);
        return SAVES;
    }

    // Random transfers between the four transports until saving has finished.
    // Limited to 3000 so the event log, which is saved too, stays small.
    private int transferRandomly(int seed) {
        Random random = new Random(seed);
        int transfers = 0;
        while (saving.get() && transfers < 3000) {
            String from = "T00" + (1 + random.nextInt(4));
            String to = "T00" + (1 + random.nextInt(4));
            try {
                cargo.transferCargo(from, to, 1 + random.nextInt(20));
                transfers++;
            } catch (IllegalArgumentException rejected) {
                // Same transport twice, or not enough cargo: nothing changed.
            }
        }
        return transfers;
    }

    @Test
    void savesTakenDuringTransfersAreConsistent() throws Exception {
        // Four docked transports with 100 units each: 400 in total.
        for (int i = 1; i <= 4; i++) {
            service.addTransport("T00" + i, 1000, "2099-01-01T00:00");
            service.allocateBay("T00" + i, "BAY_0" + i);
            cargo.loadCargo("T00" + i, 100);
        }

        // One thread saves 15 times while six terminals keep transferring cargo.
        List<Callable<Integer>> tasks = new ArrayList<>();
        tasks.add(this::saveRepeatedly);
        for (int seed = 1; seed <= 6; seed++) {
            int terminal = seed;
            tasks.add(() -> transferRandomly(terminal));
        }
        Concurrently.run(tasks);

        for (int i = 0; i < SAVES; i++) {
            SpaceportData saved = SpaceportData.load(saveFile(i));

            int total = 0;
            for (Transport transport : saved.getRegistry().getAll()) {
                total += transport.getCargoQuantity();
            }
            assertEquals(400, total, "save " + i + " lost or duplicated cargo");
            assertConsistent(saved.getRegistry(), saved.getBays(), saved.getTeams());

            // Working out each transport's cargo from the saved log must give the saved cargo.
            Map<String, Integer> cargoFromLog = cargoFromLog(saved.getEventLog());
            for (Transport transport : saved.getRegistry().getAll()) {
                assertEquals(cargoFromLog.get(transport.getId()), transport.getCargoQuantity(),
                        "save " + i + ": the log and the cargo disagree for " + transport.getId());
            }
        }
    }

    // Replays the log entries "Added transport T001", "Loaded 100 units into T001"
    // and "Transferred 5 units from T001 to T002". Allocations do not change cargo.
    private static Map<String, Integer> cargoFromLog(SpaceportEventLog log) {
        Map<String, Integer> cargo = new HashMap<>();
        for (String entry : log.getEntries()) {
            String[] words = entry.split(" ", 2)[1].split(" ");
            switch (words[0]) {
                case "Added" -> cargo.put(words[2], 0);
                case "Loaded" -> cargo.merge(words[4], Integer.parseInt(words[1]), Integer::sum);
                case "Transferred" -> {
                    int amount = Integer.parseInt(words[1]);
                    cargo.merge(words[4], -amount, Integer::sum);
                    cargo.merge(words[6], amount, Integer::sum);
                }
                default -> {
                }
            }
        }
        return cargo;
    }
}
