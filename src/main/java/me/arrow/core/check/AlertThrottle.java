package me.arrow.core.check;

import me.arrow.api.events.AlertBundle;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Decides which flagged checks may actually reach staff.
 *
 * <p>Bundling groups the checks of one packet, but a cheat that flags every
 * packet still produces one bundle per packet. Two limits run here: a per-check
 * cooldown, so one check alerts at most once per window, and a per-player budget
 * of bundles per second, so a cheat failing many different checks cannot flood
 * either.</p>
 *
 * <p>Nothing is lost silently: everything held back is counted so the packet can
 * report it. Violation levels are untouched, because checks count the flag before
 * it ever reaches this class, so punishments still happen.</p>
 *
 * <p>One instance belongs to one profile and is only used from that profile's
 * packet thread, so it needs no synchronization.</p>
 */
public final class AlertThrottle {

    private static final long WINDOW_MILLIS = 1_000L;

    private final long checkCooldownMillis;
    private final int bundlesPerWindow;

    private final Map<String, Long> lastAlertAt = new HashMap<>();

    private long windowStartMillis = -1L;
    private int bundlesInWindow;
    private int suppressed;
    private String lastSuppressedCheck;

    public AlertThrottle(long checkCooldownMillis, int bundlesPerWindow) {
        this.checkCooldownMillis = Math.max(0L, checkCooldownMillis);
        this.bundlesPerWindow = Math.max(0, bundlesPerWindow);
    }

    /**
     * Returns the entries that may be alerted now, in their original order.
     *
     * <p>Checks still inside their cooldown are held back, and the remaining
     * entries are dropped while the per-player budget is spent; both cases are
     * counted as suppressed. Accepted entries record their cooldown and take one
     * slot of the budget.</p>
     */
    public List<AlertBundle.Entry> admit(List<AlertBundle.Entry> entries, long nowMillis) {

        if (entries == null || entries.isEmpty()) return Collections.emptyList();

        final List<AlertBundle.Entry> allowed = new ArrayList<>(entries.size());

        for (AlertBundle.Entry entry : entries) {

            if (this.isCoolingDown(entry, nowMillis)) {
                this.suppress(entry);
                continue;
            }

            allowed.add(entry);
        }

        if (allowed.isEmpty()) return allowed;

        if (!this.hasBudget(nowMillis)) {
            for (AlertBundle.Entry entry : allowed) this.suppress(entry);

            return Collections.emptyList();
        }

        this.bundlesInWindow++;

        for (AlertBundle.Entry entry : allowed) {
            this.lastAlertAt.put(entry.getDisplayName(), nowMillis);
        }

        return allowed;
    }

    private boolean isCoolingDown(AlertBundle.Entry entry, long nowMillis) {

        if (this.checkCooldownMillis == 0L) return false;

        final Long lastAlert = this.lastAlertAt.get(entry.getDisplayName());

        return lastAlert != null && nowMillis - lastAlert < this.checkCooldownMillis;
    }

    /** Rolls the one second window and reports whether another bundle fits. */
    private boolean hasBudget(long nowMillis) {

        if (this.bundlesPerWindow == 0) return true;

        if (this.windowStartMillis < 0L || nowMillis - this.windowStartMillis >= WINDOW_MILLIS) {
            this.windowStartMillis = nowMillis;
            this.bundlesInWindow = 0;
        }

        return this.bundlesInWindow < this.bundlesPerWindow;
    }

    private void suppress(AlertBundle.Entry entry) {
        this.suppressed++;
        this.lastSuppressedCheck = entry.getDisplayName();
    }

    /** Returns the held-back count and clears it, so it is reported exactly once. */
    public int takeSuppressed() {

        final int held = this.suppressed;

        this.suppressed = 0;

        return held;
    }

    public String getLastSuppressedCheck() {
        return this.lastSuppressedCheck;
    }
}
