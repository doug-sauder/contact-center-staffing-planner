package ccsim.random;

/**
 * Derivation of Replication seeds and named stream seeds. STUB (T008 to T016): returns constants
 * until T016, so every property that needs different seeds fails.
 */
public final class SeedDerivation {

    /** Stream for the patience of each Call. */
    public static final long PATIENCE_STREAM = 0L;
    /** Stream for the complexity of each Call. */
    public static final long COMPLEXITY_STREAM = 0L;
    /** Stream for the prescribed alert time of each Call. */
    public static final long ALERT_TIME_STREAM = 0L;
    /** Stream for the required wrap-up time of each Call. */
    public static final long WRAP_UP_TIME_STREAM = 0L;

    private SeedDerivation() {
    }

    /** Stream for the arrivals in one Interval. */
    public static long arrivalStream(int interval) {
        return 0L;
    }

    /** Seed of a Replication from the base seed and the Replication index. */
    public static long replicationSeed(long baseSeed, int replicationIndex) {
        return 0L;
    }

    /** Seed of a named stream within a Replication. */
    public static long streamSeed(long replicationSeed, long stream) {
        return 0L;
    }
}
