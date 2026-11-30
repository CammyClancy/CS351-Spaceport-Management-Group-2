package communication.client;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Scanner;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConsoleTest {
    private static final String NL = System.lineSeparator();

    private final ByteArrayOutputStream output = new ByteArrayOutputStream();
    private final Console console = new Console(new PrintStream(output));

    @Test
    void anAlertWhileTheUserIsTypingShowsThePromptAgain() {
        console.prompt("Enter choice: ");
        console.alert("T001 departed");

        assertTrue(output.toString().endsWith("[ALERT] T001 departed" + NL + "Enter choice: "));
    }

    // Once the question is answered the command is being sent. An alert that
    // arrives now (often the one for this very command) must not show the old
    // question again: it waits for the next prompt.
    @Test
    void anAlertWhileACommandIsBeingSentIsShownAtTheNextPrompt() {
        console.ask(new Scanner("2026-12-01T18:00\n"), "Departure time: ");
        console.alert("Added transport T002");
        console.println("OK: Added transport T002");
        console.prompt("Enter choice: ");

        assertEquals("Departure time: "
                + "OK: Added transport T002" + NL
                + "[ALERT] Added transport T002" + NL
                + "Enter choice: ", output.toString());
    }

    @Test
    void anAlertNeverAppearsInTheMiddleOfTheMenu() {
        console.println("Port Wander Menu");
        console.alert("Closed BAY_03");
        console.println(" 1. View all status");
        console.prompt("Enter choice: ");

        assertEquals("Port Wander Menu" + NL
                + " 1. View all status" + NL
                + "[ALERT] Closed BAY_03" + NL
                + "Enter choice: ", output.toString());
    }

    @Test
    void linesFromDifferentThreadsAreNeverMixedTogether() throws InterruptedException {
        List<Thread> threads = new ArrayList<>();
        for (int t = 0; t < 4; t++) {
            String text = "thread" + t + "-thread" + t + "-thread" + t;
            Thread thread = new Thread(() -> {
                for (int i = 0; i < 300; i++) {
                    console.println(text);
                    console.alert(text);
                }
            });
            threads.add(thread);
            thread.start();
        }
        for (Thread thread : threads) {
            thread.join();
        }
        console.prompt("");   // shows the alerts that were held back

        int alerts = 0;
        for (String line : output.toString().split(NL)) {
            assertTrue(line.isEmpty() || line.matches("(\\[ALERT] )?thread(\\d)-thread\\2-thread\\2"), line);
            if (line.startsWith("[ALERT]")) {
                alerts++;
            }
        }
        assertEquals(4 * 300, alerts, "no alert is lost");
    }
}
