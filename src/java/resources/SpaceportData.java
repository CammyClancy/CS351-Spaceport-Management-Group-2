package resources;

import java.io.IOException;
import java.io.InputStream;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.OutputStream;
import java.io.Serializable;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

import transport.TransportRegistry;

public class SpaceportData implements Serializable {
    private static final long serialVersionUID = 1L;

    private final TransportRegistry registry;
    private final List<DockingBay> bays;
    private final List<MaintenanceTeam> teams;
    private final SpaceportEventLog eventLog;

    public SpaceportData(TransportRegistry registry, List<DockingBay> bays,
                         List<MaintenanceTeam> teams, SpaceportEventLog eventLog) {
        this.registry = registry;
        this.bays = new ArrayList<>(bays);
        this.teams = new ArrayList<>(teams);
        this.eventLog = eventLog;
    }

    public TransportRegistry getRegistry() {
        return registry;
    }

    public List<DockingBay> getBays() {
        return new ArrayList<>(bays);
    }

    public List<MaintenanceTeam> getTeams() {
        return new ArrayList<>(teams);
    }

    public SpaceportEventLog getEventLog() {
        return eventLog;
    }

    public void save(Path file) throws IOException {
        Path temporary = file.resolveSibling(file.getFileName() + ".tmp");

        try {
            // Separate resources so the file is still closed if new ObjectOutputStream fails.
            try (OutputStream stream = Files.newOutputStream(temporary);
                 ObjectOutputStream output = new ObjectOutputStream(stream)) {
                output.writeObject(this);
            }

            Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    public static SpaceportData load(Path file)
            throws IOException, ClassNotFoundException {
        // Separate resources so the file is still closed when new ObjectInputStream
        // throws, which happens if the file isn't a save file.
        try (InputStream stream = Files.newInputStream(file);
             ObjectInputStream input = new ObjectInputStream(stream)) {
            return (SpaceportData) input.readObject();
        }
    }

    // Moves a save file that can't be read to a new .bak file, so the next save
    // doesn't overwrite it. Adds -1, -2, ... if the name is already used.
    public static Path backUpUnreadableFile(Path file) throws IOException {
        String time = LocalDateTime.now()
                .format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
        String name = file.getFileName() + "." + time;

        Path backup = file.resolveSibling(name + ".bak");
        int number = 1;
        while (Files.exists(backup)) {
            backup = file.resolveSibling(name + "-" + number + ".bak");
            number++;
        }
        return Files.move(file, backup);
    }
}