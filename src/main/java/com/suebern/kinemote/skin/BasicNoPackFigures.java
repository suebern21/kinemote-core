package com.suebern.kinemote.skin;

import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Experimental zero-resource-pack fallback renderer.
 *
 * <p>Uses the player's native {@code PLAYER_HEAD} for the head and plain vanilla blocks for rigid limbs.
 * Elbow and knee joint pieces are intentionally omitted and limb bends are disabled in this mode.
 * Intended for quick local testing or servers that do not want to host a resource pack.</p>
 */
public final class BasicNoPackFigures implements FigureSource {
    /** Default block palette for rigid limbs (joints are intentionally excluded). */
    public static final Map<String, Material> DEFAULT_BLOCKS = Map.ofEntries(
        Map.entry("torso0", Material.CYAN_TERRACOTTA),
        Map.entry("torso4", Material.CYAN_TERRACOTTA),
        Map.entry("torso8", Material.CYAN_TERRACOTTA),
        Map.entry("rarmU", Material.LIGHT_BLUE_CONCRETE),
        Map.entry("rarmL", Material.LIGHT_BLUE_CONCRETE),
        Map.entry("larmU", Material.LIGHT_BLUE_CONCRETE),
        Map.entry("larmL", Material.LIGHT_BLUE_CONCRETE),
        Map.entry("rlegU", Material.BLUE_CONCRETE),
        Map.entry("rlegL", Material.BLUE_CONCRETE),
        Map.entry("llegU", Material.BLUE_CONCRETE),
        Map.entry("llegL", Material.BLUE_CONCRETE)
    );

    private final boolean hideOwnHead;

    public BasicNoPackFigures(@NotNull Plugin plugin, boolean hideOwnHead) {
        this.hideOwnHead = hideOwnHead;
        plugin.getLogger().info("Emote drawing mode: basic no-pack (experimental, rigid limbs without joints)");
    }

    public static @NotNull RigSet basicSet(boolean slim) {
        return new RigSet(Map.of(), slim, DEFAULT_BLOCKS, Map.of(), false);
    }

    @Override
    public @NotNull RigSet acquire(@NotNull Player player) {
        return acquire(player, ArmorLook.NONE);
    }

    @Override
    public @NotNull RigSet acquire(@NotNull Player player, @NotNull ArmorLook look) {
        var texture = SkinSheet.textureValue(player);
        boolean slim = texture != null && SkinSheet.isSlim(texture);
        return basicSet(slim);
    }

    @Override
    public void follow(@NotNull UUID uuid, @NotNull Consumer<RigSet> follower) {
        // Basic figures are ready synchronously; no background updates needed.
    }

    @Override
    public void unfollow(@NotNull UUID uuid, @NotNull Consumer<RigSet> follower) {
    }

    @Override
    public boolean hideOwnHead() {
        return hideOwnHead;
    }

    @Override
    public @NotNull List<String> status() {
        return List.of("Drawing mode: basic no-pack (experimental, rigid limbs)");
    }

    @Override
    public void shutdown() {
    }
}
