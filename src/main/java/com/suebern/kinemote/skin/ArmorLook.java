package com.suebern.kinemote.skin;

import io.papermc.paper.datacomponent.DataComponentTypes;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.EnumMap;
import java.util.HexFormat;
import java.util.Map;

public record ArmorLook(@NotNull Map<EquipmentSlot, Worn> worn) {
    public static final ArmorLook NONE = new ArmorLook(Map.of());
    private static final EquipmentSlot[] SLOTS = { EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET };

    public record Worn(@NotNull String asset, int dye) {
    }

    public static @NotNull ArmorLook of(@NotNull Player player) {
        var map = new EnumMap<EquipmentSlot, Worn>(EquipmentSlot.class);
        var equipment = player.getEquipment();
        for (var slot : SLOTS) {
            var worn = read(equipment.getItem(slot), slot);
            if (worn != null) map.put(slot, worn);
        }
        return map.isEmpty() ? NONE : new ArmorLook(Map.copyOf(map));
    }

    private static Worn read(@NotNull ItemStack item, @NotNull EquipmentSlot slot) {
        if (item.isEmpty()) return null;
        var equippable = item.getData(DataComponentTypes.EQUIPPABLE);
        if (equippable == null || equippable.slot() != slot || equippable.assetId() == null) return null;
        var dyed = item.getData(DataComponentTypes.DYED_COLOR);
        return new Worn(equippable.assetId().asString(), dyed == null ? -1 : dyed.color().asRGB());
    }

    public boolean isEmpty() {
        return worn.isEmpty();
    }

    public @NotNull String key() {
        if (worn.isEmpty()) return "";
        var text = new StringBuilder();
        for (var slot : SLOTS) {
            var piece = worn.get(slot);
            if (piece != null) text.append(slot).append('=').append(piece.asset()).append('/').append(piece.dye()).append(';');
        }
        try {
            var digest = MessageDigest.getInstance("SHA-256").digest(text.toString().getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest, 0, 8);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
