package com.suebern.kinemote.pack;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.CustomModelData;
import net.kyori.adventure.key.Key;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;
import org.joml.Vector3f;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Turns a skin into the items of the resource-pack mode: one item per piece of the figure, whose custom model data carries the
 * colour of every pixel. It is computed on the server in a few milliseconds; nothing is uploaded anywhere.
 */
@SuppressWarnings("UnstableApiUsage")
public final class PackSkins {
    private PackSkins() {
    }

    /** The item of a piece and where the centre of its box sits in the model, in blocks. */
    public record PackPiece(@NotNull ItemStack item, @NotNull Vector3f center) {
    }

    public static @NotNull Map<String, PackPiece> pieces(@NotNull BufferedImage skin, boolean slim, @NotNull Iterable<String> names) {
        var painted = LimbModels.withRings(skin);
        var out = new LinkedHashMap<String, PackPiece>();
        for (var name : names) {
            var shape = LimbModels.of(name, slim);
            if (shape == null) continue;
            var data = shape.model().write(painted);
            var colors = new ArrayList<Color>(data.colors().size());
            data.colors().forEach(c -> colors.add(Color.fromARGB(c)));
            var cmd = CustomModelData.customModelData()
                .addFloats(new ArrayList<>(data.floats()))
                .addFlags(new ArrayList<>(data.flags()))
                .addColors(colors)
                .build();
            var item = new ItemStack(Material.PLAYER_HEAD);
            item.setData(DataComponentTypes.ITEM_MODEL, Key.key(shape.model().itemModelNamespace()));
            item.setData(DataComponentTypes.CUSTOM_MODEL_DATA, cmd);
            out.put(name, new PackPiece(item, new Vector3f(shape.center())));
        }
        return out;
    }
}
