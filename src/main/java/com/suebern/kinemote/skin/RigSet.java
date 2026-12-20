package com.suebern.kinemote.skin;

import com.suebern.kinemote.pack.PackSkins;
import org.bukkit.Material;
import org.jetbrains.annotations.NotNull;

import java.util.Map;

/**
 * The look of one figure. Heads mode fills {@code urls} (one MineSkin texture per piece) and {@code blocks} (plain colours while
 * those upload); resource-pack mode fills {@code pack} (one item per piece that carries its pixels).
 */
public record RigSet(@NotNull Map<String, String> urls, boolean slim, @NotNull Map<String, Material> blocks,
                     @NotNull Map<String, PackSkins.PackPiece> pack, boolean waiting) {
    public RigSet(@NotNull Map<String, String> urls, boolean slim, @NotNull Map<String, Material> blocks,
                  @NotNull Map<String, PackSkins.PackPiece> pack) {
        this(urls, slim, blocks, pack, false);
    }

    public RigSet(@NotNull Map<String, String> urls, boolean slim, @NotNull Map<String, Material> blocks) {
        this(urls, slim, blocks, Map.of(), false);
    }

    public RigSet(@NotNull Map<String, String> urls, boolean slim) {
        this(urls, slim, Map.of(), Map.of(), false);
    }

    /**
     * Resource-pack mode while the figure is still being painted: nothing is drawn at all. That mode never shows the heads mode's
     * plain-colour blocks or heads, not even for a moment.
     */
    public static @NotNull RigSet waiting(boolean slim) {
        return new RigSet(Map.of(), slim, Map.of(), Map.of(), true);
    }
}
