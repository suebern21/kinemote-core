package com.suebern.kinemote.emote.api;

import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;
import org.jetbrains.annotations.NotNull;

public final class EmoteOwnHeadEvent extends PlayerEvent {
    private static final HandlerList HANDLERS = new HandlerList();

    private final boolean hidden;

    public EmoteOwnHeadEvent(@NotNull Player player, boolean hidden) {
        super(player);
        this.hidden = hidden;
    }

    public boolean hidden() {
        return hidden;
    }

    @Override
    public @NotNull HandlerList getHandlers() {
        return HANDLERS;
    }

    public static @NotNull HandlerList getHandlerList() {
        return HANDLERS;
    }
}
