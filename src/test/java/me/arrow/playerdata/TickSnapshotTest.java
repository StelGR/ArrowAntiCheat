package me.arrow.playerdata;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;

class TickSnapshotTest {

    @Test
    void startsAtZero() {
        assertEquals(0, TickSnapshot.START.getTick());
        assertEquals(0L, TickSnapshot.START.getCapturedAtMillis());
    }

    @Test
    void nextIncrementsAndStamps() {
        TickSnapshot second = TickSnapshot.START.next(1234L);

        assertEquals(1, second.getTick());
        assertEquals(1234L, second.getCapturedAtMillis());
        assertEquals(2, second.next(2000L).getTick());
    }

    @Test
    void thePreviousInstanceIsNeverModified() {
        TickSnapshot first = TickSnapshot.START.next(100L);
        TickSnapshot second = first.next(200L);

        assertNotSame(first, second);
        assertEquals(1, first.getTick(), "publishing a tick must not mutate the published one");
        assertEquals(100L, first.getCapturedAtMillis());
    }

    @Test
    void countersAreIndependentPerInstance() {
        TickSnapshot a = TickSnapshot.START.next(1L).next(2L);
        TickSnapshot b = TickSnapshot.START.next(3L);

        assertEquals(2, a.getTick());
        assertEquals(1, b.getTick());
    }
}
