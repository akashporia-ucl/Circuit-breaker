
import java.util.HashMap;
import java.util.LinkedList;
import java.util.Queue;

public class CircuitBreaker {

    public CircuitBreaker(Long failureThreshold) {
        this.failureThreshold = failureThreshold;
        this.state = State.CLOSED;
    }

    public enum State {
        OPEN,
        CLOSED
    }

    private State state;
    private Long failureThreshold = 5L;

    public CircuitBreaker() {
        this.state = State.CLOSED;
    }

    public State getState() {
        return state;
    }

    private HashMap<String, Queue<Long>> failureHistory = new HashMap<>();

    public void recordFailure(String apiName, Long timeStamp) {
        // Get circuit breaker state
        State currentState = getState();
        // If the state is OPEN, do nothing
        if (currentState == State.OPEN) {
            return;
        }

        // If the state is CLOSED, check if the failure history for the API exists
        Queue<Long> failureQueue = failureHistory.get(apiName);
        // If it does not exist, create a new queue for the API
        if (failureQueue == null) {
            failureQueue = new LinkedList<Long>();
        }

        // Remove timestamps older than 60 seconds BEFORE adding new entry
        while (!failureQueue.isEmpty() && (timeStamp - failureQueue.peek() > 60)) {
            failureQueue.poll();
        }

        // Add the timestamp to the queue
        failureQueue.add(timeStamp);

        failureHistory.put(apiName, failureQueue);

        // Check if size exceeds threshold after cleanup and addition
        if (failureQueue.size() >= failureThreshold) {
            state = State.OPEN;
        }
    }

    public void recordSuccess(String apiName, Long timeStamp) {
        // Success should be recorded regardless of current state
        // to help with recovery from OPEN to CLOSED state

        // If the state is CLOSED, nothing special needed for success
        if (state == State.CLOSED) {
            return;
        }

        // If state is OPEN, check if enough time has passed or failures have decreased
        // Get failure history for this API
        Queue<Long> failureQueue = failureHistory.get(apiName);
        if (failureQueue == null) {
            // No failure history means we can close the circuit
            state = State.CLOSED;
            return;
        }

        // Remove all failures older than 60 seconds
        while (!failureQueue.isEmpty() && (timeStamp - failureQueue.peek() > 60)) {
            failureQueue.poll();
        }

        // If failures are now below threshold, close the circuit
        if (failureQueue.size() < failureThreshold) {
            state = State.CLOSED;
        }

        // Update the failure history
        failureHistory.put(apiName, failureQueue);
    }

}
