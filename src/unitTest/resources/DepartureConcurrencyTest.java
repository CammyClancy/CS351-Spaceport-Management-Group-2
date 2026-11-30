package resources;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;

import testsupport.Concurrently;
import transport.Transport;
import transport.TransportRegistry;
import transport.TransportService;
import transport.TransportState;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static testsupport.Concurrently.resultOf;
import static testsupport.SpaceportInvariants.assertConsistent;

// The departure check runs at the same moment as a transfer or a bay exchange.
// Either one may go first, but the result must be one of the two complete outcomes,
// never a mix of both.
// (A departure during a load is tested in ResourceServiceTest.loadDuringDeparture.)
class DepartureConcurrencyTest {
    private static final LocalDateTime DUE = LocalDateTime.parse("2026-11-10T14:00");

    private final TransportRegistry registry = new TransportRegistry();
    private final SpaceportEventLog log = new SpaceportEventLog();
    private final List<DockingBay> bays = new ArrayList<>(
            List.of(new DockingBay("BAY_01"), new DockingBay("BAY_02")));
    private final List<MaintenanceTeam> teams = new ArrayList<>(
            List.of(new MaintenanceTeam("TEAM_A")));
    private ResourceService service;
    private TransportService cargo;

    // T001 is READY in BAY_01 and due to leave. T002 is DOCKED in BAY_02.
    @BeforeEach
    void createSpaceport() {
        registry.add(new Transport("T001", 1000, DUE.toString()));
        registry.add(new Transport("T002", 1000, DUE.toString()));
        service = new ResourceService(bays, teams, registry, log, message -> {});
        cargo = new TransportService(registry, log);

        service.allocateBay("T001", "BAY_01");
        service.allocateBay("T002", "BAY_02");
        cargo.loadCargo("T001", 50);
        service.assignTeam("T001", "TEAM_A");
        service.completeMaintenance("T001");
    }

    private String checkDepartures() {
        service.checkDepartures(DUE);
        return "checked";
    }

    private long logEntriesContaining(String word) {
        return log.getEntries().stream().filter(entry -> entry.contains(word)).count();
    }

    @RepeatedTest(25)
    void departureDuringATransferNeverLosesOrDuplicatesCargo() throws Exception {
        List<String> results = Concurrently.run(List.of(
                () -> resultOf(() -> cargo.transferCargo("T001", "T002", 10)),
                this::checkDepartures));
        String transfer = results.getFirst();

        assertEquals(TransportState.DEPARTED, registry.get("T001").getState());
        int total = registry.get("T001").getCargoQuantity() + registry.get("T002").getCargoQuantity();
        assertEquals(50, total, "cargo is never lost or duplicated");
        if (transfer.startsWith("Transferred")) {
            // The transfer went first.
            assertEquals(10, registry.get("T002").getCargoQuantity());
        } else {
            // T001 had already departed, so the whole transfer was refused.
            assertEquals("REJECTED: Cannot transfer: one or both transports not in a valid state",
                    transfer);
            assertEquals(0, registry.get("T002").getCargoQuantity());
        }
        assertEquals(1, logEntriesContaining("Departed"));
        assertConsistent(registry, bays, teams);
    }

    @RepeatedTest(25)
    void departureDuringABayExchangeReleasesTheBayTheTransportReallyHeld() throws Exception {
        List<String> results = Concurrently.run(List.of(
                () -> resultOf(() -> service.exchangeBays("T001", "T002")),
                this::checkDepartures));
        String exchange = results.getFirst();

        assertEquals(TransportState.DEPARTED, registry.get("T001").getState());
        if (exchange.startsWith("Exchanged")) {
            // T001 moved to BAY_02 and left from there, so BAY_02 is free.
            assertEquals("BAY_01", registry.get("T002").getBayId());
            assertEquals(BayState.AVAILABLE, bays.get(1).getState());
        } else {
            // T001 left from BAY_01 before the exchange, so T002 stayed in BAY_02.
            assertEquals("BAY_02", registry.get("T002").getBayId());
            assertEquals(BayState.AVAILABLE, bays.getFirst().getState());
        }
        assertEquals(1, logEntriesContaining("Departed"));
        assertConsistent(registry, bays, teams);
    }
}