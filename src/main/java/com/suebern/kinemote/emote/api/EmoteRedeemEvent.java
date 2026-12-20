package com.suebern.kinemote.emote.api;

import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;
import org.jetbrains.annotations.NotNull;

/** A player is about to study a sealed item. Cancelling it keeps the item untouched. */
public final class EmoteRedeemEvent extends PlayerEvent implements Cancellable {
    private static final HandlerList HANDLERS = new HandlerList();

    public enum Type { EMOTE, CATEGORY, MYSTERY }

    private final Type type;
    private final String target;
    private boolean cancelled;

    public EmoteRedeemEvent(@NotNull Player player, @NotNull Type type, @NotNull String target) {
        super(player);
        this.type = type;
        this.target = target;
    }

    public @NotNull Type type() {
        return type;
    }

    /** The emote id, or the category id for packs and mystery items. */
    public @NotNull String target() {
        return target;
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
