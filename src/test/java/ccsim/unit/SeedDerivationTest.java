package ccsim.unit;

import static org.assertj.core.api.Assertions.assertThat;

import ccsim.random.SeedDerivation;
import ccsim.testing.Covers;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class SeedDerivationTest {

    private static final long[] STREAMS = {
        SeedDerivation.PATIENCE_STREAM,
        SeedDerivation.COMPLEXITY_STREAM,
        SeedDerivation.ALERT_TIME_STREAM,
        SeedDerivation.WRAP_UP_TIME_STREAM,
    };

    /**
     * The seed of a Replication depends only on the base seed and the Replication index, so a Replication
     * can be rerun on its own and gives the same result.
     */
    @Covers({"FR-005", "FR-006", "SIM-1"})
    @Test
    void replicationSeedIsPureFunctionOfBaseSeedAndIndex() {
        assertThat(SeedDerivation.replicationSeed(42L, 7)).isEqualTo(SeedDerivation.replicationSeed(42L, 7));
        assertThat(SeedDerivation.replicationSeed(0L, 0)).isEqualTo(SeedDerivation.replicationSeed(0L, 0));
    }

    /**
     * Two Replications of the same Ensemble get different seeds, so they are not copies of each other.
     */
    @Covers({"FR-005", "FR-008"})
    @Test
    void differentIndicesGiveDifferentSeeds() {
        assertThat(SeedDerivation.replicationSeed(42L, 1)).isNotEqualTo(SeedDerivation.replicationSeed(42L, 2));
    }

    /**
     * Two Ensembles with different base seeds get different seeds for the same Replication index.
     */
    @Covers({"FR-005"})
    @Test
    void differentBaseSeedsGiveDifferentSeeds() {
        assertThat(SeedDerivation.replicationSeed(1L, 1)).isNotEqualTo(SeedDerivation.replicationSeed(2L, 1));
    }

    /**
     * Across 20 base seeds and 500 Replication indices, no two Replications get the same seed.
     */
    @Covers({"FR-005", "FR-008"})
    @Test
    void noReplicationSeedCollisionsAcrossASample() {
        Set<Long> seen = new HashSet<>();
        for (long base = 0; base < 20; base++) {
            for (int index = 1; index <= 500; index++) {
                assertThat(seen.add(SeedDerivation.replicationSeed(base, index)))
                        .as("collision at base %d index %d", base, index)
                        .isTrue();
            }
        }
    }

    /**
     * The seed of a named random stream depends only on the Replication seed and the stream, so the same
     * Replication always draws the same numbers.
     */
    @Covers({"FR-006", "SIM-1", "SIM-2", "FR-007"})
    @Test
    void streamSeedIsPureFunctionOfReplicationSeedAndStream() {
        long seed = SeedDerivation.replicationSeed(42L, 3);
        for (long stream : STREAMS) {
            assertThat(SeedDerivation.streamSeed(seed, stream)).isEqualTo(SeedDerivation.streamSeed(seed, stream));
        }
        assertThat(SeedDerivation.streamSeed(seed, SeedDerivation.arrivalStream(5)))
                .isEqualTo(SeedDerivation.streamSeed(seed, SeedDerivation.arrivalStream(5)));
    }

    /**
     * The stream identifiers (per-Interval arrivals, and one stream per Call attribute) are all different,
     * so no two uses of randomness share a stream.
     */
    @Covers({"FR-016", "FR-007"})
    @Test
    void streamIdentifiersAreDistinct() {
        Set<Long> ids = new HashSet<>();
        for (long stream : STREAMS) {
            assertThat(ids.add(stream)).isTrue();
        }
        for (int interval = 0; interval < 96; interval++) {
            assertThat(ids.add(SeedDerivation.arrivalStream(interval)))
                    .as("arrival stream %d collides", interval)
                    .isTrue();
        }
    }

    /**
     * Within one Replication, every stream gets a different seed, so Call attributes and arrivals are
     * independent of each other.
     */
    @Covers({"FR-016", "FR-007"})
    @Test
    void streamSeedsWithinAReplicationAreDistinct() {
        long seed = SeedDerivation.replicationSeed(42L, 1);
        Set<Long> seen = new HashSet<>();
        for (long stream : STREAMS) {
            assertThat(seen.add(SeedDerivation.streamSeed(seed, stream))).isTrue();
        }
        for (int interval = 0; interval < 96; interval++) {
            assertThat(seen.add(SeedDerivation.streamSeed(seed, SeedDerivation.arrivalStream(interval)))).isTrue();
        }
    }

    /**
     * Across 200 Replications and all streams, no two streams get the same seed, so Replications are
     * independent of each other.
     */
    @Covers({"FR-008", "FR-016"})
    @Test
    void noStreamSeedCollisionsAcrossReplicationsAndStreams() {
        Set<Long> seen = new HashSet<>();
        int expected = 0;
        for (int index = 1; index <= 200; index++) {
            long seed = SeedDerivation.replicationSeed(42L, index);
            for (long stream : STREAMS) {
                seen.add(SeedDerivation.streamSeed(seed, stream));
                expected++;
            }
            for (int interval = 0; interval < 96; interval++) {
                seen.add(SeedDerivation.streamSeed(seed, SeedDerivation.arrivalStream(interval)));
                expected++;
            }
        }
        assertThat(seen).hasSize(expected);
    }

    /**
     * The same named stream in two different Replications gets different seeds, so Replications do not
     * repeat each other's Calls.
     */
    @Covers({"FR-008", "FR-005"})
    @Test
    void sameStreamInDifferentReplicationsGivesDifferentSeeds() {
        long a = SeedDerivation.replicationSeed(42L, 1);
        long b = SeedDerivation.replicationSeed(42L, 2);
        assertThat(SeedDerivation.streamSeed(a, SeedDerivation.PATIENCE_STREAM))
                .isNotEqualTo(SeedDerivation.streamSeed(b, SeedDerivation.PATIENCE_STREAM));
    }
}
