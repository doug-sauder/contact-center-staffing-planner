package ccsim.unit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ccsim.time.SimTime;
import ccsim.testing.Covers;
import java.time.LocalTime;
import org.junit.jupiter.api.Test;

class SimTimeTest {

    private static final long HOUR_US = 3_600_000_000L;
    private static final long DAY_US = 24 * HOUR_US;

    /**
     * A Simulation Time offset converts to a time of day by adding it to scheduledOpening (opening 08:00,
     * offset 90 minutes is 09:30).
     */
    @Covers({"§8.1", "FR-018"})
    @Test
    void offsetToTimeOfDayAddsOffsetToOpening() {
        LocalTime opening = LocalTime.of(8, 0);
        assertThat(SimTime.timeOfDayMicros(opening, 0)).isEqualTo(8 * HOUR_US);
        assertThat(SimTime.timeOfDayMicros(opening, 90 * 60_000_000L)).isEqualTo(9 * HOUR_US + HOUR_US / 2);
    }

    /**
     * With an overnight Day opening at 22:00, an offset of 4 hours is 02:00 and 2 hours is exactly
     * midnight.
     */
    @Covers({"§8.1", "FR-018"})
    @Test
    void timeOfDayWrapsAtMidnight() {
        LocalTime opening = LocalTime.of(22, 0);
        assertThat(SimTime.timeOfDayMicros(opening, 4 * HOUR_US)).isEqualTo(2 * HOUR_US);
        assertThat(SimTime.timeOfDayMicros(opening, 2 * HOUR_US)).isZero();
    }

    /**
     * When the drain runs past 24 hours, the time of day repeats; the offset, not the time of day,
     * identifies the moment.
     */
    @Covers({"§8.1", "FR-018", "FR-009"})
    @Test
    void timeOfDayRepeatsWhenDrainRunsPastTwentyFourHours() {
        LocalTime opening = LocalTime.of(8, 0);
        assertThat(SimTime.timeOfDayMicros(opening, DAY_US + HOUR_US)).isEqualTo(9 * HOUR_US);
    }

    /**
     * A scheduled time of day converts to the time elapsed since scheduledOpening (opening 08:00, 12:30 is
     * 4.5 hours; 08:00 is zero).
     */
    @Covers({"§8.1"})
    @Test
    void timeOfDayToOffsetIsDistanceAfterOpeningModuloDay() {
        LocalTime opening = LocalTime.of(8, 0);
        assertThat(SimTime.offsetMicros(opening, LocalTime.of(8, 0))).isZero();
        assertThat(SimTime.offsetMicros(opening, LocalTime.of(12, 30))).isEqualTo(4 * HOUR_US + HOUR_US / 2);
    }

    /**
     * In a Day opening at 22:00, a scheduled 02:00 is the first 02:00 at or after opening (4 hours), and
     * 21:59 is just under 24 hours.
     */
    @Covers({"§8.1"})
    @Test
    void overnightTimeEarlierOnTheClockFallsAfterMidnight() {
        LocalTime opening = LocalTime.of(22, 0);
        assertThat(SimTime.offsetMicros(opening, LocalTime.of(2, 0))).isEqualTo(4 * HOUR_US);
        assertThat(SimTime.offsetMicros(opening, LocalTime.of(21, 59))).isEqualTo(DAY_US - 60_000_000L);
    }

    /**
     * A shift start equal to scheduledOpening has offset zero (a start time never reads as 24 hours).
     */
    @Covers({"§8.1"})
    @Test
    void startTimeEqualToOpeningIsOffsetZero() {
        assertThat(SimTime.offsetMicros(LocalTime.of(22, 0), LocalTime.of(22, 0))).isZero();
    }

    /**
     * For a shift end or scheduledClosing, a time of day equal to scheduledOpening reads as 24 hours, not
     * zero.
     */
    @Covers({"§8.1"})
    @Test
    void endTimeEqualToOpeningReadsAsTwentyFourHours() {
        LocalTime opening = LocalTime.of(8, 0);
        assertThat(SimTime.endOffsetMicros(opening, LocalTime.of(8, 0))).isEqualTo(DAY_US);
    }

    /**
     * An end time other than the opening time converts the same way as a start time (opening 22:00, 06:00
     * is 8 hours).
     */
    @Covers({"§8.1"})
    @Test
    void endTimeOtherThanOpeningMatchesStartConversion() {
        LocalTime opening = LocalTime.of(22, 0);
        assertThat(SimTime.endOffsetMicros(opening, LocalTime.of(6, 0))).isEqualTo(8 * HOUR_US);
        assertThat(SimTime.endOffsetMicros(opening, LocalTime.of(23, 0))).isEqualTo(HOUR_US);
    }

    /**
     * Times of day with microsecond precision convert exactly in both directions, with no rounding.
     */
    @Covers({"§8.1", "FR-018"})
    @Test
    void wholeMicrosecondTimesConvertExactly() {
        LocalTime opening = LocalTime.of(8, 0, 0, 1_000);
        LocalTime t = LocalTime.of(8, 0, 1, 2_000);
        assertThat(SimTime.offsetMicros(opening, t)).isEqualTo(1_000_001L);
        assertThat(SimTime.timeOfDayMicros(opening, 1_000_001L)).isEqualTo(8 * HOUR_US + 1_000_002L);
    }

    /**
     * A scheduled time that is not a whole number of microseconds is refused, and isWholeMicrosecond tells
     * the validator which times qualify.
     */
    @Covers({"FR-003", "§8.1"})
    @Test
    void timeWithSubMicrosecondPartIsRejected() {
        LocalTime opening = LocalTime.of(8, 0);
        LocalTime t = LocalTime.of(9, 0, 0, 1_500);
        assertThatThrownBy(() -> SimTime.offsetMicros(opening, t)).isInstanceOf(IllegalArgumentException.class);
        assertThat(SimTime.isWholeMicrosecond(t)).isFalse();
        assertThat(SimTime.isWholeMicrosecond(LocalTime.of(9, 0, 0, 2_000))).isTrue();
    }

    /**
     * Converting a time of day to an offset and back returns the original time.
     */
    @Covers({"§8.1", "FR-018"})
    @Test
    void offsetAndTimeOfDayRoundTrip() {
        LocalTime opening = LocalTime.of(22, 0);
        LocalTime t = LocalTime.of(3, 15, 30);
        long offset = SimTime.offsetMicros(opening, t);
        assertThat(SimTime.timeOfDayMicros(opening, offset)).isEqualTo(t.toNanoOfDay() / 1_000L);
    }
}
