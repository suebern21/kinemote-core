package com.suebern.kinemote.emote.api;

import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;
import org.jetbrains.annotations.NotNull;

public final class EmoteEndEvent extends PlayerEvent {
    private static final HandlerList HANDLERS = new HandlerList();

    private final String emote;
    private final EmoteEndReason reason;

    public EmoteEndEvent(@NotNull Player player, @NotNull String emote, @NotNull EmoteEndReason reason) {
        super(player);
        this.emote = emote;
        this.reason = reason;
    }

    public @NotNull String emote() {
        return emote;
    }

    public @NotNull EmoteEndReason reason() {
        return reason;
    }

    @Override
    public @NotNull HandlerList getHandlers() {
        return HANDLERS;
    }

    public static @NotNull HandlerList getHandlerList() {
        return HANDLERS;
    }
}
