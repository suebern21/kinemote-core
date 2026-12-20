package com.suebern.kinemote.emote;

import org.bukkit.configuration.ConfigurationSection;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** How the item that teaches an emote, a pack or a surprise looks and behaves. */
public record RedeemLook(
    @Nullable String item,
    @Nullable String name,
    @NotNull List<String> lore,
    boolean glint,
    boolean consumable,
    boolean syncPermission,
    @Nullable String view
) {
    public static final RedeemLook DEFAULT = new RedeemLook(null, null, List.of(), true, true, false, null);

    /** How the emote is shown right after it is unlocked; {@code null} means the showcase (a still shot from the front). */
    public static final String[] VIEWS = {"showcase", "emote", "free", "third", "cinematic", "behind"};

    public RedeemLook {
        lore = List.copyOf(lore);
    }

    public @NotNull RedeemLook withItem(@Nullable String v) { return new RedeemLook(v, name, lore, glint, consumable, syncPermission, view); }
    public @NotNull RedeemLook withName(@Nullable String v) { return new RedeemLook(item, v, lore, glint, consumable, syncPermission, view); }
    public @NotNull RedeemLook withLore(@NotNull List<String> v) { return new RedeemLook(item, name, v, glint, consumable, syncPermission, view); }
    public @NotNull RedeemLook withGlint(boolean v) { return new RedeemLook(item, name, lore, v, consumable, syncPermission, view); }
    public @NotNull RedeemLook withConsumable(boolean v) { return new RedeemLook(item, name, lore, glint, v, syncPermission, view); }
    public @NotNull RedeemLook withView(@Nullable String v) { return new RedeemLook(item, name, lore, glint, consumable, syncPermission, v); }
    public @NotNull RedeemLook withSyncPermission(boolean v) { return new RedeemLook(item, name, lore, glint, consumable, v, view); }

    static @NotNull RedeemLook read(@Nullable ConfigurationSection s) {
        if (s == null) return DEFAULT;
        return new RedeemLook(
            blank(s.getString("item")),
            blank(s.getString("name")),
            s.getStringList("lore"),
            s.getBoolean("glint", true),
            s.getBoolean("consumable", true),
            s.getBoolean("sync-permission", false),
            blank(s.getString("view"))
        );
    }

    void write(@NotNull ConfigurationSection s) {
        s.set("item", item);
        s.set("name", name);
        s.set("lore", List.copyOf(lore));
        s.set("glint", glint);
        s.set("consumable", consumable);
        s.set("sync-permission", syncPermission);
        s.set("view", view);
    }

    private static @Nullable String blank(@Nullable String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
