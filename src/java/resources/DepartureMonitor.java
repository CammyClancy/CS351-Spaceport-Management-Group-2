package resources;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.function.Supplier;

public class DepartureMonitor implements Runnable {
    private final ResourceService resourceService;
    private final Duration interval;
    private final Supplier<LocalDateTime> clock;

    public DepartureMonitor(ResourceService resourceService) {
        this(resourceService, Duration.ofSeconds(1), LocalDateTime::now);
    }

    // Tests use this one with a shorter interval and their own clock.
    public DepartureMonitor(ResourceService resourceService, Duration interval,
                            Supplier<LocalDateTime> clock) {
        this.resourceService = resourceService;
        this.interval = interval;
        this.clock = clock;
    }

    @Override
    public void run() {
        while (!Thread.currentThread().isInterrupted()) {
            try {
                resourceService.checkDepartures(clock.get());
            } catch (RuntimeException exception) {
                // One bad check must not stop all future departures.
                System.err.println("Departure check failed: " + exception);
            }

            try {
                Thread.sleep(interval.toMillis());
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }
}