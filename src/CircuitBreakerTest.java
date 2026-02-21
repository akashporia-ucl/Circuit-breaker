public class CircuitBreakerTest {

    public static void main(String[] args) {
        // Create a circuit breaker with threshold of 3 failures
        CircuitBreaker cb = new CircuitBreaker(3L);

        System.out.println("=== Circuit Breaker Test ===");
        System.out.println("Threshold: 3 failures");
        System.out.println("Time window: 60 seconds");
        System.out.println("Initial state: " + cb.getState());
        System.out.println();

        // Simulate timestamps (using seconds for simplicity)
        long currentTime = 1000;

        // Test 1: Record some failures for API "userService"
        System.out.println("--- Test 1: Recording failures for userService ---");
        cb.recordFailure("userService", currentTime);
        System.out.println("After 1st failure - State: " + cb.getState());

        cb.recordFailure("userService", currentTime + 5);
        System.out.println("After 2nd failure - State: " + cb.getState());

        cb.recordFailure("userService", currentTime + 10);
        System.out.println("After 3rd failure - State: " + cb.getState());
        System.out.println();

        // Test 2: Try to record more failures when circuit is OPEN
        System.out.println("--- Test 2: Trying to record failure when circuit is OPEN ---");
        cb.recordFailure("userService", currentTime + 15);
        System.out.println("After attempting 4th failure - State: " + cb.getState());
        System.out.println();

        // Test 3: Record success to potentially close the circuit
        System.out.println("--- Test 3: Recording success after 70 seconds (stale failures) ---");
        long futureTime = currentTime + 70; // 70 seconds later - failures should be stale
        cb.recordSuccess("userService", futureTime);
        System.out.println("After success call (stale failures cleaned) - State: " + cb.getState());
        System.out.println();

        // Test 4: Test with different API
        System.out.println("--- Test 4: Testing with different API (orderService) ---");
        cb.recordFailure("orderService", futureTime);
        System.out.println("After 1st failure for orderService - State: " + cb.getState());

        cb.recordFailure("orderService", futureTime + 5);
        System.out.println("After 2nd failure for orderService - State: " + cb.getState());
        System.out.println();

        // Test 5: Show the global state issue
        System.out.println("--- Test 5: Showing global state issue ---");
        System.out.println("Circuit breaker tracks per-API failures but has global state");
        System.out.println("This means one API's failures affect all APIs!");

        // Reset for clean test
        CircuitBreaker cb2 = new CircuitBreaker(2L);
        System.out.println("New circuit breaker with threshold 2");

        cb2.recordFailure("paymentService", currentTime);
        cb2.recordFailure("paymentService", currentTime + 5);
        System.out.println("After 2 failures in paymentService - State: " + cb2.getState());

        // Now try different API - should be blocked due to global state
        cb2.recordFailure("notificationService", currentTime + 10);
        System.out.println("Trying to record failure in notificationService - State: " + cb2.getState());
        System.out.println("Notice: notificationService failure was ignored due to global OPEN state");

        System.out.println("\n=== Test Complete ===");
    }
}
