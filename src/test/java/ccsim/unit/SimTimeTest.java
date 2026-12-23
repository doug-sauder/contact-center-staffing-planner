package ccsim.unit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ccsim.time.SimTime;
import java.time.LocalTime;
import org.junit.jupiter.api.Test;

class SimTimeTest {

    private static final long HOUR_US = 3_600_000_000L;
    private static final long DAY_US = 24 * HOUR_US;

    @Test
    void offsetToTimeOfDayAddsOffsetToOpening() {
        LocalTime opening = LocalTime.of(8, 0);
        assertThat(SimTime.timeOfDayMicros(opening, 0)).isEqualTo(8 * HOUR_US);
        assertThat(SimTime.timeOfDayMicros(opening, 90 * 60_000_000L)).isEqualTo(9 * HOUR_US + HOUR_US / 2);
    }

    @Test
    void timeOfDayWrapsAtMidnight() {
        LocalTime opening = LocalTime.of(22, 0);
        assertThat(SimTime.timeOfDayMicros(opening, 4 * HOUR_US)).isEqualTo(2 * HOUR_US);
        assertThat(SimTime.timeOfDayMicros(opening, 2 * HOUR_US)).isZero();
    }

    @Test
    void timeOfDayRepeatsWhenDrainRunsPastTwentyFourHours() {
        LocalTime opening = LocalTime.of(8, 0);
        assertThat(SimTime.timeOfDayMicros(opening, DAY_US + HOUR_US)).isEqualTo(9 * HOUR_US);
    }

    @Test
    void timeOfDayToOffsetIsDistanceAfterOpeningModuloDay() {
        LocalTime opening = LocalTime.of(8, 0);
        assertThat(SimTime.offsetMicros(opening, LocalTime.of(8, 0))).isZero();
        assertThat(SimTime.offsetMicros(opening, LocalTime.of(12, 30))).isEqualTo(4 * HOUR_US + HOUR_US / 2);
    }

    @Test
    void overnightTimeEarlierOnTheClockFallsAfterMidnight() {
        LocalTime opening = LocalTime.of(22, 0);
        assertThat(SimTime.offsetMicros(opening, LocalTime.of(2, 0))).isEqualTo(4 * HOUR_US);
        assertThat(SimTime.offsetMicros(opening, LocalTime.of(21, 59))).isEqualTo(DAY_US - 60_000_000L);
    }

    @Test
    void startTimeEqualToOpeningIsOffsetZero() {
        assertThat(SimTime.offsetMicros(LocalTime.of(22, 0), LocalTime.of(22, 0))).isZero();
    }

    @Test
    void endTimeEqualToOpeningReadsAsTwentyFourHours() {
        LocalTime opening = LocalTime.of(8, 0);
        assertThat(SimTime.endOffsetMicros(opening, LocalTime.of(8, 0))).isEqualTo(DAY_US);
    }

    @Test
    void endTimeOtherThanOpeningMatchesStartConversion() {
        LocalTime opening = LocalTime.of(22, 0);
        assertThat(SimTime.endOffsetMicros(opening, LocalTime.of(6, 0))).isEqualTo(8 * HOUR_US);
        assertThat(SimTime.endOffsetMicros(opening, LocalTime.of(23, 0))).isEqualTo(HOUR_US);
    }

    @Test
    void wholeMicrosecondTimesConvertExactly() {
        LocalTime opening = LocalTime.of(8, 0, 0, 1_000);
        LocalTime t = LocalTime.of(8, 0, 1, 2_000);
        assertThat(SimTime.offsetMicros(opening, t)).isEqualTo(1_000_001L);
        assertThat(SimTime.timeOfDayMicros(opening, 1_000_001L)).isEqualTo(8 * HOUR_US + 1_000_002L);
    }

    @Test
    void timeWithSubMicrosecondPartIsRejected() {
        LocalTime opening = LocalTime.of(8, 0);
        LocalTime t = LocalTime.of(9, 0, 0, 1_500);
        assertThatThrownBy(() -> SimTime.offsetMicros(opening, t)).isInstanceOf(IllegalArgumentException.class);
        assertThat(SimTime.isWholeMicrosecond(t)).isFalse();
        assertThat(SimTime.isWholeMicrosecond(LocalTime.of(9, 0, 0, 2_000))).isTrue();
    }

    @Test
    void offsetAndTimeOfDayRoundTrip() {
        LocalTime opening = LocalTime.of(22, 0);
        LocalTime t = LocalTime.of(3, 15, 30);
        long offset = SimTime.offsetMicros(opening, t);
        assertThat(SimTime.timeOfDayMicros(opening, offset)).isEqualTo(t.toNanoOfDay() / 1_000L);
    }
}
