package communication.network;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import resources.DockingBay;
import resources.MaintenanceTeam;
import resources.ResourceService;
import resources.SpaceportData;
import resources.SpaceportEventLog;
import transport.TransportRegistry;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

// Checks which data the server starts with (save file or defaults).
class StartingDataTest {
    @TempDir
    Path folder;

    private final ByteArrayOutputStream out = new ByteArrayOutputStream();
    private final ByteArrayOutputStream err = new ByteArrayOutputStream();

    private Path saveFile() {
        return folder.resolve("spaceport-data.ser");
    }

    private SpaceportData start() throws Exception {
        return PortWanderServer.loadStartingData(saveFile(),
                new PrintStream(out, true), new PrintStream(err, true));
    }

    private List<Path> backups() throws Exception {
        try (Stream<Path> files = Files.list(folder)) {
            return files.filter(file -> file.toString().endsWith(".bak")).toList();
        }
    }

    @Test
    void usesTheDefaultsWhenThereIsNoSaveFile() throws Exception {
        SpaceportData data = start();

        assertTrue(data.getRegistry().getAll().isEmpty());
        assertEquals(3, data.getBays().size());
        assertEquals(2, data.getTeams().size());
        assertTrue(out.toString().contains("starting with the default"));
    }

    @Test
    void theSaveFileIsUsedWhenItExists() throws Exception {
        TransportRegistry registry = new TransportRegistry();
        SpaceportData saved = new SpaceportData(registry, List.of(new DockingBay("BAY_99")),
                List.of(new MaintenanceTeam("TEAM_Z")), new SpaceportEventLog());
        new ResourceService(saved.getBays(), saved.getTeams(), registry, saved.getEventLog(),
                message -> {}).addTransport("T777", 10, "2099-01-01T00:00");
        saved.save(saveFile());

        SpaceportData data = start();

        assertNotNull(data.getRegistry().get("T777"));
        assertEquals("BAY_99", data.getBays().getFirst().getId());
        assertTrue(out.toString().contains("loaded from"));
    }

    @Test
    void anUnreadableSaveIsBackedUpAndDefaultsAreUsed() throws Exception {
        Files.writeString(saveFile(), "this is not a save file");

        SpaceportData data = start();

        assertTrue(data.getRegistry().getAll().isEmpty());
        assertFalse(Files.exists(saveFile()));
        List<Path> backups = backups();
        assertEquals(1, backups.size());
        assertEquals("this is not a save file", Files.readString(backups.getFirst()));
        assertTrue(err.toString().contains("Unreadable save file moved to"));
    }

    @Test
    void twoUnreadableSavesInARowKeepBothBackups() throws Exception {
        Files.writeString(saveFile(), "first broken save");
        start();
        Files.writeString(saveFile(), "second broken save");
        start();

        List<String> contents = new ArrayList<>();
        for (Path backup : backups()) {
            contents.add(Files.readString(backup));
        }
        assertEquals(2, contents.size());
        assertTrue(contents.contains("first broken save"));
        assertTrue(contents.contains("second broken save"));
    }
}