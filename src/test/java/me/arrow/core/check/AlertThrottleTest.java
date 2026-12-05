package me.arrow.core.check;

import me.arrow.api.events.AlertBundle;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AlertThrottleTest {

    private static AlertBundle.Entry entry(String check, String type) {
        return new AlertBundle.Entry(check, type, "", "", "", CheckCategory.MOVEMENT, 1, 20, false);
    }

    private static List<AlertBundle.Entry> bundle(AlertBundle.Entry... entries) {
        return Arrays.asList(entries);
    }

    @Test
    void theSameCheckIsHeldBackUntilItsCooldownEnds() {
        AlertThrottle throttle = new AlertThrottle(1000L, 10);

        assertEquals(1, throttle.admit(bundle(entry("Fly", "A")), 0L).size());
        assertEquals(0, throttle.admit(bundle(entry("Fly", "A")), 999L).size());
        assertEquals(1, throttle.admit(bundle(entry("Fly", "A")), 1000L).size());
    }

    @Test
    void subChecksOfOneCheckHaveTheirOwnCooldown() {
        AlertThrottle throttle = new AlertThrottle(1000L, 10);

        assertEquals(1, throttle.admit(bundle(entry("Fly", "A")), 0L).size());
        assertEquals(1, throttle.admit(bundle(entry("Fly", "B")), 10L).size());
        assertEquals(0, throttle.admit(bundle(entry("Fly", "B")), 20L).size());
    }

    @Test
    void onlyTheCooledDownEntriesAreHeldBack() {
        AlertThrottle throttle = new AlertThrottle(1000L, 10);

        throttle.admit(bundle(entry("Fly", "A")), 0L);

        List<AlertBundle.Entry> admitted =
                throttle.admit(bundle(entry("Fly", "A"), entry("Speed", "A")), 100L);

        assertEquals(1, admitted.size());
        assertEquals("Speed", admitted.get(0).getCheckName());
        assertEquals(1, throttle.takeSuppressed());
    }

    @Test
    void thePerPlayerBudgetLimitsBundlesPerSecond() {
        AlertThrottle throttle = new AlertThrottle(0L, 2);

        assertEquals(1, throttle.admit(bundle(entry("Fly", "A")), 0L).size());
        assertEquals(1, throttle.admit(bundle(entry("Speed", "A")), 10L).size());
        assertEquals(0, throttle.admit(bundle(entry("Motion", "A")), 20L).size());
        assertEquals(1, throttle.takeSuppressed());

        assertEquals(1, throttle.admit(bundle(entry("Motion", "A")), 1000L).size());
    }

    @Test
    void aBudgetOfZeroDisablesTheLimit() {
        AlertThrottle throttle = new AlertThrottle(0L, 0);

        for (int i = 0; i < 5; i++) {
            assertEquals(1, throttle.admit(bundle(entry("Fly", "A")), i).size());
        }

        assertEquals(0, throttle.takeSuppressed());
    }

    @Test
    void aCooldownOfZeroDisablesTheLimit() {
        AlertThrottle throttle = new AlertThrottle(0L, 100);

        for (int i = 0; i < 5; i++) {
            assertEquals(1, throttle.admit(bundle(entry("Fly", "A")), 0L).size());
        }
    }

    @Test
    void theSuppressedCountIsTakenOnceAndCleared() {
        AlertThrottle throttle = new AlertThrottle(1000L, 10);

        throttle.admit(bundle(entry("Fly", "A")), 0L);
        throttle.admit(bundle(entry("Fly", "A")), 10L);

        assertEquals(1, throttle.takeSuppressed());
        assertEquals(0, throttle.takeSuppressed());
        assertEquals("Fly (A)", throttle.getLastSuppressedCheck());
    }

    @Test
    void anEmptyBundleIsIgnored() {
        AlertThrottle throttle = new AlertThrottle(1000L, 1);

        assertTrue(throttle.admit(Collections.emptyList(), 0L).isEmpty());
        assertTrue(throttle.admit(null, 0L).isEmpty());
        assertEquals(0, throttle.takeSuppressed());
    }
}
