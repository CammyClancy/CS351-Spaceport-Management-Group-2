package resources;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;

import org.junit.jupiter.api.RepeatedTest;

import testsupport.Concurrently;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

// multiple operations updating the event log while other terminals are
// viewing it. Viewing must never fail or show a broken log, and every entry
// must be in the log exactly once at the end.
class SpaceportEventLogConcurrencyTest {
    private static final int WRITERS = 6;
    private static final int ENTRIES_EACH = 500;
    private static final int TOTAL = WRITERS * ENTRIES_EACH;

    private final SpaceportEventLog log = new SpaceportEventLog();

    private final CountDownLatch writersDone = new CountDownLatch(WRITERS);

    private int writeEntries(int writer) {
        try {
            for (int i = 0; i < ENTRIES_EACH; i++) {
                log.log("writer " + writer + " entry " + i);
            }
        } finally {
            writersDone.countDown();
        }
        return ENTRIES_EACH;
    }

    // Views the log again and again while the writers are busy. Each view must
    // start with everything the previous view showed, in the same order: entries
    // are only ever added at the end, never lost, changed or moved.
    private int viewWhileWritersAreBusy() {
        List<String> previous = List.of();
        int views = 0;
        do {
            List<String> current = log.getEntries();
            assertTrue(current.size() >= previous.size(), "the log got shorter");
            assertEquals(previous, current.subList(0, previous.size()),
                    "an earlier entry changed or moved");
            previous = current;
            views++;
        } while (writersDone.getCount() > 0);
        return views;
    }

    @RepeatedTest(5)
    void viewingTheLogWhileOthersWriteToItAlwaysShowsAConsistentLog() throws Exception {
        List<Callable<Integer>> tasks = new ArrayList<>();
        for (int writer = 0; writer < WRITERS; writer++) {
            int number = writer;
            tasks.add(() -> writeEntries(number));
        }
        for (int reader = 0; reader < 3; reader++) {
            tasks.add(this::viewWhileWritersAreBusy);
        }
        Concurrently.run(tasks);

        // Every entry has a time stamp and appears exactly once.
        List<String> entries = log.getEntries();
        assertEquals(TOTAL, entries.size());
        Set<String> messages = new HashSet<>();
        for (String entry : entries) {
            String[] parts = entry.split(" ", 2);
            LocalDateTime.parse(parts[0]);
            assertTrue(messages.add(parts[1]), "logged twice: " + parts[1]);
        }
    }
}