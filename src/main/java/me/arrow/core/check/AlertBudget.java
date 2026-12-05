package me.arrow.core.check;

/**
 * Counts the checks a packet may put into its alert bundle, and remembers the
 * ones dropped once the budget is spent.
 *
 * <p>The cap bounds the work a single packet can cause. Dropped checks are
 * counted here so the packet can report them instead of losing them silently.</p>
 */
public final class AlertBudget {

    // ── State ────────────────────────────────────────────────────────────

    private final int limit;

    private int recorded;
    private int dropped;
    private String lastDropped;

    public AlertBudget(int limit) {
        this.limit = Math.max(1, limit);
    }

    // ── Slot reservation ────────────────────────────────────────────────

    /** Reserves one slot for a check, or counts it as dropped when the budget is spent. */
    public boolean tryRecord(String checkName) {

        if (this.recorded >= this.limit) {
            this.dropped++;
            this.lastDropped = checkName;

            return false;
        }

        this.recorded++;

        return true;
    }

    // ── Reporting ────────────────────────────────────────────────────────

    public String getLastDropped() {
        return this.lastDropped;
    }

    /** Returns the dropped count and clears it, so it is reported exactly once. */
    public int takeDropped() {

        int dropped = this.dropped;

        this.dropped = 0;

        return dropped;
    }

    public void reset() {
        this.recorded = 0;
        this.dropped = 0;
        this.lastDropped = null;
    }
}
