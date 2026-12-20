package com.suebern.kinemote.emote;

import com.suebern.kinemote.lang.Lang;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.MenuType;
import org.bukkit.inventory.view.AnvilView;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

final class SearchAnvil {
    private SearchAnvil() {
    }

    static void open(@NotNull Player player) {
        open(player, "Search");
    }

    static void open(@NotNull Player player, @NotNull String title) {
        var view = MenuType.ANVIL.builder()
            .checkReachable(false)
            .title(Component.text(Lang.tr(title), EmoteMenu.TITLE))
            .build(player);
        var tag = new ItemStack(Material.PAPER);
        tag.editMeta(meta -> meta.displayName(Component.text("", EmoteMenu.VALUE).decoration(TextDecoration.ITALIC, false)));
        view.getTopInventory().setItem(0, tag);
        player.openInventory(view);
    }

    static @Nullable String text(@NotNull InventoryView view) {
        if (!(view instanceof AnvilView anvil)) return null;
        var text = anvil.getRenameText();
        return text == null || text.isBlank() ? null : text.trim();
    }
}
