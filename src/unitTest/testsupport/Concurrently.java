package testsupport;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Supplier;

public final class Concurrently {
    private static final int TIME_LIMIT_SECONDS = 30;

    private Concurrently() {
    }

    // Runs every task on its own thread and returns their results, in the same
    // order as the tasks. All threads wait at a latch and are released together,
    // so their operations really overlap. If they have not finished within the
    // time limit the test fails (most likely a deadlock) instead of hanging.
    public static <T> List<T> run(List<Callable<T>> tasks) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(tasks.size());
        CountDownLatch ready = new CountDownLatch(tasks.size());
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<T>> futures = new ArrayList<>();
            for (Callable<T> task : tasks) {
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    start.await();
                    return task.call();
                }));
            }

            ready.await();
            start.countDown();

            List<T> results = new ArrayList<>();
            for (Future<T> future : futures) {
                try {
                    results.add(future.get(TIME_LIMIT_SECONDS, TimeUnit.SECONDS));
                } catch (TimeoutException exception) {
                    throw new AssertionError("Threads did not finish within "
                            + TIME_LIMIT_SECONDS + " seconds: possible deadlock");
                }
            }
            return results;
        } finally {
            pool.shutdownNow();
        }
    }

    // The message of an operation that worked, or "REJECTED: <reason>" if the
    // service refused it, so a test can count how many attempts succeeded.
    public static String resultOf(Supplier<String> operation) {
        try {
            return operation.get();
        } catch (IllegalArgumentException exception) {
            return "REJECTED: " + exception.getMessage();
        }
    }

    public static long countSuccesses(List<String> results) {
        return results.stream().filter(result -> !result.startsWith("REJECTED")).count();
    }
}