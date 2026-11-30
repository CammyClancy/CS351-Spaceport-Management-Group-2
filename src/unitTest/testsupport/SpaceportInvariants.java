package testsupport;

import java.util.List;

import resources.BayState;
import resources.DockingBay;
import resources.MaintenanceTeam;
import resources.TeamState;
import transport.Transport;
import transport.TransportRegistry;
import transport.TransportState;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

// Checks the system constraints from the spec, for use at the end of a
// concurrent test:
// - cargo is between 0 and the transport's capacity;
// - a transport has a bay only when DOCKED, SERVICING or READY, and a team only
//   when SERVICING;
// - a bay holds at most one transport, and a team serves at most one transport;
// - transports, bays and teams all record the same assignments.
public final class SpaceportInvariants {

    private SpaceportInvariants() {
    }

    public static void assertConsistent(TransportRegistry registry, List<DockingBay> bays,
                                        List<MaintenanceTeam> teams) {
        for (Transport transport : registry.getAll()) {
            checkTransport(transport, bays, teams);
        }
        for (DockingBay bay : bays) {
            checkBay(bay, registry);
        }
        for (MaintenanceTeam team : teams) {
            checkTeam(team, registry);
        }
    }

    private static void checkTransport(Transport transport, List<DockingBay> bays,
                                       List<MaintenanceTeam> teams) {
        String id = transport.getId();
        TransportState state = transport.getState();

        int cargo = transport.getCargoQuantity();
        assertTrue(cargo >= 0 && cargo <= transport.getCapacity(),
                id + " has " + cargo + " cargo but capacity " + transport.getCapacity());

        boolean shouldHaveBay = state == TransportState.DOCKED
                || state == TransportState.SERVICING
                || state == TransportState.READY;
        assertEquals(shouldHaveBay, transport.getBayId() != null,
                id + " is " + state + " with bay " + transport.getBayId());
        assertEquals(state == TransportState.SERVICING, transport.getTeamId() != null,
                id + " is " + state + " with team " + transport.getTeamId());

        if (transport.getBayId() != null) {
            DockingBay bay = findBay(bays, transport.getBayId());
            assertNotNull(bay, id + " is in a bay that does not exist");
            assertEquals(id, bay.getTransportId(), bay.getId() + " does not record " + id);
        }
        if (transport.getTeamId() != null) {
            MaintenanceTeam team = findTeam(teams, transport.getTeamId());
            assertNotNull(team, id + " has a team that does not exist");
            assertEquals(id, team.getTransportId(), team.getId() + " does not record " + id);
        }
    }

    private static void checkBay(DockingBay bay, TransportRegistry registry) {
        List<Transport> inBay = registry.getAll().stream()
                .filter(transport -> bay.getId().equals(transport.getBayId()))
                .toList();
        assertTrue(inBay.size() <= 1, bay.getId() + " holds " + inBay.size() + " transports");

        if (inBay.isEmpty()) {
            assertNull(bay.getTransportId(), bay.getId() + " records a transport that is not there");
            assertTrue(bay.getState() != BayState.OCCUPIED, bay.getId() + " is OCCUPIED but empty");
        } else {
            assertEquals(BayState.OCCUPIED, bay.getState(), bay.getId());
            assertEquals(inBay.getFirst().getId(), bay.getTransportId(), bay.getId());
        }
    }

    private static void checkTeam(MaintenanceTeam team, TransportRegistry registry) {
        List<Transport> served = registry.getAll().stream()
                .filter(transport -> team.getId().equals(transport.getTeamId()))
                .toList();
        assertTrue(served.size() <= 1, team.getId() + " serves " + served.size() + " transports");

        if (served.isEmpty()) {
            assertNull(team.getTransportId(), team.getId() + " records a transport it is not serving");
            assertEquals(TeamState.AVAILABLE, team.getState(), team.getId());
        } else {
            assertEquals(TeamState.BUSY, team.getState(), team.getId());
            assertEquals(served.getFirst().getId(), team.getTransportId(), team.getId());
        }
    }

    private static DockingBay findBay(List<DockingBay> bays, String id) {
        for (DockingBay bay : bays) {
            if (bay.getId().equals(id)) {
                return bay;
            }
        }
        return null;
    }

    private static MaintenanceTeam findTeam(List<MaintenanceTeam> teams, String id) {
        for (MaintenanceTeam team : teams) {
            if (team.getId().equals(id)) {
                return team;
            }
        }
        return null;
    }
}