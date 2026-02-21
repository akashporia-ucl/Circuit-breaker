import java.util.HashMap;
import java.util.LinkedList;
import java.util.Queue;
import java.util.concurrent.ConcurrentHashMap;

public class PerApiCircuitBreaker {
    public enum State {
        OPEN,
        CLOSED
    }

    private HashMap<String, State> apiState = new HashMap<>();
    private HashMap<String, Queue<Long>> failureHistory = new HashMap<>();
    private HashMap<String, Long> circuitOpenTime = new HashMap<>();
    private HashMap<String, Object> locks = new HashMap<>();
    private ConcurrentHashMap<String, Object> LOCK = new ConcurrentHashMap<>();

    private Long failureThreshold = 5L;
    private Long coolDownPeriod = 10L;
    private Long failureWindow = 60L;

    public PerApiCircuitBreaker(Long failureThreshold, Long coolDownPeriod) {
        this.failureThreshold = failureThreshold;
        this.coolDownPeriod = coolDownPeriod;
    }

    private Object getLock(String apiName) {
        synchronized (locks) {
            Object lock = locks.get(apiName);
            if (lock == null) {
                lock = new Object();
                locks.put(apiName, lock);
            }
            return lock;
        }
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
                System.out.println("Checking cooldown with " + currentTime + " - " + circuitOpenTime.get(apiName));
                if (currentTime - openTime >= coolDownPeriod) {
                    closeCircuitAfterCooldown(apiName);
                    System.out.println("Cooldown over");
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
        if (failures == null) {
            return;
        }
        failures.clear();
        circuitOpenTime.remove(apiName);
        System.out.println("Circuit for " + apiName + " has been closed after cool-down.");

    }

    public void recordFailure(String apiName, Long timeStamp) {
        synchronized (getLock(apiName)) {
            State currentState = getStateByApiHelper(apiName);

            if (currentState == State.OPEN) {
                System.out.println("Circuit is open for the api: " + apiName);
                return;
            }

            removeStaleEntries(apiName, timeStamp);

            Queue<Long> failures = failureHistory.get(apiName);

            if (failures == null) {
                failures = new LinkedList<>();
            }
            failures.add(timeStamp);
            failureHistory.put(apiName, failures);
            System.out.println("API called failed for " + apiName + " , adding to failures at " + timeStamp);
            if (failures.size() >= failureThreshold) {
                openCircuit(apiName, timeStamp);
            }
        }
    }

    public void recordSuccess(String apiName, Long timeStamp) {
        synchronized (getLock(apiName)) {
            State currentState = getStateByApiHelper(apiName);

            if (currentState == State.OPEN) {
                System.out.println("Circuit is open for the api: " + apiName);
                return;
            }

            removeStaleEntries(apiName, timeStamp);
            System.out.println("API called success for " + apiName + "at " + timeStamp);
        }
    }

    private void removeStaleEntries(String apiName, Long timeStamp) {

        Queue<Long> failures = failureHistory.get(apiName);

        if (failures != null) {
            while (!failures.isEmpty() && timeStamp - failures.peek() >= failureWindow) {
                failures.poll();
            }
        }

    }

    private void openCircuit(String apiName, Long timeStamp) {

        apiState.put(apiName, State.OPEN);
        circuitOpenTime.put(apiName, timeStamp);
        System.out.println("Moving " + apiName + " to OPEN state at " + timeStamp);

    }

    // public static void main(String[] args) throws Exception {
    // System.out.println("=== Per-API Circuit Breaker Test ===");
    // PerApiCircuitBreaker circuitBreaker = new PerApiCircuitBreaker(3L, 10L);
    // Long currentTime = System.currentTimeMillis() / 1000;
    // Thread t1 = new Thread(() -> {
    // circuitBreaker.recordFailure("paymentService", currentTime);
    // circuitBreaker.recordFailure("paymentService", currentTime + 5);
    // try {
    // Thread.sleep(5000); // Simulate some delay
    // } catch (InterruptedException e) {
    // Thread.currentThread().interrupt(); // Restore interrupt status
    // System.out.println("Thread was interrupted");
    // }
    // circuitBreaker.recordSuccess("paymentService", currentTime + 10);
    // }, "Thread-1");
    // Thread t2 = new Thread(() -> {
    // circuitBreaker.recordFailure("userService", currentTime + 5);
    // circuitBreaker.recordFailure("userService", currentTime + 10);
    // circuitBreaker.recordSuccess("userService", currentTime + 15);
    // circuitBreaker.recordFailure("userService", currentTime + 20);
    // try {
    // Thread.sleep(5000); // Simulate some delay
    // } catch (InterruptedException e) {
    // Thread.currentThread().interrupt(); // Restore interrupt status
    // System.out.println("Thread was interrupted");
    // }
    // circuitBreaker.recordSuccess("userService", currentTime + 25);
    // circuitBreaker.recordSuccess("userService", currentTime + 250);
    // }, "Thread-2");
    // t1.start();
    // t2.start();
    // }

    public static void main(String[] args) throws Exception {
        System.out.println("=== Per-API Circuit Breaker Test ===");
        PerApiCircuitBreaker circuitBreaker = new PerApiCircuitBreaker(3L, 10L);

        Thread t1 = new Thread(() -> {
            Long baseTime = System.currentTimeMillis() / 1000;
            System.out.println("Thread-1 starting at: " + baseTime);

            circuitBreaker.recordFailure("paymentService", baseTime);
            circuitBreaker.recordFailure("paymentService", baseTime + 1);
            circuitBreaker.recordFailure("paymentService", baseTime + 2); // This should open the circuit

            System.out.println("Payment service state: " + circuitBreaker.getStateByAPI("paymentService"));

            try {
                Thread.sleep(5000); // Wait 5 seconds
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                System.out.println("Thread was interrupted");
            }

            Long afterSleep = System.currentTimeMillis() / 1000;
            System.out.println("Thread-1 after sleep at: " + afterSleep);
            circuitBreaker.recordSuccess("paymentService", afterSleep);
            System.out.println("Payment service state after sleep: " + circuitBreaker.getStateByAPI("paymentService"));
        }, "Thread-1");

        Thread t2 = new Thread(() -> {
            Long baseTime = System.currentTimeMillis() / 1000;
            System.out.println("Thread-2 starting at: " + baseTime);

            circuitBreaker.recordFailure("userService", baseTime);
            circuitBreaker.recordFailure("userService", baseTime + 1);
            System.out.println("User service state: " + circuitBreaker.getStateByAPI("userService"));

            circuitBreaker.recordSuccess("userService", baseTime + 2);
            circuitBreaker.recordFailure("userService", baseTime + 3);

            try {
                Thread.sleep(12000); // Wait 12 seconds (longer than cooldown period)
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                System.out.println("Thread was interrupted");
            }

            Long afterSleep = System.currentTimeMillis() / 1000;
            System.out.println("Thread-2 after long sleep at: " + afterSleep);
            circuitBreaker.recordSuccess("userService", afterSleep);
            System.out.println("User service state after long sleep: " + circuitBreaker.getStateByAPI("userService"));
        }, "Thread-2");

        t1.start();
        t2.start();

        // Wait for threads to complete
        try {
            t1.join();
            t2.join();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            System.out.println("Main thread interrupted");
        }

        System.out.println("=== Final States ===");
        System.out.println("Payment Service: " + circuitBreaker.getStateByAPI("paymentService"));
        System.out.println("User Service: " + circuitBreaker.getStateByAPI("userService"));
    }

}