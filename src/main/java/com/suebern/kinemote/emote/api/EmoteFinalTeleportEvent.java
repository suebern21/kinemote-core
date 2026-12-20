package com.suebern.kinemote.emote.api;

import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;
import org.jetbrains.annotations.NotNull;

/**
 * An emote that ends where its model ended asks to move the player there. Cancel it, or let a protection plugin cancel the
 * matching teleport, and the player returns to where the emote began.
 */
public final class EmoteFinalTeleportEvent extends PlayerEvent implements Cancellable {
    private static final HandlerList HANDLERS = new HandlerList();

    private final String emote;
    private final Location from;
    private final Location to;
    private boolean cancelled;

    public EmoteFinalTeleportEvent(@NotNull Player player, @NotNull String emote, @NotNull Location from, @NotNull Location to) {
        super(player);
        this.emote = emote;
        this.from = from.clone();
        this.to = to.clone();
    }

    public @NotNull String emote() {
        return emote;
    }

    public @NotNull Location from() {
        return from.clone();
    }

    public @NotNull Location to() {
        return to.clone();
    }

    @Override
    public boolean isCancelled() {
        return cancelled;
    }

    @Override
    public void setCancelled(boolean cancel) {
        this.cancelled = cancel;
    }

    @Override
    public @NotNull HandlerList getHandlers() {
        return HANDLERS;
    }

    public static @NotNull HandlerList getHandlerList() {
        return HANDLERS;
    }
}
