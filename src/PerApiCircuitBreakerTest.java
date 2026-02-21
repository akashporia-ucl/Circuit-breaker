import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

public class PerApiCircuitBreakerTest {

    private final PerApiCircuitBreaker circuitBreaker = new PerApiCircuitBreaker(3L, 10L);

    @Test
    public void testCircuitBreaker() {
        Long currentTime = System.currentTimeMillis();

        // Simulate failures for paymentService
        circuitBreaker.recordFailure("paymentService", currentTime);
        circuitBreaker.recordFailure("paymentService", currentTime + 1000);
        circuitBreaker.recordFailure("paymentService", currentTime + 2000);

        // Check state after failures
        assertEquals(PerApiCircuitBreaker.State.OPEN, circuitBreaker.getStateByAPI("paymentService"));

        // Simulate success for paymentService
        circuitBreaker.recordSuccess("paymentService", currentTime + 3000);

        // Check state remains OPEN
        assertEquals(PerApiCircuitBreaker.State.OPEN, circuitBreaker.getStateByAPI("paymentService"));

        // Wait for the circuit to reset
        try {
            Thread.sleep(11000); // Wait longer than failure window
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }

        // Now the circuit should be CLOSED again
        assertEquals(PerApiCircuitBreaker.State.CLOSED, circuitBreaker.getStateByAPI("paymentService"));

    }
}
