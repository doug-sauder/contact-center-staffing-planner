package ccsim.random;

import ccsim.scenario.Distribution;
import java.util.random.RandomGenerator;

/**
 * Inverse-CDF sampling of durations. STUB (T010 to T017): returns NaN, and draws nothing, until T017.
 */
public final class Sampler {

    private Sampler() {
    }

    /** One value, in whole microseconds (+Infinity for Unlimited), using one uniform draw. */
    public static double sampleMicros(Distribution distribution, RandomGenerator rng) {
        return Double.NaN;
    }

    /** One uniform draw strictly inside the open interval (0, 1). */
    public static double uniform(RandomGenerator rng) {
        return Double.NaN;
    }
}
