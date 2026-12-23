package ccsim.scenario;

/**
 * A distribution of a duration, in seconds, as named in the Scenario (domain model 8.6).
 * Constraints on the values are enforced by the validator, not here.
 */
public sealed interface Distribution {

    /** Always the same value. */
    record Constant(double value) implements Distribution {
    }

    /** Exponential with the given mean. */
    record Exponential(double mean) implements Distribution {
    }

    /** Lognormal described by its mean and standard deviation (not those of the underlying normal). */
    record Lognormal(double mean, double standardDeviation) implements Distribution {
    }

    /** No limit; allowed for patience only. */
    record Unlimited() implements Distribution {
    }
}
