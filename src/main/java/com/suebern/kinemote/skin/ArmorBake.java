package com.suebern.kinemote.skin;

import org.bukkit.inventory.EquipmentSlot;
import org.jetbrains.annotations.NotNull;

import java.awt.image.BufferedImage;
import java.util.List;
import java.util.Map;

/**
 * Resource-pack mode draws armour by painting it on the outer layer of the skin before the figure is built, the same idea heads
 * mode uses on each head: the outer layer sits just above the body, where armour belongs, and needs no extra models.
 */
final class ArmorBake {
    private ArmorBake() {
    }

    private static final String[] LIMBS = { "head", "torso", "rarm", "larm", "rleg", "lleg" };

    private static @NotNull List<EquipmentSlot> slots(@NotNull String limb) {
        return switch (limb) {
            case "head" -> List.of(EquipmentSlot.HEAD);
            case "torso" -> List.of(EquipmentSlot.LEGS, EquipmentSlot.CHEST);
            case "rarm", "larm" -> List.of(EquipmentSlot.CHEST);
            default -> List.of(EquipmentSlot.LEGS, EquipmentSlot.FEET);
        };
    }

    static @NotNull BufferedImage onto(@NotNull BufferedImage skin, @NotNull Map<EquipmentSlot, BufferedImage> worn, boolean slim) {
        if (worn.isEmpty()) return skin;
        var out = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        var graphics = out.createGraphics();
        graphics.drawImage(skin, 0, 0, null);
        graphics.dispose();
        for (var limb : LIMBS) {
            var from = Limb.of(limb, false).baseFaces();
            var to = Limb.of(limb, slim).outerFaces();
            for (var slot : slots(limb)) {
                var armor = worn.get(slot);
                if (armor == null) continue;
                for (int face = 0; face < 6; face++) {
                    int sw = from[face][2], sh = from[face][3], tw = to[face][2], th = to[face][3];
                    for (int ty = 0; ty < th; ty++) {
                        for (int tx = 0; tx < tw; tx++) {
                            int sx = from[face][0] + Math.min(sw - 1, tx * sw / tw), sy = from[face][1] + Math.min(sh - 1, ty * sh / th);
                            if (sx >= armor.getWidth() || sy >= armor.getHeight()) continue;
                            int argb = armor.getRGB(sx, sy);
                            if ((argb >>> 24) == 0) continue;
                            int x = to[face][0] + tx, y = to[face][1] + ty;
                            out.setRGB(x, y, over(argb, out.getRGB(x, y)));
                        }
                    }
                }
            }
        }
        return out;
    }

    private static int over(int top, int bottom) {
        int topAlpha = top >>> 24;
        if (topAlpha == 255) return top;
        int bottomAlpha = bottom >>> 24;
        int alpha = topAlpha + bottomAlpha * (255 - topAlpha) / 255;
        if (alpha == 0) return 0;
        int result = alpha << 24;
        for (int shift = 16; shift >= 0; shift -= 8) {
            int t = (top >> shift) & 255;
            int b = (bottom >> shift) & 255;
            int c = (t * topAlpha + b * bottomAlpha * (255 - topAlpha) / 255) / alpha;
            result |= Math.min(255, c) << shift;
        }
        return result;
    }
}
