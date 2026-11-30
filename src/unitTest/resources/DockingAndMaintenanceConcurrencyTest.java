package resources;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;

import org.junit.jupiter.api.RepeatedTest;

import testsupport.Concurrently;
import transport.Transport;
import transport.TransportRegistry;
import transport.TransportState;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static testsupport.Concurrently.countSuccesses;
import static testsupport.Concurrently.resultOf;
import static testsupport.SpaceportInvariants.assertConsistent;

// Terminals competing for the same transport, team or bays at the same time.
// The races where two terminals allocate the same bay, two transports want the
// same team, and a bay is closed while it is allocated are already tested in
// ResourceServiceTest. Repeated because a race does not happen on every run.
class DockingAndMaintenanceConcurrencyTest {
    private final TransportRegistry registry = new TransportRegistry();
    private final SpaceportEventLog log = new SpaceportEventLog();
    private final List<DockingBay> bays = new ArrayList<>();
    private final List<MaintenanceTeam> teams = new ArrayList<>();
    private ResourceService service;

    // Creates BAY_01.., TEAM_A.. and T001.. (all WAITING).
    private void createSpaceport(int bayCount, int teamCount, int transportCount) {
        for (int i = 1; i <= bayCount; i++) {
            bays.add(new DockingBay("BAY_0" + i));
        }
        for (int i = 0; i < teamCount; i++) {
            teams.add(new MaintenanceTeam("TEAM_" + (char) ('A' + i)));
        }
        for (int i = 1; i <= transportCount; i++) {
            registry.add(new Transport("T00" + i, 100, "2099-01-01T00:00"));
        }
        service = new ResourceService(bays, teams, registry, log, message -> {});
    }

    private long logEntriesContaining(String word) {
        return log.getEntries().stream().filter(entry -> entry.contains(word)).count();
    }

    // two or more terminals attempting to allocate maintenance teams to the same transport.
    @RepeatedTest(20)
    void twoTeamsAssignedToTheSameTransportAtOnceLetExactlyOneWin() throws Exception {
        createSpaceport(1, 2, 1);
        service.allocateBay("T001", "BAY_01");

        List<String> results = Concurrently.run(List.of(
                () -> resultOf(() -> service.assignTeam("T001", "TEAM_A")),
                () -> resultOf(() -> service.assignTeam("T001", "TEAM_B"))));

        assertEquals(1, countSuccesses(results), results.toString());
        Transport transport = registry.get("T001");
        assertEquals(TransportState.SERVICING, transport.getState());
        // The team that won is BUSY; the other one is still AVAILABLE.
        for (MaintenanceTeam team : teams) {
            boolean won = team.getId().equals(transport.getTeamId());
            assertEquals(won ? TeamState.BUSY : TeamState.AVAILABLE, team.getState(), team.getId());
        }
        assertEquals(1, logEntriesContaining("Assigned"));
        assertConsistent(registry, bays, teams);
    }

    // Tries TEAM_A, TEAM_B, ... in turn until one is free; returns the result.
    private String assignAnyFreeTeam(String transportId) {
        String result = "REJECTED: no team was free";
        for (MaintenanceTeam team : teams) {
            result = resultOf(() -> service.assignTeam(transportId, team.getId()));
            if (!result.startsWith("REJECTED")) {
                break;
            }
        }
        return result;
    }

    // a maintenance team cannot be allocated to multiple transports.
    // ResourceServiceTest.sameTeamRace has two transports and one team; this test
    // has more threads and teams, so a team being given out twice is far more likely.
    @RepeatedTest(50)
    void sixTransportsCompetingForThreeTeamsGetAtMostOneEach() throws Exception {
        createSpaceport(6, 3, 6);
        for (int i = 1; i <= 6; i++) {
            service.allocateBay("T00" + i, "BAY_0" + i);
        }

        List<Callable<String>> terminals = new ArrayList<>();
        for (int i = 1; i <= 6; i++) {
            String transportId = "T00" + i;
            terminals.add(() -> assignAnyFreeTeam(transportId));
        }
        List<String> results = Concurrently.run(terminals);

        // Three teams, so exactly three transports get one and every team is BUSY.
        assertEquals(3, countSuccesses(results), results.toString());
        for (MaintenanceTeam team : teams) {
            assertEquals(TeamState.BUSY, team.getState(), team.getId());
        }
        assertEquals(3, logEntriesContaining("Assigned"));
        assertConsistent(registry, bays, teams);
    }

