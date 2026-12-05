package me.arrow.playerdata;

import lombok.Getter;

/**
 * An immutable view of a profile's per-tick state.
 *
 * <p>{@link me.arrow.tasks.TickTask} runs on the main server thread while the
 * checks run on the connection's packet thread. Rather than incrementing a
 * field that the packet thread reads, the tick task publishes a new instance
 * through a volatile field, so a reader always sees one complete tick and the
 * write is guaranteed to be visible. Instances are never modified.</p>
 */
@Getter
public final class TickSnapshot {

    // ── Constants ────────────────────────────────────────────────────────

    /** The state before the first tick. */
    public static final TickSnapshot START = new TickSnapshot(0, 0L);

    // ── State ────────────────────────────────────────────────────────────

    private final int tick;
    private final long capturedAtMillis;

    private TickSnapshot(int tick, long capturedAtMillis) {
        this.tick = tick;
        this.capturedAtMillis = capturedAtMillis;
    }

    // ── Tick advance ─────────────────────────────────────────────────────

    /** The state for the following tick. This instance is left untouched. */
    public TickSnapshot next(long capturedAtMillis) {
        return new TickSnapshot(this.tick + 1, capturedAtMillis);
    }
}
