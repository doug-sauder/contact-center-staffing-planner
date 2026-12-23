package ccsim.unit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import ccsim.random.NormalQuantile;
import ccsim.testing.Covers;
import org.junit.jupiter.api.Test;

/** Reference values are published standard normal quantiles (not produced by the implementation). */
class NormalQuantileTest {

    private static final double TOLERANCE = 1e-9;

    /**
     * The inverse normal CDF of one half is zero.
     */
    @Covers(internal = "helper for Lognormal sampling (FR-004); expected values are published quantiles")
    @Test
    void medianIsZero() {
        assertThat(NormalQuantile.inverseCdf(0.5)).isCloseTo(0.0, within(1e-15));
    }

    /**
     * The inverse normal CDF of 0.975 is the familiar 1.96 (to nine decimal places).
     */
    @Covers(internal = "helper for Lognormal sampling (FR-004); expected values are published quantiles")
    @Test
    void ninetySevenPointFivePercentIsOnePointNineSix() {
        assertThat(NormalQuantile.inverseCdf(0.975)).isCloseTo(1.959963984540054, within(TOLERANCE));
    }

    /**
     * The inverse normal CDF of 0.999 is 3.0902... (checks the upper tail).
     */
    @Covers(internal = "helper for Lognormal sampling (FR-004); expected values are published quantiles")
    @Test
    void nineHundredNinetyNinePerMilleIsThreePointZeroNine() {
        assertThat(NormalQuantile.inverseCdf(0.999)).isCloseTo(3.090232306167813, within(TOLERANCE));
    }

    /**
     * The inverse normal CDF of 1e-10 is -6.3613... (checks the far lower tail).
     */
    @Covers(internal = "helper for Lognormal sampling (FR-004); expected values are published quantiles")
    @Test
    void extremeLowerTail() {
        assertThat(NormalQuantile.inverseCdf(1e-10)).isCloseTo(-6.361340902404056, within(TOLERANCE));
    }

    /**
     * The quantile of 1-p is minus the quantile of p, for probabilities from 1e-10 to 0.45.
     */
    @Covers(internal = "helper for Lognormal sampling (FR-004); expected values are published quantiles")
    @Test
    void symmetryAboutOneHalf() {
        for (double p : new double[] {1e-10, 1e-6, 0.001, 0.025, 0.1, 0.3, 0.45}) {
            assertThat(NormalQuantile.inverseCdf(1.0 - p))
                    .isCloseTo(-NormalQuantile.inverseCdf(p), within(1e-9));
        }
    }

    /**
     * The quantile increases with the probability across the whole interval, so inverse-CDF sampling keeps
     * each Call at its place in the distribution.
     */
    @Covers(internal = "helper for Lognormal sampling (FR-004); expected values are published quantiles")
    @Test
    void increasesWithProbability() {
        double previous = Double.NEGATIVE_INFINITY;
        for (double p = 0.001; p < 1.0; p += 0.001) {
            double q = NormalQuantile.inverseCdf(p);
            assertThat(q).isGreaterThan(previous);
            previous = q;
        }
    }

    /**
     * Probabilities of 0, 1, or NaN are refused, because they have no finite quantile.
     */
    @Covers(internal = "helper for Lognormal sampling (FR-004); expected values are published quantiles")
    @Test
    void probabilityOutsideOpenUnitIntervalIsRejected() {
        assertThatThrownBy(() -> NormalQuantile.inverseCdf(0.0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> NormalQuantile.inverseCdf(1.0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> NormalQuantile.inverseCdf(Double.NaN)).isInstanceOf(IllegalArgumentException.class);
    }
}
