package com.suebern.kinemote.emote;

import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/**
 * Turns item ids into items and back, for vanilla and for the custom item plugins found on the server:
 * {@code minecraft:stone}, {@code nexo:id}, {@code itemsadder:namespace:id}, {@code oraxen:id}. Nothing here needs those plugins to
 * be installed; an id of a missing plugin just gives no item.
 */
public final class ItemBridge {
    private ItemBridge() {
    }

    public static @Nullable ItemStack build(@NotNull String raw) {
        var id = raw.trim();
        var lower = id.toLowerCase(Locale.ROOT);
        if (lower.startsWith("nexo:")) return nexo(id.substring(5));
        if (lower.startsWith("itemsadder:")) return itemsAdder(id.substring(11));
        if (lower.startsWith("oraxen:")) return oraxen(id.substring(7));
        var key = NamespacedKey.fromString(lower.contains(":") ? lower : "minecraft:" + lower);
        if (key == null) return null;
        var material = org.bukkit.Registry.MATERIAL.get(key);
        return material != null && material.isItem() ? new ItemStack(material) : null;
    }

    public static @NotNull String id(@NotNull ItemStack item) {
        var nexo = nexoId(item);
        if (nexo != null) return "nexo:" + nexo;
        var adder = itemsAdderId(item);
        if (adder != null) return "itemsadder:" + adder;
        var oraxen = oraxenId(item);
        if (oraxen != null) return "oraxen:" + oraxen;
        return item.getType().getKey().toString();
    }

    private static boolean present(@NotNull String plugin) {
        return Bukkit.getPluginManager().getPlugin(plugin) != null;
    }

    private static @Nullable ItemStack nexo(@NotNull String id) {
        if (!present("Nexo")) return null;
        try {
            var builder = com.nexomc.nexo.api.NexoItems.itemFromId(id);
            return builder != null ? builder.build() : null;
        } catch (Throwable t) {
            return null;
        }
    }

    private static @Nullable String nexoId(@NotNull ItemStack item) {
        if (!present("Nexo")) return null;
        try {
            return com.nexomc.nexo.api.NexoItems.idFromItem(item);
        } catch (Throwable t) {
            return null;
        }
    }

    private static @Nullable ItemStack itemsAdder(@NotNull String id) {
        if (!present("ItemsAdder")) return null;
        try {
            var stack = Class.forName("dev.lone.itemsadder.api.CustomStack");
            var custom = stack.getMethod("getInstance", String.class).invoke(null, id);
            return custom == null ? null : (ItemStack) stack.getMethod("getItemStack").invoke(custom);
        } catch (Throwable t) {
            return null;
        }
    }

    private static @Nullable String itemsAdderId(@NotNull ItemStack item) {
        if (!present("ItemsAdder")) return null;
        try {
            var stack = Class.forName("dev.lone.itemsadder.api.CustomStack");
            var custom = stack.getMethod("byItemStack", ItemStack.class).invoke(null, item);
            return custom == null ? null : (String) stack.getMethod("getNamespacedID").invoke(custom);
        } catch (Throwable t) {
            return null;
        }
    }

    private static @Nullable ItemStack oraxen(@NotNull String id) {
        if (!present("Oraxen")) return null;
        try {
            var items = Class.forName("io.th0rgal.oraxen.api.OraxenItems");
            var builder = items.getMethod("getItemById", String.class).invoke(null, id);
            return builder == null ? null : (ItemStack) builder.getClass().getMethod("build").invoke(builder);
        } catch (Throwable t) {
            return null;
        }
    }

    private static @Nullable String oraxenId(@NotNull ItemStack item) {
        if (!present("Oraxen")) return null;
        try {
            var items = Class.forName("io.th0rgal.oraxen.api.OraxenItems");
            return (String) items.getMethod("getIdByItem", ItemStack.class).invoke(null, item);
        } catch (Throwable t) {
            return null;
        }
    }
}
