package communication.network;

import communication.protocol.Protocol;
import resources.DepartureMonitor;
import resources.DockingBay;
import resources.MaintenanceTeam;
import resources.ResourceCommandHandler;
import resources.ResourceService;
import resources.SpaceportData;
import resources.SpaceportEventLog;

import transport.TransportCommandHandler;
import transport.TransportRegistry;
import transport.TransportService;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;


public class PortWanderServer {
    public static final int DEFAULT_MAX_CLIENTS = 20;

    private final int port;
    private final CommandHandler commandHandler;
    private final ExecutorService clientPool;
    private final ClientRegistry registry = new ClientRegistry();
    private final NotificationService notifications = new NotificationService(registry);

    private ServerSocket serverSocket;
    private Thread acceptThread;
    private volatile boolean running;
    private int nextClientId = 1;

    public PortWanderServer(int port, int maxClients, CommandHandler commandHandler) {
        this.port = port;
        this.commandHandler = commandHandler;
        this.clientPool = Executors.newFixedThreadPool(maxClients);
    }

    public void start() throws IOException {
        serverSocket = new ServerSocket(port);
        running = true;

        acceptThread = new Thread(this::acceptConnections, "accept-connections");
        acceptThread.start();
    }

    private void acceptConnections() {
        while (running) {
            try {
                Socket socket = serverSocket.accept();
                ClientHandler handler = new ClientHandler(nextClientId++, socket, commandHandler, registry);

                registry.add(handler);
                clientPool.execute(handler);

            } catch (IOException exception) {
                if (running) {
                    System.err.println("Could not accept connection: " + exception.getMessage());
                }
            }
        }
    }

    public boolean stop() {
        running = false;

        try {
            if (serverSocket != null && !serverSocket.isClosed()) {
                serverSocket.close();
            }

            if (acceptThread != null) {
                acceptThread.join(3000);
            }

        } catch (IOException exception) {
            System.err.println("Could not close server socket: " + exception.getMessage());
            return false;

        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            return false;
        }

        for (ClientHandler handler : registry.getAllConnections()) {
            handler.close();
        }

        clientPool.shutdown();

        try {
            boolean stopped = clientPool.awaitTermination(5, TimeUnit.SECONDS);

            if (!stopped) {
                clientPool.shutdownNow();
            }

            return stopped;

        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            clientPool.shutdownNow();
            return false;

        } finally {
            notifications.shutdown();
        }
    }

    public int getPort() {
        return serverSocket.getLocalPort();
    }

    public ClientRegistry getRegistry() {
        return registry;
    }

    public NotificationService getNotifications() {
        return notifications;
    }

    private static SpaceportData createFreshData() {
        return new SpaceportData(
                new TransportRegistry(),
                List.of(
                        new DockingBay("BAY_01"),
                        new DockingBay("BAY_02"),
                        new DockingBay("BAY_03")
                ),
                List.of(
                        new MaintenanceTeam("TEAM_A"),
                        new MaintenanceTeam("TEAM_B")
                ),
                new SpaceportEventLog()
        );
    }

    public static void main(String[] args) throws IOException {
        Path saveFile = Path.of("spaceport-data.ser");
        SpaceportData data;

        if (Files.notExists(saveFile)) {
            data = createFreshData();

        } else {
            try {
                data = SpaceportData.load(saveFile);
                System.out.println("Spaceport data loaded from " + saveFile);

            } catch (IOException | ClassNotFoundException exception) {
                System.err.println("Could not load saved data: " + exception.getMessage());

                Path backupFile = saveFile.resolveSibling(saveFile.getFileName() + ".bak");

                try {
                    Files.move(saveFile, backupFile, StandardCopyOption.REPLACE_EXISTING);
                    System.err.println("Invalid save file moved to " + backupFile);

                } catch (IOException backupException) {
                    System.err.println(
                            "Could not back up invalid save file: "
                                    + backupException.getMessage());
                }

                data = createFreshData();
                System.out.println("Starting with fresh spaceport data");
            }
        }

        final SpaceportData savedData = data;

        TransportRegistry registry = data.getRegistry();
        SpaceportEventLog eventLog = data.getEventLog();

        MutableCommandHandler mutableHandler = new MutableCommandHandler();

        PortWanderServer server = new PortWanderServer(
                Protocol.DEFAULT_PORT, DEFAULT_MAX_CLIENTS, mutableHandler);

        TransportService transportService = new TransportService(registry, eventLog);

        ResourceService resourceService = new ResourceService(
                data.getBays(),
                data.getTeams(),
                registry,
                eventLog,
                server.getNotifications()::broadcast
        );

        TransportCommandHandler transportHandler = new TransportCommandHandler(
                transportService,
                server.getNotifications());

        ResourceCommandHandler resourceHandler = new ResourceCommandHandler(
                resourceService,
                eventLog);

        SpaceportCommandHandler combinedHandler = new SpaceportCommandHandler(
                transportHandler,
                resourceHandler);

        mutableHandler.setDelegate(combinedHandler);

        DepartureMonitor departureMonitor = new DepartureMonitor(resourceService);
        Thread departureThread = new Thread(departureMonitor, "departure-monitor");

        departureThread.setDaemon(true);
        departureThread.start();

        server.start();

        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            boolean clientsStopped = server.stop();

            departureThread.interrupt();

            try {
                departureThread.join(3000);

            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                System.err.println("Shutdown interrupted before saving spaceport data");
                return;
            }

            if (!clientsStopped || departureThread.isAlive()) {
                System.err.println(
                        "Spaceport data was not saved because shutdown did not finish");
                return;
            }

            try {
                resourceService.save(saveFile, savedData);
                System.out.println("Spaceport data saved to " + saveFile);

            } catch (IOException exception) {
                System.err.println(
                        "Could not save spaceport data: "
                                + exception.getMessage());
            }
        }));

        System.out.println("Port Wander server running on port " + server.getPort());
    }
}