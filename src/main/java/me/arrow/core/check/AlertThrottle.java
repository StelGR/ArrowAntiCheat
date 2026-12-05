package me.arrow.core.check;

import me.arrow.api.events.AlertBundle;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Decides which flagged check bundles may actually reach staff.
 *
 * <p>A cheat that flags every packet still produces one bundle per packet, so a
 * single per-player token bucket (refilling at {@code bundlesPerWindow} tokens
 * per second) caps how many bundles can be alerted. A bundle either consumes
 * one token and is admitted in full, or is held back entirely; individual
 * checks are no longer cooled down separately.</p>
 *
 * <p>Nothing is lost silently: every held-back bundle's entries are counted so
 * the packet can report them. Violation levels are untouched, because checks
 * count the flag before it ever reaches this class, so punishments still
 * happen.</p>
 *
 * <p>One instance belongs to one profile and is only used from that profile's
 * packet thread, so it needs no synchronization.</p>
 */
public final class AlertThrottle {

    // ── Constants ────────────────────────────────────────────────────────

    private static final long WINDOW_MILLIS = 1_000L;

    // ── State ────────────────────────────────────────────────────────────

    private final int capacity; // max tokens; 0 disables the limit

    private int tokens;
    private long lastRefillMillis;
    private int suppressed;
    private String lastSuppressedCheck;

    public AlertThrottle(int bundlesPerWindow) {
        this.capacity = Math.max(0, bundlesPerWindow);
        this.tokens = this.capacity;
        this.lastRefillMillis = -1L;
    }

    /** Backwards-friendly constructor ignoring the removed per-check cooldown. */
    public AlertThrottle(long ignoredCheckCooldownMillis, int bundlesPerWindow) {
        this(bundlesPerWindow);
    }

    // ── Admission ────────────────────────────────────────────────────────

    /**
     * Returns the entries that may be alerted now, in their original order.
     *
     * <p>The whole bundle takes one token when the bucket has one; otherwise
     * every entry is held back and counted as suppressed.</p>
     */
    public List<AlertBundle.Entry> admit(List<AlertBundle.Entry> entries, long nowMillis) {

        if (entries == null || entries.isEmpty()) return Collections.emptyList();

        if (this.capacity <= 0) return new ArrayList<>(entries);

        this.refill(nowMillis);

        if (this.tokens >= 1) {
            this.tokens--;
            return new ArrayList<>(entries);
        }

        for (AlertBundle.Entry entry : entries) {
            this.suppressed++;
            this.lastSuppressedCheck = entry.getDisplayName();
        }

        return Collections.emptyList();
    }

    // ── Refill ───────────────────────────────────────────────────────────

    private void refill(long nowMillis) {

        if (this.lastRefillMillis < 0L) {
            this.lastRefillMillis = nowMillis;
            return;
        }

        long elapsed = nowMillis - this.lastRefillMillis;

        if (elapsed <= 0L) return;

        int add = (int) ((elapsed * (long) this.capacity) / WINDOW_MILLIS);

        if (add > 0) {
            this.tokens = Math.min(this.capacity, this.tokens + add);
            this.lastRefillMillis = nowMillis;
        }
    }

    // ── Reporting ────────────────────────────────────────────────────────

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
