package communication.network;

import java.io.IOException;
import java.io.PrintStream;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;

// Runs when the server shuts down: stops the clients and the departure monitor,
// then saves. It saves even if something didn't stop in time, because losing all
// the changes would be worse. The save runs on its own thread with a time limit,
// so a stuck thread holding a lock can't stop the server from shutting down.
public class SpaceportShutdown implements Runnable {

    public interface SaveAction {
        void save() throws IOException;
    }

    public enum Result {
        SAVED,
        SAVED_AFTER_UNCLEAN_STOP,
        SAVE_FAILED,
        SAVE_TIMED_OUT
    }

    private final BooleanSupplier stopClients;
    private final Thread departureThread;
    private final SaveAction saveAction;
    private final Duration monitorWait;
    private final Duration saveWait;
    private final PrintStream out;
    private final PrintStream err;

    // stopClients stops the server and returns true if every client thread stopped.
    public SpaceportShutdown(BooleanSupplier stopClients, Thread departureThread,
                             SaveAction saveAction, Duration monitorWait,
                             Duration saveWait, PrintStream out, PrintStream err) {
        this.stopClients = stopClients;
        this.departureThread = departureThread;
        this.saveAction = saveAction;
        this.monitorWait = monitorWait;
        this.saveWait = saveWait;
        this.out = out;
        this.err = err;
    }

    @Override
    public void run() {
        shutDown();
    }

    public Result shutDown() {
        boolean interrupted = false;

        boolean clientsStopped;
        try {
            clientsStopped = stopClients.getAsBoolean();
        } catch (RuntimeException exception) {
            err.println("Could not stop the server cleanly: " + exception);
            clientsStopped = false;
        }

        departureThread.interrupt();
        try {
            departureThread.join(monitorWait.toMillis());
        } catch (InterruptedException exception) {
            interrupted = true;
        }
        boolean monitorStopped = !departureThread.isAlive();

        boolean clean = clientsStopped && monitorStopped;
        if (!clean) {
            List<String> reasons = new ArrayList<>();
            if (!clientsStopped) {
                reasons.add("client threads still running");
            }
            if (!monitorStopped) {
                reasons.add("departure monitor still running");
            }
            err.println("Shutdown did not finish cleanly (" + String.join(" and ", reasons)
                    + "). Saving anyway; an operation still in progress"
                    + " may be missing from the save.");
        }

        Result result = saveWithTimeLimit(clean);

        if (interrupted) {
            Thread.currentThread().interrupt();
        }
        return result;
    }

    private Result saveWithTimeLimit(boolean clean) {
        AtomicReference<Exception> failure = new AtomicReference<>();

        Thread saver = new Thread(() -> {
            try {
                saveAction.save();
            } catch (IOException | RuntimeException exception) {
                failure.set(exception);
            }
        }, "spaceport-save");
        saver.setDaemon(true);
        saver.start();

        try {
            saver.join(saveWait.toMillis());
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        }

        if (saver.isAlive()) {
            // The old save file is only replaced once the new one is complete.
            err.println("Saving did not finish within " + saveWait.toMillis() + " ms"
                    + " (a stuck operation may be holding a lock)."
                    + " The previous save file was left unchanged.");
            return Result.SAVE_TIMED_OUT;
        }
        if (failure.get() != null) {
            err.println("Could not save spaceport data: " + failure.get().getMessage());
            return Result.SAVE_FAILED;
        }

        out.println("Spaceport data saved");
        return clean ? Result.SAVED : Result.SAVED_AFTER_UNCLEAN_STOP;
    }
}