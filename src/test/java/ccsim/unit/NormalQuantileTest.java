package ccsim.unit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import ccsim.random.NormalQuantile;
import org.junit.jupiter.api.Test;

/** Reference values are published standard normal quantiles (not produced by the implementation). */
class NormalQuantileTest {

    private static final double TOLERANCE = 1e-9;

    @Test
    void medianIsZero() {
        assertThat(NormalQuantile.inverseCdf(0.5)).isCloseTo(0.0, within(1e-15));
    }

    @Test
    void ninetySevenPointFivePercentIsOnePointNineSix() {
        assertThat(NormalQuantile.inverseCdf(0.975)).isCloseTo(1.959963984540054, within(TOLERANCE));
    }

    @Test
    void nineHundredNinetyNinePerMilleIsThreePointZeroNine() {
        assertThat(NormalQuantile.inverseCdf(0.999)).isCloseTo(3.090232306167813, within(TOLERANCE));
    }

    @Test
    void extremeLowerTail() {
        assertThat(NormalQuantile.inverseCdf(1e-10)).isCloseTo(-6.361340902404056, within(TOLERANCE));
    }

    @Test
    void symmetryAboutOneHalf() {
        for (double p : new double[] {1e-10, 1e-6, 0.001, 0.025, 0.1, 0.3, 0.45}) {
            assertThat(NormalQuantile.inverseCdf(1.0 - p))
                    .isCloseTo(-NormalQuantile.inverseCdf(p), within(1e-9));
        }
    }

    @Test
    void increasesWithProbability() {
        double previous = Double.NEGATIVE_INFINITY;
        for (double p = 0.001; p < 1.0; p += 0.001) {
            double q = NormalQuantile.inverseCdf(p);
            assertThat(q).isGreaterThan(previous);
            previous = q;
        }
    }

    @Test
    void probabilityOutsideOpenUnitIntervalIsRejected() {
        assertThatThrownBy(() -> NormalQuantile.inverseCdf(0.0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> NormalQuantile.inverseCdf(1.0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> NormalQuantile.inverseCdf(Double.NaN)).isInstanceOf(IllegalArgumentException.class);
    }
}