    // Exchanges the bays of two transports "times" times; returns how many worked.
    private int exchangeRepeatedly(String first, String second, int times) {
        int exchanged = 0;
        for (int i = 0; i < times; i++) {
            if (!resultOf(() -> service.exchangeBays(first, second)).startsWith("REJECTED")) {
                exchanged++;
            }
        }
        return exchanged;
    }

    // multiple docking bay exchanges taking place at the same time.
    @RepeatedTest(5)
    void manyExchangesAtOnceKeepBaysAndTransportsConsistent() throws Exception {
        createSpaceport(7, 1, 7);
        for (int i = 1; i <= 7; i++) {
            service.allocateBay("T00" + i, "BAY_0" + i);
        }
        // T007 is SERVICING, so it is not allowed to move.
        service.assignTeam("T007", "TEAM_A");
        long entriesBefore = log.getEntries().size();

        // Six terminals swap overlapping pairs (T001-T002, T002-T003, ... T006-T001),
        // so most exchanges share a transport with another terminal's exchange.
        // A seventh terminal keeps trying to move T007.
        List<Callable<Integer>> terminals = new ArrayList<>();
        for (int i = 1; i <= 6; i++) {
            String first = "T00" + i;
            String second = "T00" + (i % 6 + 1);
            terminals.add(() -> exchangeRepeatedly(first, second, 200));
        }
        terminals.add(() -> exchangeRepeatedly("T001", "T007", 200));
        List<Integer> exchanged = Concurrently.run(terminals);

        // Every exchange between DOCKED transports works; every one with T007 is refused.
        assertEquals(List.of(200, 200, 200, 200, 200, 200, 0), exchanged);
        assertEquals("BAY_07", registry.get("T007").getBayId(), "a SERVICING transport never moves");
        assertEquals(entriesBefore + 1200, log.getEntries().size(),
                "one log entry per exchange that worked, none for refused ones");
        assertConsistent(registry, bays, teams);
    }

    @RepeatedTest(20)
    void completingMaintenanceTwiceAtOnceSucceedsOnce() throws Exception {
        createSpaceport(1, 1, 1);
        service.allocateBay("T001", "BAY_01");
        service.assignTeam("T001", "TEAM_A");

        List<String> results = Concurrently.run(List.of(
                () -> resultOf(() -> service.completeMaintenance("T001")),
                () -> resultOf(() -> service.completeMaintenance("T001"))));

        assertEquals(1, countSuccesses(results), results.toString());
        assertEquals(TransportState.READY, registry.get("T001").getState());
        assertEquals(TeamState.AVAILABLE, teams.getFirst().getState());
        assertEquals(1, logEntriesContaining("Completed"));
        assertConsistent(registry, bays, teams);
    }

    @RepeatedTest(20)
    void addingTheSameTransportIdAtOnceSucceedsOnce() throws Exception {
        createSpaceport(0, 0, 0);

        List<Callable<String>> admins = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            int capacity = 10 + i;
            admins.add(() -> resultOf(() -> service.addTransport("T100", capacity, "2099-01-01T00:00")));
        }
        List<String> results = Concurrently.run(admins);

        assertEquals(1, countSuccesses(results), results.toString());
        assertEquals(1, registry.getAll().size());
        int winner = results.indexOf("Added transport T100");
        assertEquals(10 + winner, registry.get("T100").getCapacity());
        assertEquals(1, logEntriesContaining("Added"));
    }
}