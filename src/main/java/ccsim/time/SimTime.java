package ccsim.time;

import java.time.LocalTime;

/**
 * Conversions between Simulation Time offsets (microseconds since scheduledOpening) and times of
 * day. STUB (T007 to T014): every method returns a deliberately wrong value until T014.
 */
public final class SimTime {

    private SimTime() {
    }

    /** Time of day, in microseconds since midnight, of an offset from scheduledOpening. */
    public static long timeOfDayMicros(LocalTime scheduledOpening, long offsetMicros) {
        return -1L;
    }

    /** Offset from scheduledOpening of a start time of day (zero when it equals the opening). */
    public static long offsetMicros(LocalTime scheduledOpening, LocalTime timeOfDay) {
        return -1L;
    }

    /** Offset of a shift end or scheduledClosing, where an offset of zero reads as 24 hours. */
    public static long endOffsetMicros(LocalTime scheduledOpening, LocalTime timeOfDay) {
        return -1L;
    }

    /** Whether a time of day is a whole number of microseconds. */
    public static boolean isWholeMicrosecond(LocalTime timeOfDay) {
        return false;
    }
}
