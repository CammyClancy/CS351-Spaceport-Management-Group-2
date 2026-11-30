package communication.network;

import communication.protocol.CommandType;
import communication.protocol.ProtocolException;
import communication.protocol.Request;
import communication.protocol.Response;

import java.util.ArrayList;
import java.util.List;


public class SpaceportCommandHandler implements CommandHandler {
    private final CommandHandler transportHandler;
    private final CommandHandler resourceHandler;

    // Uses the CommandHandler interface so the tests can pass in fake handlers.
    public SpaceportCommandHandler(
            CommandHandler transportHandler,
            CommandHandler resourceHandler) {

        this.transportHandler = transportHandler;
        this.resourceHandler = resourceHandler;
    }

    @Override
    public Response handle(
            Request request,
            ClientInfo client)
            throws ProtocolException {

        CommandType type = request.getType();

        if (isTransportCommand(type)) {
            return transportHandler.handle(request, client);
        }

        if (isResourceCommand(type)) {
            return resourceHandler.handle(request, client);
        }

        if (type == CommandType.VIEW_ALL) {
            return viewAll(client);
        }

        return Response.error(
                "Unsupported command: " + type);
    }

    private boolean isTransportCommand(CommandType type) {
        return type == CommandType.LOAD_CARGO
                || type == CommandType.UNLOAD_CARGO
                || type == CommandType.TRANSFER_CARGO
                || type == CommandType.VIEW_CARGO
                || type == CommandType.VIEW_TRANSPORTS;
    }

    private boolean isResourceCommand(CommandType type) {
        return type == CommandType.ADD_TRANSPORT
                || type == CommandType.ALLOCATE_BAY
                || type == CommandType.EXCHANGE_BAYS
                || type == CommandType.ASSIGN_TEAM
                || type == CommandType.COMPLETE_MAINTENANCE
                || type == CommandType.CLOSE_BAY
                || type == CommandType.REOPEN_BAY
                || type == CommandType.VIEW_BAYS
                || type == CommandType.VIEW_TEAMS
                || type == CommandType.VIEW_LOG;
    }

    // VIEW_ALL runs the four view commands. If one of them fails, the whole
    // command fails and says which part failed.
    private Response viewAll(ClientInfo client)
            throws ProtocolException {

        List<String> lines = new ArrayList<>();

        String failure = addSection(lines, "TRANSPORTS",
                transportHandler, CommandType.VIEW_TRANSPORTS, client);
        if (failure == null) {
            failure = addSection(lines, "CARGO",
                    transportHandler, CommandType.VIEW_CARGO, client);
        }
        if (failure == null) {
            failure = addSection(lines, "DOCKING BAYS",
                    resourceHandler, CommandType.VIEW_BAYS, client);
        }
        if (failure == null) {
            failure = addSection(lines, "MAINTENANCE TEAMS",
                    resourceHandler, CommandType.VIEW_TEAMS, client);
        }

        if (failure != null) {
            return Response.error("Could not show all status: " + failure);
        }

        return Response.ok(
                "All spaceport status",
                lines);
    }

    // Adds one section to lines. Returns the error if it failed, or null if it worked.
    // VIEW_BAYS and VIEW_TEAMS send everything in the message instead of lines.
    private String addSection(List<String> lines, String title,
                              CommandHandler handler, CommandType type,
                              ClientInfo client) throws ProtocolException {

        Response part = handler.handle(new Request(type), client);

        if (!part.isSuccess()) {
            return title + " failed: " + part.getMessage();
        }

        lines.add(title);
        if (part.getLines().isEmpty()) {
            lines.add(part.getMessage());
        } else {
            lines.addAll(part.getLines());
        }
        return null;
    }
}