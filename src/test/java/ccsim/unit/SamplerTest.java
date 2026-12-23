package ccsim.unit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import ccsim.random.NormalQuantile;
import ccsim.random.Sampler;
import ccsim.scenario.Distribution;
import ccsim.testing.Covers;
import java.util.SplittableRandom;
import java.util.random.RandomGenerator;
import org.junit.jupiter.api.Test;

/**
 * Sampling works in seconds in the Scenario and returns whole microseconds (as a double so that
 * unlimited can be +Infinity). A scripted generator fixes the uniform draw: the sampler turns the
 * top 53 bits of one nextLong() into u = (bits + 0.5) / 2^53 (research R-5).
 */
class SamplerTest {

    private static final double TWO_53 = 9_007_199_254_740_992.0;

    /** Returns scripted bit patterns and counts how many longs were consumed. */
    private static final class Scripted implements RandomGenerator {
        private final long[] values;
        private int calls;

        Scripted(long... values) {
            this.values = values;
        }

        @Override
        public long nextLong() {
            return values[Math.min(calls++, values.length - 1)];
        }

        int calls() {
            return calls;
        }
    }

    /** A generator whose uniform is exactly (bits + 0.5) / 2^53. */
    private static Scripted drawing(long bits) {
        return new Scripted(bits << 11);
    }

    private static double uniform(long bits) {
        return (bits + 0.5) / TWO_53;
    }

    /**
     * Every distribution family, including Constant and Unlimited, uses exactly one random draw per value,
     * so a Call's other attributes stay aligned when a distribution changes.
     */
    @Covers({"SIM-3", "FR-016"})
    @Test
    void everyFamilyConsumesExactlyOneUniformPerValue() {
        Distribution[] all = {
            new Distribution.Constant(30),
            new Distribution.Exponential(30),
            new Distribution.Lognormal(30, 10),
            new Distribution.Lognormal(30, 0),
            new Distribution.Unlimited(),
        };
        for (Distribution d : all) {
            Scripted rng = new Scripted(123_456_789L << 11);
            Sampler.sampleMicros(d, rng);
            assertThat(rng.calls()).as("draws for %s", d).isEqualTo(1);
            Sampler.sampleMicros(d, rng);
            Sampler.sampleMicros(d, rng);
            assertThat(rng.calls()).as("draws for three values of %s", d).isEqualTo(3);
        }
    }

    /**
     * A Constant distribution returns its value, converted from seconds to microseconds.
     */
    @Covers({"FR-004", "§8.6"})
    @Test
    void constantReturnsItsValueInMicroseconds() {
        assertThat(Sampler.sampleMicros(new Distribution.Constant(12.5), drawing(1L << 40))).isEqualTo(12_500_000.0);
        assertThat(Sampler.sampleMicros(new Distribution.Constant(0), drawing(5))).isZero();
    }

    /**
     * A Constant distribution gives the same value whatever the random draw is.
     */
    @Covers({"FR-004"})
    @Test
    void constantIgnoresTheDraw() {
        Distribution d = new Distribution.Constant(7);
        assertThat(Sampler.sampleMicros(d, drawing(0))).isEqualTo(Sampler.sampleMicros(d, drawing((1L << 53) - 1)));
    }

    /**
     * An Exponential value is the negative mean times ln(1-u), where u is the draw, rounded to a whole
     * microsecond.
     */
    @Covers({"FR-004", "§8.6"})
    @Test
    void exponentialIsMinusMeanTimesLogOneMinusU() {
        double mean = 120.0;
        for (long bits : new long[] {0L, 1L << 50, 1L << 52, 3L << 51, (1L << 53) - 1}) {
            double expectedSeconds = -mean * Math.log(1.0 - uniform(bits));
            double expectedMicros = Math.rint(expectedSeconds * 1_000_000.0);
            assertThat(Sampler.sampleMicros(new Distribution.Exponential(mean), drawing(bits)))
                    .as("bits %d", bits)
                    .isEqualTo(expectedMicros);
        }
    }

    /**
     * For an Exponential distribution, a draw just above one half gives mean times ln 2, the known median.
     */
    @Covers({"FR-004"})
    @Test
    void exponentialMedianIsMeanTimesLnTwo() {
        // u just above one half: bits = 2^52 gives u = 0.5 + 2^-54
        double micros = Sampler.sampleMicros(new Distribution.Exponential(100), drawing(1L << 52));
        assertThat(micros / 1_000_000.0).isCloseTo(100 * Math.log(2.0), within(1e-5));
    }

