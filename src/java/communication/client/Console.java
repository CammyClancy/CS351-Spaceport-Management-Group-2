package communication.client;

import java.io.PrintStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Scanner;

// All terminal output goes through this class, so lines printed by the main
// thread and alerts printed by the listener thread never get mixed up.
//
// Alerts can arrive at any moment. They are only printed while the user is at a
// prompt: the alert goes on its own line and the prompt is shown again below it.
// While the terminal is busy (sending a command, printing a response or the menu)
// alerts are held back and printed just before the next prompt, so they never
// appear in the middle of other output.
public class Console {
    private final PrintStream out;
    private final List<String> heldAlerts = new ArrayList<>();
    private String currentPrompt;

    public Console(PrintStream out) {
        this.out = out;
    }

    public synchronized void println(String text) {
        currentPrompt = null;
        out.println(text);
    }

    // Shows any held alerts, then the prompt.
    public synchronized void prompt(String text) {
        for (String alert : heldAlerts) {
            out.println("[ALERT] " + alert);
        }
        heldAlerts.clear();
        currentPrompt = text;
        out.print(text);
        out.flush();
    }

    // Shows the prompt and waits for the user's answer. Not synchronized, so
    // alerts can still be printed while the user is typing.
    public String ask(Scanner scanner, String text) {
        prompt(text);
        try {
            return scanner.nextLine().trim();
        } finally {
            answered();
        }
    }

    // The prompt has been answered, so it must not be shown again.
    private synchronized void answered() {
        currentPrompt = null;
    }

    public synchronized void alert(String text) {
        if (currentPrompt == null) {
            heldAlerts.add(text);
            return;
        }
        out.println();
        out.println("[ALERT] " + text);
        out.print(currentPrompt);
        out.flush();
    }
}
