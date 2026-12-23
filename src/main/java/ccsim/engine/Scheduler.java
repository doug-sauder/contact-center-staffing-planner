package ccsim.engine;

/**
 * Priority queue of scheduled Events ordered by (time, class, tiebreak, insertion order), with
 * cancellation. STUB (T011 to T020): keeps nothing and returns nothing until T020.
 *
 * @param <T> payload type
 */
public final class Scheduler<T> {

    /**
     * A scheduled entry.
     *
     * @param time microseconds since scheduledOpening
     * @param entryClass ordering class, 1 to 7
     * @param tiebreak Agent identity or Call arrival index
     * @param payload what to process
     * @param <T> payload type
     */
    public record Entry<T>(long time, int entryClass, long tiebreak, T payload) {
    }

    /** Cancels a scheduled entry. */
    public interface Handle {
        /** Cancels the entry; does nothing if it was already processed or cancelled. */
        void cancel();
    }

    /** Schedules an entry. */
    public Handle schedule(long time, int entryClass, long tiebreak, T payload) {
        return () -> { };
    }

    /** Removes and returns the next entry that is not cancelled, or null if there is none. */
    public Entry<T> pop() {
        return null;
    }

    /** Whether no entry that is not cancelled remains. */
    public boolean isEmpty() {
        return false;
    }
}
