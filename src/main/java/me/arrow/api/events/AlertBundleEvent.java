package me.arrow.api.events;

import lombok.Getter;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.NotNull;

/**
 * Fired once per packet with every check that flagged during it.
 *
 * <p>Cancelling the bundle suppresses the alert, like cancelling
 * {@link AnticheatViolationEvent} suppressed a single check's alert.</p>
 */
public class AlertBundleEvent extends Event implements Cancellable {

    private static final HandlerList handlers = new HandlerList();

    @Getter
    private final AlertBundle bundle;

    private boolean cancel = false;

    public AlertBundleEvent(AlertBundle bundle) {
        super(true);
        this.bundle = bundle;
    }

    @Override
    public boolean isCancelled() {
        return this.cancel;
    }

    @Override
    public void setCancelled(boolean cancel) {
        this.cancel = cancel;
    }

    public static HandlerList getHandlerList() {
        return handlers;
    }

    @Override
    public @NotNull HandlerList getHandlers() {
        return handlers;
    }
}
