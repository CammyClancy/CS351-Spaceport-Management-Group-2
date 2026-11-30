package communication.network;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import communication.protocol.CommandType;
import communication.protocol.ProtocolException;
import communication.protocol.Request;
import communication.protocol.Response;
import communication.protocol.Role;
import resources.DockingBay;
import resources.MaintenanceTeam;
import resources.ResourceCommandHandler;
import resources.ResourceService;
import resources.SpaceportEventLog;
import transport.TransportCommandHandler;
import transport.TransportRegistry;
import transport.TransportService;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

// Tests VIEW_ALL, which combines four view commands into one status report.
class SpaceportCommandHandlerTest {
    private final ClientInfo client = new ClientInfo(1, "dock_1", Role.OPERATOR, "test");

    @Test
    void viewAllShowsEverySection() throws ProtocolException {
        TransportRegistry registry = new TransportRegistry();
        SpaceportEventLog log = new SpaceportEventLog();
        ResourceService resources = new ResourceService(
                List.of(new DockingBay("BAY_01"), new DockingBay("BAY_02")),
                List.of(new MaintenanceTeam("TEAM_A")), registry, log, message -> {});
        NotificationService notifications = new NotificationService(new ClientRegistry());
        SpaceportCommandHandler handler = new SpaceportCommandHandler(
                new TransportCommandHandler(new TransportService(registry, log), notifications),
                new ResourceCommandHandler(resources, log));
        try {
            resources.addTransport("T001", 100, "2099-01-01T00:00");
            resources.addTransport("T002", 50, "2099-01-01T00:00");
            resources.allocateBay("T001", "BAY_01");

            Response response = handler.handle(new Request(CommandType.VIEW_ALL), client);

            assertTrue(response.isSuccess());
            assertEquals(List.of(
                    "TRANSPORTS",
                    "T001 DOCKED cargo=0/100",
                    "T002 WAITING cargo=0/50",
                    "CARGO",
                    "T001 cargo=0/100",
                    "T002 cargo=0/50",
                    "DOCKING BAYS",
                    "BAY_01 OCCUPIED (T001), BAY_02 AVAILABLE",
                    "MAINTENANCE TEAMS",
                    "TEAM_A AVAILABLE"), response.getLines());
        } finally {
            notifications.shutdown();
        }
    }

    // A fake handler where every view works except "failing" which returns an error.
    private static CommandHandler handlerFailingOn(CommandType failing) {
        return (request, client) -> request.getType() == failing
                ? Response.error("database on fire")
                : Response.ok(request.getType() + " ok", List.of(request.getType() + " line"));
    }

    // Before the fix, VIEW_ALL ignored a failed part and showed its error message
    // as if it were status data.
    @ParameterizedTest
    @CsvSource({
            "VIEW_TRANSPORTS, TRANSPORTS",
            "VIEW_CARGO, CARGO",
            "VIEW_BAYS, DOCKING BAYS",
            "VIEW_TEAMS, MAINTENANCE TEAMS"})
    void viewAllFailsAndNamesThePartThatFailed(CommandType failingPart, String section)
            throws ProtocolException {
        SpaceportCommandHandler handler = new SpaceportCommandHandler(
                handlerFailingOn(failingPart), handlerFailingOn(failingPart));

        Response response = handler.handle(new Request(CommandType.VIEW_ALL), client);

        assertFalse(response.isSuccess());
        assertEquals("Could not show all status: " + section + " failed: database on fire",
                response.getMessage());
        assertTrue(response.getLines().isEmpty(), "no half-finished status is shown");
    }
}