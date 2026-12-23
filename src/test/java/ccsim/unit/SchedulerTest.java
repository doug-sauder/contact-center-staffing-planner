package ccsim.unit;

import static org.assertj.core.api.Assertions.assertThat;

import ccsim.engine.Scheduler;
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

    @Test
    void emptySchedulerPopsNull() {
        Scheduler<String> scheduler = new Scheduler<>();
        assertThat(scheduler.pop()).isNull();
        assertThat(scheduler.isEmpty()).isTrue();
    }

    @Test
    void popsInTimeOrder() {
        Scheduler<String> s = new Scheduler<>();
        s.schedule(300, 1, 0, "c");
        s.schedule(100, 1, 0, "a");
        s.schedule(200, 1, 0, "b");
        assertThat(drain(s)).containsExactly("a", "b", "c");
    }

    @Test
    void sameTimeOrdersByClass() {
        Scheduler<String> s = new Scheduler<>();
        s.schedule(100, 7, 0, "arrival");
        s.schedule(100, 1, 0, "release");
        s.schedule(100, 5, 0, "settle");
        s.schedule(100, 3, 0, "wrapup");
        assertThat(drain(s)).containsExactly("release", "wrapup", "settle", "arrival");
    }

    @Test
    void timeBeatsClass() {
        Scheduler<String> s = new Scheduler<>();
        s.schedule(200, 1, 0, "later-class1");
        s.schedule(100, 7, 0, "earlier-class7");
        assertThat(drain(s)).containsExactly("earlier-class7", "later-class1");
    }

    @Test
    void sameTimeAndClassOrdersByTiebreak() {
        Scheduler<String> s = new Scheduler<>();
        s.schedule(100, 4, 30, "agent30");
        s.schedule(100, 4, 10, "agent10");
        s.schedule(100, 4, 20, "agent20");
        assertThat(drain(s)).containsExactly("agent10", "agent20", "agent30");
    }

    @Test
    void equalKeysKeepInsertionOrder() {
        Scheduler<String> s = new Scheduler<>();
        s.schedule(100, 4, 5, "first");
        s.schedule(100, 4, 5, "second");
        s.schedule(100, 4, 5, "third");
        assertThat(drain(s)).containsExactly("first", "second", "third");
    }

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

    @Test
    void cancelledEntriesAreSkippedAndNeverReturned() {
        Scheduler<String> s = new Scheduler<>();
        s.schedule(100, 1, 0, "keep1");
        Scheduler.Handle doomed = s.schedule(150, 1, 0, "cancelled");
        s.schedule(200, 1, 0, "keep2");
        doomed.cancel();
        assertThat(drain(s)).containsExactly("keep1", "keep2");
    }

    @Test
    void cancellingTheEarliestEntryExposesTheNext() {
        Scheduler<String> s = new Scheduler<>();
        Scheduler.Handle first = s.schedule(100, 1, 0, "first");
        s.schedule(200, 1, 0, "second");
        first.cancel();
        assertThat(s.pop().payload()).isEqualTo("second");
        assertThat(s.pop()).isNull();
    }

    @Test
    void schedulerWithOnlyCancelledEntriesIsEmpty() {
        Scheduler<String> s = new Scheduler<>();
        s.schedule(100, 1, 0, "a").cancel();
        s.schedule(200, 1, 0, "b").cancel();
        assertThat(s.pop()).isNull();
        assertThat(s.isEmpty()).isTrue();
    }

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

    @Test
    void cancellingTwiceDoesNotAffectOtherEntries() {
        Scheduler<String> s = new Scheduler<>();
        Scheduler.Handle h = s.schedule(100, 1, 0, "gone");
        s.schedule(100, 1, 0, "stays");
        h.cancel();
        h.cancel();
        assertThat(drain(s)).containsExactly("stays");
    }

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
