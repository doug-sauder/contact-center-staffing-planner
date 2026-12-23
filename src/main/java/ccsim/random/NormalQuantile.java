package ccsim.random;

/**
 * Inverse standard normal CDF (Wichura AS241). STUB (T009 to T015): returns a wrong
 * value (minus the probability) until T015.
 */
public final class NormalQuantile {

    private NormalQuantile() {
    }

    /** The quantile for a probability strictly between 0 and 1. */
    public static double inverseCdf(double probability) {
        return -probability;
    }
}
