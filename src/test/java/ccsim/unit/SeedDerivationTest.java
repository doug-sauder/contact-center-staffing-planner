package ccsim.unit;

import static org.assertj.core.api.Assertions.assertThat;

import ccsim.random.SeedDerivation;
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

    @Test
    void replicationSeedIsPureFunctionOfBaseSeedAndIndex() {
        assertThat(SeedDerivation.replicationSeed(42L, 7)).isEqualTo(SeedDerivation.replicationSeed(42L, 7));
        assertThat(SeedDerivation.replicationSeed(0L, 0)).isEqualTo(SeedDerivation.replicationSeed(0L, 0));
    }

    @Test
    void differentIndicesGiveDifferentSeeds() {
        assertThat(SeedDerivation.replicationSeed(42L, 1)).isNotEqualTo(SeedDerivation.replicationSeed(42L, 2));
    }

    @Test
    void differentBaseSeedsGiveDifferentSeeds() {
        assertThat(SeedDerivation.replicationSeed(1L, 1)).isNotEqualTo(SeedDerivation.replicationSeed(2L, 1));
    }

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

    @Test
    void streamSeedIsPureFunctionOfReplicationSeedAndStream() {
        long seed = SeedDerivation.replicationSeed(42L, 3);
        for (long stream : STREAMS) {
            assertThat(SeedDerivation.streamSeed(seed, stream)).isEqualTo(SeedDerivation.streamSeed(seed, stream));
        }
        assertThat(SeedDerivation.streamSeed(seed, SeedDerivation.arrivalStream(5)))
                .isEqualTo(SeedDerivation.streamSeed(seed, SeedDerivation.arrivalStream(5)));
    }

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

    @Test
    void sameStreamInDifferentReplicationsGivesDifferentSeeds() {
        long a = SeedDerivation.replicationSeed(42L, 1);
        long b = SeedDerivation.replicationSeed(42L, 2);
        assertThat(SeedDerivation.streamSeed(a, SeedDerivation.PATIENCE_STREAM))
                .isNotEqualTo(SeedDerivation.streamSeed(b, SeedDerivation.PATIENCE_STREAM));
    }
}