    /**
     * A Lognormal value follows from the mean and standard deviation given in the Scenario (not the
     * parameters of the underlying normal).
     */
    @Covers({"FR-004", "§8.6"})
    @Test
    void lognormalIsBuiltFromMeanAndStandardDeviation() {
        double mean = 180.0;
        double sd = 90.0;
        double sigma2 = Math.log(1.0 + sd * sd / (mean * mean));
        double mu = Math.log(mean) - sigma2 / 2.0;
        for (long bits : new long[] {1L << 40, 1L << 51, 1L << 52, 3L << 51, (1L << 53) - (1L << 40)}) {
            double z = NormalQuantile.inverseCdf(uniform(bits));
            double expectedMicros = Math.rint(Math.exp(mu + Math.sqrt(sigma2) * z) * 1_000_000.0);
            assertThat(Sampler.sampleMicros(new Distribution.Lognormal(mean, sd), drawing(bits)))
                    .as("bits %d", bits)
                    .isEqualTo(expectedMicros);
        }
    }

    /**
     * For a Lognormal distribution, a draw just above one half gives the known median, checked without the
     * quantile helper.
     */
    @Covers({"FR-004"})
    @Test
    void lognormalMedianIsExpMu() {
        // Independent of NormalQuantile: u = 0.5 + tiny gives z about 0, so the value is exp(mu).
        double mean = 180.0;
        double sd = 90.0;
        double sigma2 = Math.log(1.0 + sd * sd / (mean * mean));
        double median = Math.exp(Math.log(mean) - sigma2 / 2.0);
        double micros = Sampler.sampleMicros(new Distribution.Lognormal(mean, sd), drawing(1L << 52));
        assertThat(micros / 1_000_000.0).isCloseTo(median, within(1e-4));
    }

    /**
     * A Lognormal distribution with standard deviation 0 always gives its mean.
     */
    @Covers({"FR-004", "§8.6"})
    @Test
    void lognormalWithZeroStandardDeviationIsTheConstantMean() {
        for (long bits : new long[] {0L, 1L << 30, 1L << 52, (1L << 53) - 1}) {
            assertThat(Sampler.sampleMicros(new Distribution.Lognormal(240, 0), drawing(bits)))
                    .as("bits %d", bits)
                    .isEqualTo(240_000_000.0);
        }
    }

    /**
     * An Unlimited value (allowed for patience only) is positive infinity.
     */
    @Covers({"FR-004", "§8.6"})
    @Test
    void unlimitedIsPositiveInfinity() {
        assertThat(Sampler.sampleMicros(new Distribution.Unlimited(), drawing(77))).isEqualTo(Double.POSITIVE_INFINITY);
    }

    /**
     * Every sampled finite duration is non-negative and a whole number of microseconds, as the Event
     * History requires.
     */
    @Covers({"FR-018", "FR-004"})
    @Test
    void finiteDurationsAreWholeMicroseconds() {
        SplittableRandom rng = new SplittableRandom(2024);
        Distribution[] finite = {
            new Distribution.Constant(1.2345678),
            new Distribution.Exponential(33.3),
            new Distribution.Lognormal(61.7, 25.1),
        };
        for (Distribution d : finite) {
            for (int i = 0; i < 2_000; i++) {
                double v = Sampler.sampleMicros(d, rng);
                assertThat(v).isFinite().isGreaterThanOrEqualTo(0.0);
                assertThat(v).as("%s sample %d", d, i).isEqualTo(Math.rint(v));
            }
        }
    }

    /**
     * The same generator state always gives the same sampled value, so a Replication can be repeated.
     */
    @Covers({"FR-006", "SIM-1"})
    @Test
    void sameGeneratorStateGivesSameValue() {
        Distribution d = new Distribution.Exponential(50);
        assertThat(Sampler.sampleMicros(d, new SplittableRandom(9)))
                .isEqualTo(Sampler.sampleMicros(d, new SplittableRandom(9)));
    }

    /**
     * The uniform draw is never exactly 0 or 1, so the inverse CDF is always finite.
     */
    @Covers({"FR-004"})
    @Test
    void uniformIsStrictlyInsideTheOpenUnitInterval() {
        assertThat(Sampler.uniform(new Scripted(0L))).isGreaterThan(0.0).isEqualTo(uniform(0));
        assertThat(Sampler.uniform(new Scripted(-1L))).isLessThan(1.0).isEqualTo(uniform((1L << 53) - 1));
    }
}
