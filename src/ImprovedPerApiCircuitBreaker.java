import java.util.HashMap;
import java.util.LinkedList;
import java.util.Queue;
import java.util.concurrent.ConcurrentHashMap;

public class ImprovedPerApiCircuitBreaker {
    public enum State {
        OPEN,
        CLOSED
    }

    // ✅ IMPROVEMENT 1: Use ConcurrentHashMap for better performance
    private final ConcurrentHashMap<String, State> apiState = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Queue<Long>> failureHistory = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Long> circuitOpenTime = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Object> locks = new ConcurrentHashMap<>();

    private final Long failureThreshold;
    private final Long coolDownPeriod;
    private final Long failureWindow;

    public ImprovedPerApiCircuitBreaker(Long failureThreshold, Long coolDownPeriod) {
        this.failureThreshold = failureThreshold;
        this.coolDownPeriod = coolDownPeriod;
        this.failureWindow = 60L; // Default
    }

    public ImprovedPerApiCircuitBreaker(Long failureThreshold, Long coolDownPeriod, Long failureWindow) {
        this.failureThreshold = failureThreshold;
        this.coolDownPeriod = coolDownPeriod;
        this.failureWindow = failureWindow;
    }

    // ✅ IMPROVEMENT 2: More efficient lock creation using computeIfAbsent
    private Object getLock(String apiName) {
        return locks.computeIfAbsent(apiName, k -> new Object());
    }

    public State getStateByAPI(String apiName) {
        synchronized (getLock(apiName)) {
            return getStateByApiHelper(apiName);
        }
    }

    private State getStateByApiHelper(String apiName) {
        State currentState = apiState.getOrDefault(apiName, State.CLOSED);

        if (currentState == State.OPEN) {
            Long openTime = circuitOpenTime.get(apiName);

            if (openTime != null) {
                Long currentTime = System.currentTimeMillis() / 1000;
                System.out.println("[" + Thread.currentThread().getName() + "] Checking cooldown for " +
                        apiName + ": " + (currentTime - openTime) + "s elapsed");

                if (currentTime - openTime >= coolDownPeriod) {
                    closeCircuitAfterCooldown(apiName);
                    System.out.println("[" + Thread.currentThread().getName() + "] Cooldown over for " + apiName);
                    return State.CLOSED;
                }
            }
            return State.OPEN;
        }

        return State.CLOSED;
    }

    private void closeCircuitAfterCooldown(String apiName) {
        apiState.put(apiName, State.CLOSED);
        Queue<Long> failures = failureHistory.get(apiName);
        if (failures != null) {
            int clearedCount = failures.size();
            failures.clear(); // Clear ALL entries for fresh start
            System.out.println("[" + Thread.currentThread().getName() + "] Cleared " +
                    clearedCount + " failures for " + apiName);
        }
        circuitOpenTime.remove(apiName);
        System.out.println("[" + Thread.currentThread().getName() + "] Circuit for " +
                apiName + " closed after cool-down");
    }

    public void recordFailure(String apiName, Long timeStamp) {
        synchronized (getLock(apiName)) {
            State currentState = getStateByApiHelper(apiName);

            if (currentState == State.OPEN) {
                System.out.println("[" + Thread.currentThread().getName() + "] Circuit is open for " +
                        apiName + " - rejecting");
                return;
            }

            removeStaleEntries(apiName, timeStamp);

            // ✅ IMPROVEMENT 3: Use computeIfAbsent for cleaner code
            Queue<Long> failures = failureHistory.computeIfAbsent(apiName, k -> new LinkedList<>());

            failures.add(timeStamp);
            System.out.println("[" + Thread.currentThread().getName() + "] Failure recorded for " +
                    apiName + " at " + timeStamp + " (count: " + failures.size() + "/" + failureThreshold + ")");

            if (failures.size() >= failureThreshold) {
                openCircuit(apiName, timeStamp);
            }
        }
    }

    public void recordSuccess(String apiName, Long timeStamp) {
        synchronized (getLock(apiName)) {
            State currentState = getStateByApiHelper(apiName);

            if (currentState == State.OPEN) {
                System.out.println("[" + Thread.currentThread().getName() + "] Circuit is open for " +
                        apiName + " - ignoring success");
                return;
            }

            removeStaleEntries(apiName, timeStamp);
            System.out.println("[" + Thread.currentThread().getName() + "] Success recorded for " +
                    apiName + " at " + timeStamp);
        }
    }

    private void removeStaleEntries(String apiName, Long timeStamp) {
        Queue<Long> failures = failureHistory.get(apiName);

        if (failures != null) {
            int removedCount = 0;
            while (!failures.isEmpty() && timeStamp - failures.peek() >= failureWindow) {
                failures.poll();
                removedCount++;
            }

            if (removedCount > 0) {
                System.out.println("[" + Thread.currentThread().getName() + "] Removed " +
                        removedCount + " stale entries for " + apiName);
            }
        }
    }

