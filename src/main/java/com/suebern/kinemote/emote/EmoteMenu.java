package com.suebern.kinemote.emote;

import com.suebern.kinemote.lang.Lang;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;

import java.util.Arrays;
import java.util.Locale;
import java.util.Objects;

/** The admin menu's entry points, the palette every menu shares and a few text helpers. The screens live in {@link AdminUi}. */
public final class EmoteMenu {
    static final TextColor TITLE = Gui.TITLE;
    static final TextColor NAME = Gui.NAME;
    static final TextColor LORE = Gui.DESC;
    static final TextColor VALUE = Gui.VALUE;
    static final TextColor ON = Gui.GREEN;
    static final TextColor OFF = TextColor.color(0xF85149);
    static final TextColor MARK = Gui.ACTION;
    static final TextColor OWN = Gui.CUSTOM;

    private final Gui gui;
    private final AdminUi admin;
    private final MomentConfig config;

    EmoteMenu(@NotNull Plugin plugin, @NotNull EmoteRegistry registry) {
        this.gui = Gui.shared(plugin);
        this.admin = new AdminUi(plugin, registry, gui, registry.moments());
        this.config = new MomentConfig(registry, gui, registry.moments());
    }

    public void start() {
    }

    @NotNull AdminUi admin() {
        return admin;
    }

    @NotNull MomentConfig config() {
        return config;
    }

    public void openHome(@NotNull Player player) {
        admin.openHome(player);
    }

    public void openGlobal(@NotNull Player player) {
        admin.openHub(player, EmoteSettings.Target.GLOBAL);
    }

    public void openEmote(@NotNull Player player, @NotNull String id) {
        admin.openHub(player, EmoteSettings.Target.emote(id));
    }

    /** The camera, body and timing the emotes of a category use when they do not change them. */
    public void openCategorySettings(@NotNull Player player, @NotNull String category) {
        admin.openHub(player, EmoteSettings.Target.category(category));
    }

    static void background(@NotNull Inventory inv) {
        var pane = new ItemStack(Material.BLACK_STAINED_GLASS_PANE);
        pane.editMeta(meta -> meta.setHideTooltip(true));
        for (int i = 0; i < inv.getSize(); i++) inv.setItem(i, pane);
    }

    static @NotNull ItemStack toggle(boolean on, @NotNull String title) {
        return item(on ? Material.LIME_DYE : Material.GRAY_DYE, title,
            Component.text(Lang.tr(on ? "On" : "Off"), on ? ON : OFF).decoration(TextDecoration.ITALIC, false));
    }

    static @NotNull ItemStack choice(@NotNull Material material, @NotNull String title, int current, String... values) {
        var lines = new Component[values.length];
        for (int i = 0; i < values.length; i++) {
            lines[i] = i == current
                ? Component.text("▸ " + Lang.tr(values[i]), MARK).decoration(TextDecoration.ITALIC, false)
                : lore("  " + Lang.tr(values[i]));
        }
        return item(material, title, lines);
    }

    static @NotNull ItemStack item(@NotNull Material material, @NotNull String title, Component... lore) {
        var item = new ItemStack(material);
        item.editMeta(meta -> {
            meta.displayName(Component.text(Lang.tr(title), NAME).decoration(TextDecoration.ITALIC, false));
            if (lore.length > 0) meta.lore(Arrays.stream(lore).filter(Objects::nonNull).toList());
            meta.addItemFlags(ItemFlag.values());
        });
        return item;
    }

    static @NotNull Component lore(@NotNull String text) {
        return Component.text(Lang.tr(text), LORE).decoration(TextDecoration.ITALIC, false);
    }

    static @NotNull Component pair(@NotNull String key, @NotNull String value) {
        return Component.text(Lang.tr(key) + "  ", LORE).append(Component.text(Lang.tr(value), VALUE)).decoration(TextDecoration.ITALIC, false);
    }

    static @NotNull Material kindIcon(@NotNull EmoteSettings.Kind kind) {
        return switch (kind) {
            case COSMETIC -> Material.AMETHYST_SHARD;
            case FUNCTIONAL -> Material.COMPASS;
            case ROLEPLAY -> Material.WRITABLE_BOOK;
        };
    }

    static @NotNull String viewName(@NotNull EmoteSettings.View view) {
        return Lang.tr(switch (view) {
            case FREE -> "First person";
            case THIRD -> "Fixed camera";
            case CINEMATIC -> "Cinematic";
            case BEHIND -> "Walkable F5";
        });
    }

    static @NotNull String kindName(@NotNull EmoteSettings.Kind kind) {
        return Lang.tr(switch (kind) {
            case COSMETIC -> "Visual";
            case FUNCTIONAL -> "Utility";
            case ROLEPLAY -> "Social";
        });
    }

    static @NotNull String accessName(@NotNull EmoteSettings.Access access) {
        return Lang.tr(switch (access) {
            case FREE -> "Everyone";
            case REDEEM -> "Redeemed";
            case PERMISSION -> "With permission";
            case REDEEM_OR_PERMISSION -> "Redeemed or permission";
            case ADMIN -> "Admins only";
        });
    }

    static @NotNull String pretty(@NotNull String id) {
        var n = id.replaceFirst("^spe_", "").replaceFirst("_spmojies$", "").replaceAll("(\\D)(\\d+)$", "$1 $2");
        var words = n.split("_+");
        var out = new StringBuilder();
        for (var w : words) {
            if (w.isEmpty()) continue;
            if (!out.isEmpty()) out.append(' ');
            out.append(w.substring(0, 1).toUpperCase(Locale.ROOT)).append(w.substring(1));
        }
        return out.isEmpty() ? id : out.toString();
    }
}
