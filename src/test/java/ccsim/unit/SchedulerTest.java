package ccsim.unit;

import static org.assertj.core.api.Assertions.assertThat;

import ccsim.engine.Scheduler;
import ccsim.testing.Covers;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class SchedulerTest {

    private static List<String> drain(Scheduler<String> scheduler) {
        List<String> order = new ArrayList<>();
        Scheduler.Entry<String> entry;
        while ((entry = scheduler.pop()) != null) {
            order.add(entry.payload());
        }
        return order;
    }

    /**
     * An empty scheduler returns nothing and reports that it is empty.
     */
    @Covers({"ORD-1"})
    @Test
    void emptySchedulerPopsNull() {
        Scheduler<String> scheduler = new Scheduler<>();
        assertThat(scheduler.pop()).isNull();
        assertThat(scheduler.isEmpty()).isTrue();
    }

    /**
     * Events come out in order of Simulation Time, whatever order they were scheduled in.
     */
    @Covers({"ORD-1", "FR-014"})
    @Test
    void popsInTimeOrder() {
        Scheduler<String> s = new Scheduler<>();
        s.schedule(300, 1, 0, "c");
        s.schedule(100, 1, 0, "a");
        s.schedule(200, 1, 0, "b");
        assertThat(drain(s)).containsExactly("a", "b", "c");
    }

    /**
     * Events at the same instant come out in class order (release, wrap-up, routing, then arrival), so an
     * arrival never overtakes an Agent becoming available.
     */
    @Covers({"ORD-2", "ORD-3", "FR-014"})
    @Test
    void sameTimeOrdersByClass() {
        Scheduler<String> s = new Scheduler<>();
        s.schedule(100, 7, 0, "arrival");
        s.schedule(100, 1, 0, "release");
        s.schedule(100, 5, 0, "settle");
        s.schedule(100, 3, 0, "wrapup");
        assertThat(drain(s)).containsExactly("release", "wrapup", "settle", "arrival");
    }

    /**
     * Time takes precedence over class: a class 7 Event at an earlier instant comes before a class 1 Event
     * at a later one.
     */
    @Covers({"ORD-1", "ORD-2"})
    @Test
    void timeBeatsClass() {
        Scheduler<String> s = new Scheduler<>();
        s.schedule(200, 1, 0, "later-class1");
        s.schedule(100, 7, 0, "earlier-class7");
        assertThat(drain(s)).containsExactly("earlier-class7", "later-class1");
    }

    /**
     * Events in the same class at the same instant come out in order of the tiebreak (Agent identity or
     * Call arrival index).
     */
    @Covers({"ORD-4", "FR-014"})
    @Test
    void sameTimeAndClassOrdersByTiebreak() {
        Scheduler<String> s = new Scheduler<>();
        s.schedule(100, 4, 30, "agent30");
        s.schedule(100, 4, 10, "agent10");
        s.schedule(100, 4, 20, "agent20");
        assertThat(drain(s)).containsExactly("agent10", "agent20", "agent30");
    }

    /**
     * Events with identical time, class, and tiebreak come out in the order they were scheduled, with no
     * random choice.
     */
    @Covers({"ORD-4", "SIM-1"})
    @Test
    void equalKeysKeepInsertionOrder() {
        Scheduler<String> s = new Scheduler<>();
        s.schedule(100, 4, 5, "first");
        s.schedule(100, 4, 5, "second");
        s.schedule(100, 4, 5, "third");
        assertThat(drain(s)).containsExactly("first", "second", "third");
    }

    /**
     * Insertion order for equal keys holds for 500 Events, not only a handful.
     */
    @Covers({"ORD-4", "SIM-1"})
    @Test
    void insertionOrderHoldsForManyEqualKeys() {
        Scheduler<Integer> s = new Scheduler<>();
        for (int i = 0; i < 500; i++) {
            s.schedule(10, 2, 0, i);
        }
        for (int i = 0; i < 500; i++) {
            assertThat(s.pop().payload()).isEqualTo(i);
        }
    }

    /**
     * A popped entry reports its time, class, tiebreak, and payload.
     */
    @Covers(internal = "accessor check for the scheduler entry used by the ordering rules (ORD-1, ORD-2, ORD-4)")
    @Test
    void entryExposesItsKey() {
        Scheduler<String> s = new Scheduler<>();
        s.schedule(1_500_000L, 4, 9, "x");
        Scheduler.Entry<String> e = s.pop();
        assertThat(e.time()).isEqualTo(1_500_000L);
        assertThat(e.entryClass()).isEqualTo(4);
        assertThat(e.tiebreak()).isEqualTo(9);
        assertThat(e.payload()).isEqualTo("x");
    }

    /**
     * A cancelled Event is never returned, and the Events around it are unaffected.
     */
    @Covers({"ORD-6", "FR-015"})
    @Test
    void cancelledEntriesAreSkippedAndNeverReturned() {
        Scheduler<String> s = new Scheduler<>();
        s.schedule(100, 1, 0, "keep1");
        Scheduler.Handle doomed = s.schedule(150, 1, 0, "cancelled");
        s.schedule(200, 1, 0, "keep2");
        doomed.cancel();
        assertThat(drain(s)).containsExactly("keep1", "keep2");
    }

    /**
     * Cancelling the earliest Event makes the next one come out first.
     */
    @Covers({"ORD-6", "FR-015"})
    @Test
    void cancellingTheEarliestEntryExposesTheNext() {
        Scheduler<String> s = new Scheduler<>();
        Scheduler.Handle first = s.schedule(100, 1, 0, "first");
        s.schedule(200, 1, 0, "second");
        first.cancel();
        assertThat(s.pop().payload()).isEqualTo("second");
        assertThat(s.pop()).isNull();
    }

    /**
     * When every pending Event has been cancelled, the scheduler is empty, so a void Event cannot keep a
     * Replication running.
     */
    @Covers({"ORD-6", "FR-015", "FR-009"})
    @Test
    void schedulerWithOnlyCancelledEntriesIsEmpty() {
        Scheduler<String> s = new Scheduler<>();
        s.schedule(100, 1, 0, "a").cancel();
        s.schedule(200, 1, 0, "b").cancel();
        assertThat(s.pop()).isNull();
        assertThat(s.isEmpty()).isTrue();
    }

    /**
     * Cancelling an Event that has already been processed changes nothing.
     */
    @Covers({"ORD-6", "FR-015"})
    @Test
    void cancellingAfterPopIsANoOp() {
        Scheduler<String> s = new Scheduler<>();
        Scheduler.Handle popped = s.schedule(100, 1, 0, "popped");
        s.schedule(200, 1, 0, "other");
        assertThat(s.pop().payload()).isEqualTo("popped");
        popped.cancel();
        popped.cancel();
        assertThat(s.pop().payload()).isEqualTo("other");
        assertThat(s.pop()).isNull();
    }

    /**
     * Cancelling the same Event twice does not remove any other Event.
     */
    @Covers({"ORD-6", "FR-015"})
    @Test
    void cancellingTwiceDoesNotAffectOtherEntries() {
        Scheduler<String> s = new Scheduler<>();
        Scheduler.Handle h = s.schedule(100, 1, 0, "gone");
        s.schedule(100, 1, 0, "stays");
        h.cancel();
        h.cancel();
        assertThat(drain(s)).containsExactly("stays");
    }

    /**
     * An Event scheduled while others are being processed is ordered correctly among those still pending,
     * including one at the current instant.
     */
    @Covers({"ORD-1", "ORD-2", "FR-014"})
    @Test
    void entryScheduledDuringProcessingIsOrderedWithTheRest() {
        Scheduler<String> s = new Scheduler<>();
        s.schedule(100, 7, 0, "arrival");
        s.schedule(300, 7, 0, "late");
        assertThat(s.pop().payload()).isEqualTo("arrival");
        s.schedule(100, 5, 0, "settle-same-instant");
        s.schedule(200, 1, 0, "between");
        assertThat(drain(s)).containsExactly("settle-same-instant", "between", "late");
    }
}