    private void openCircuit(String apiName, Long timeStamp) {
        apiState.put(apiName, State.OPEN);
        circuitOpenTime.put(apiName, timeStamp);
        System.out.println("[" + Thread.currentThread().getName() + "] 🔴 Circuit OPENED for " +
                apiName + " at " + timeStamp);
    }

    // ✅ IMPROVEMENT 4: Add utility methods
    public boolean canCallAPI(String apiName) {
        return getStateByAPI(apiName) == State.CLOSED;
    }

    public Long getTimeUntilCircuitClose(String apiName) {
        synchronized (getLock(apiName)) {
            if (apiState.getOrDefault(apiName, State.CLOSED) == State.OPEN) {
                Long openTime = circuitOpenTime.get(apiName);
                if (openTime != null) {
                    Long currentTime = System.currentTimeMillis() / 1000;
                    return Math.max(0, coolDownPeriod - (currentTime - openTime));
                }
            }
            return 0L;
        }
    }

    public int getCurrentFailureCount(String apiName) {
        synchronized (getLock(apiName)) {
            Queue<Long> failures = failureHistory.get(apiName);
            if (failures == null)
                return 0;

            Long currentTime = System.currentTimeMillis() / 1000;
            removeStaleEntries(apiName, currentTime);
            return failures.size();
        }
    }

    // ✅ IMPROVEMENT 5: Enhanced test with better concurrency demonstration
    public static void main(String[] args) throws Exception {
        System.out.println("=== Thread-Safe Per-API Circuit Breaker Test ===");
        ImprovedPerApiCircuitBreaker circuitBreaker = new ImprovedPerApiCircuitBreaker(3L, 5L, 60L);

        // Test concurrent access to same API
        Thread t1 = new Thread(() -> {
            String apiName = "paymentService";
            Long baseTime = System.currentTimeMillis() / 1000;

            // Generate failures rapidly
            for (int i = 0; i < 5; i++) {
                circuitBreaker.recordFailure(apiName, baseTime + i);
                try {
                    Thread.sleep(100);
                } catch (InterruptedException e) {
                    return;
                }
            }

            // Try success calls
            for (int i = 0; i < 3; i++) {
                circuitBreaker.recordSuccess(apiName, baseTime + 10 + i);
                try {
                    Thread.sleep(100);
                } catch (InterruptedException e) {
                    return;
                }
            }
        }, "PaymentThread-1");

        Thread t2 = new Thread(() -> {
            String apiName = "paymentService"; // Same API as t1
            Long baseTime = System.currentTimeMillis() / 1000;

            try {
                Thread.sleep(200);
            } catch (InterruptedException e) {
                return;
            }

            // Concurrent operations on same API
            for (int i = 0; i < 3; i++) {
                if (circuitBreaker.canCallAPI(apiName)) {
                    circuitBreaker.recordFailure(apiName, baseTime + 5 + i);
                } else {
                    System.out.println("[PaymentThread-2] API blocked, time until close: " +
                            circuitBreaker.getTimeUntilCircuitClose(apiName) + "s");
                }
                try {
                    Thread.sleep(150);
                } catch (InterruptedException e) {
                    return;
                }
            }
        }, "PaymentThread-2");

        Thread t3 = new Thread(() -> {
            String apiName = "userService"; // Different API
            Long baseTime = System.currentTimeMillis() / 1000;

            // This should work independently of payment service
            for (int i = 0; i < 2; i++) {
                circuitBreaker.recordFailure(apiName, baseTime + i);
                System.out.println("[UserThread] Failures: " +
                        circuitBreaker.getCurrentFailureCount(apiName));
                try {
                    Thread.sleep(200);
                } catch (InterruptedException e) {
                    return;
                }
            }

            circuitBreaker.recordSuccess(apiName, baseTime + 5);
        }, "UserThread");

        // Start all threads
        t1.start();
        t2.start();
        t3.start();

        // Wait for completion
        try {
            t1.join();
            t2.join();
            t3.join();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }

        // Wait a bit and test cooldown
        System.out.println("\n=== Testing Cooldown Recovery ===");
        Thread.sleep(6000); // Wait longer than cooldown period

        System.out.println("Final States:");
        System.out.println("Payment Service: " + circuitBreaker.getStateByAPI("paymentService"));
        System.out.println("User Service: " + circuitBreaker.getStateByAPI("userService"));

        System.out.println("\nCurrent Failure Counts:");
        System.out.println("Payment Service: " + circuitBreaker.getCurrentFailureCount("paymentService"));
        System.out.println("User Service: " + circuitBreaker.getCurrentFailureCount("userService"));
    }
}