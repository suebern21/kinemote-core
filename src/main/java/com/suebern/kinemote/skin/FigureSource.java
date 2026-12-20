package com.suebern.kinemote.skin;

import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Supplies the rendered item set for an emote figure ({@link PackFigures}).
 */
public interface FigureSource {
    @NotNull RigSet acquire(@NotNull Player player);

    @NotNull RigSet acquire(@NotNull Player player, @NotNull ArmorLook look);

    /** Called again with the full look when a figure that was still being prepared is ready. */
    void follow(@NotNull UUID uuid, @NotNull Consumer<RigSet> follower);

    void unfollow(@NotNull UUID uuid, @NotNull Consumer<RigSet> follower);

    boolean hideOwnHead();

    @NotNull List<String> status();

    /** Stops everything it runs: listeners, timers and threads. After this it does nothing. */
    void shutdown();
}
