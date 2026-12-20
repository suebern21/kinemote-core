package com.suebern.kinemote.pack;

import kr.toxicity.library.dynamicuv.ElementVector;
import kr.toxicity.library.dynamicuv.UVByteBuilder;
import kr.toxicity.library.dynamicuv.UVElement;
import kr.toxicity.library.dynamicuv.UVFace;
import kr.toxicity.library.dynamicuv.UVModel;
import kr.toxicity.library.dynamicuv.UVNamespace;
import kr.toxicity.library.dynamicuv.UVPos;
import kr.toxicity.library.dynamicuv.UVSpace;
import kr.toxicity.library.dynamicuv.UVTextureName;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.awt.image.BufferedImage;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;

/**
 * The player limb models of the resource-pack mode, the same ones BetterModelAnim used (BetterModel's skin models, MIT,
 * toxicity188): every skin pixel is a tiny face tinted from the item's custom model data, so one pack draws any skin with no
 * texture upload at all. The definitions below are copied one to one, in the same order, so the painted inner faces of the
 * joints land on the same strip under the skin.
 */
final class LimbModels {
    private LimbModels() {
    }

    static final String NAMESPACE = "kinemote";
    private static final float DIV_FACTOR = 16F / 0.9375F;
    private static final UVNamespace namespace = new UVNamespace(NAMESPACE, "player_limb");

    /**
     * Inner faces (the ends of a limb piece where it meets the next one, and the top and bottom of the elbow and knee pieces) only
     * show when a joint bends. In the skin they have no texture of their own, so they are painted on an extra strip under the skin
     * (rows 64+), each pixel copying the closest pixel of the ring of side faces at that height, so a bent joint keeps the colours
     * of the limb around it.
     */
    private record RingFill(int x, int y, int u, int w, int d, int row, boolean bottom) {
    }

    private static final Map<String, RingFill> RING_FILLS = new LinkedHashMap<>();
    private static int ringX = 0, ringY = 64;

    private static @NotNull UVPos ring(int u, int w, int d, int row, boolean bottom) {
        var key = u + "," + w + "," + d + "," + row + "," + bottom;
        var known = RING_FILLS.get(key);
        if (known != null) return new UVPos(known.x(), known.y());
        if (ringX + w > 64) {
            ringX = 0;
            ringY += 4;
        }
        var fill = new RingFill(ringX, ringY, u, w, d, row, bottom);
        ringX += w;
        RING_FILLS.put(key, fill);
        return new UVPos(fill.x(), fill.y());
    }

    /** Inner faces of the outer layer: always transparent, so no thin lines show across the seams. */
    private static @NotNull UVPos clearRing() {
        var known = RING_FILLS.get("clear");
        if (known != null) return new UVPos(known.x(), known.y());
        if (ringX + 8 > 64) {
            ringX = 0;
            ringY += 4;
        }
        var fill = new RingFill(ringX, ringY, 0, 8, 4, -1, false);
        ringX += 8;
        RING_FILLS.put("clear", fill);
        return new UVPos(fill.x(), fill.y());
    }

    /** Faces in the order given: the tint indexes follow it, so it must never depend on hashing. */
    private static @NotNull Map<UVFace, UVPos> faces(Object... pairs) {
        var map = new LinkedHashMap<UVFace, UVPos>();
        for (int i = 0; i < pairs.length; i += 2) map.put((UVFace) pairs[i], (UVPos) pairs[i + 1]);
        return map;
    }

    static final UVModel HEAD = new UVModel(() -> namespace, "head").addElement(
        new UVElement(
            new ElementVector(8F, 8F, 8F).div(DIV_FACTOR),
            new ElementVector(0F, 4F, 0F).div(DIV_FACTOR),
            new UVSpace(8, 8, 8),
            UVElement.ColorType.RGB,
            faces(
                UVFace.NORTH, new UVPos(8, 8),
                UVFace.SOUTH, new UVPos(24, 8),
                UVFace.EAST, new UVPos(0, 8),
                UVFace.WEST, new UVPos(16, 8),
                UVFace.UP, new UVPos(8, 0),
                UVFace.DOWN, new UVPos(16, 0)
            )
        )
    ).addElement(
        new UVElement(
            new ElementVector(8F, 8F, 8F).div(DIV_FACTOR).inflate(0.5F),
            new ElementVector(0F, 4F, 0F).div(DIV_FACTOR),
            new UVSpace(8, 8, 8),
            UVElement.ColorType.COMPLEX_ARGB,
            faces(
                UVFace.NORTH, new UVPos(8 + 32, 8),
                UVFace.SOUTH, new UVPos(24 + 32, 8),
                UVFace.EAST, new UVPos(32, 8),
                UVFace.WEST, new UVPos(16 + 32, 8),
                UVFace.UP, new UVPos(8 + 32, 0),
                UVFace.DOWN, new UVPos(16 + 32, 0)
            )
        )
    );

    static final UVModel CHEST = new UVModel(() -> namespace, "chest").addElement(
        new UVElement(
            new ElementVector(8F, 4F, 4F).div(DIV_FACTOR),
            new ElementVector(0F, 2F, 0F).div(DIV_FACTOR),
            new UVSpace(8, 4, 4),
            UVElement.ColorType.RGB,
            faces(
                UVFace.NORTH, new UVPos(20, 20),
                UVFace.SOUTH, new UVPos(32, 20),
                UVFace.EAST, new UVPos(16, 20),
                UVFace.WEST, new UVPos(28, 20),
                UVFace.UP, new UVPos(20, 16),
                UVFace.DOWN, ring(16, 8, 4, 23, true)
            )
        )
    ).addElement(
        new UVElement(
            new ElementVector(8F, 4F, 4F).div(DIV_FACTOR).inflate(0.25F),
            new ElementVector(0F, 2F, 0F).div(DIV_FACTOR),
            new UVSpace(8, 4, 4),
            UVElement.ColorType.COMPLEX_ARGB,
            faces(
                UVFace.NORTH, new UVPos(20, 20 + 16),
                UVFace.SOUTH, new UVPos(32, 20 + 16),
                UVFace.EAST, new UVPos(16, 20 + 16),
                UVFace.WEST, new UVPos(28, 20 + 16),
                UVFace.UP, new UVPos(20, 16 + 16),
                UVFace.DOWN, clearRing()
            )
        )
    );

    static final UVModel WAIST = new UVModel(() -> namespace, "waist").addElement(
        new UVElement(
            new ElementVector(8F, 4F, 4F).div(DIV_FACTOR),
            new ElementVector(0F, 2F, 0F).div(DIV_FACTOR),
            new UVSpace(8, 4, 4),
            UVElement.ColorType.RGB,
            faces(
                UVFace.NORTH, new UVPos(20, 24),
                UVFace.SOUTH, new UVPos(32, 24),
                UVFace.EAST, new UVPos(16, 24),
                UVFace.WEST, new UVPos(28, 24),
                UVFace.UP, ring(16, 8, 4, 24, false),
                UVFace.DOWN, ring(16, 8, 4, 27, true)
            )
        )
    ).addElement(
        new UVElement(
            new ElementVector(8F, 4F, 4F).div(DIV_FACTOR).inflate(0.25F),
            new ElementVector(0F, 2F, 0F).div(DIV_FACTOR),
            new UVSpace(8, 4, 4),
            UVElement.ColorType.COMPLEX_ARGB,
            faces(
                UVFace.NORTH, new UVPos(20, 24 + 16),
                UVFace.SOUTH, new UVPos(32, 24 + 16),
                UVFace.EAST, new UVPos(16, 24 + 16),
                UVFace.WEST, new UVPos(28, 24 + 16),
                UVFace.UP, clearRing(),
                UVFace.DOWN, clearRing()
            )
        )
    );

    static final UVModel HIP = new UVModel(() -> namespace, "hip").addElement(
        new UVElement(
            new ElementVector(8F, 4F, 4F).div(DIV_FACTOR),
            new ElementVector(0F, 2F, 0F).div(DIV_FACTOR),
            new UVSpace(8, 4, 4),
            UVElement.ColorType.RGB,
            faces(
                UVFace.NORTH, new UVPos(20, 28),
                UVFace.SOUTH, new UVPos(32, 28),
                UVFace.EAST, new UVPos(16, 28),
                UVFace.WEST, new UVPos(28, 28),
                UVFace.DOWN, new UVPos(28, 16),
                UVFace.UP, ring(16, 8, 4, 28, false)
            )
        )
    ).addElement(
        new UVElement(
            new ElementVector(8F, 4F, 4F).div(DIV_FACTOR).inflate(0.25F),
            new ElementVector(0F, 2F, 0F).div(DIV_FACTOR),
            new UVSpace(8, 4, 4),
            UVElement.ColorType.COMPLEX_ARGB,
            faces(
                UVFace.NORTH, new UVPos(20, 28 + 16),
                UVFace.SOUTH, new UVPos(32, 28 + 16),
                UVFace.EAST, new UVPos(16, 28 + 16),
                UVFace.WEST, new UVPos(28, 28 + 16),
                UVFace.DOWN, new UVPos(28, 16 + 16),
                UVFace.UP, clearRing()
            )
        )
    );

    static final UVModel LEFT_LEG = new UVModel(() -> namespace, "left_leg").addElement(
        new UVElement(
            new ElementVector(4F, 6F, 4F).div(DIV_FACTOR),
            new ElementVector(0F, -3F, 0F).div(DIV_FACTOR),
            new UVSpace(4, 6, 4),
            UVElement.ColorType.RGB,
            faces(
                UVFace.NORTH, new UVPos(20, 52),
                UVFace.SOUTH, new UVPos(28, 52),
                UVFace.EAST, new UVPos(16, 52),
                UVFace.WEST, new UVPos(24, 52),
                UVFace.UP, new UVPos(20, 48),
                UVFace.DOWN, ring(16, 4, 4, 57, true)
            )
        )
    ).addElement(
        new UVElement(
            new ElementVector(4F, 6F, 4F).div(DIV_FACTOR).inflate(0.25F),
            new ElementVector(0F, -3F, 0F).div(DIV_FACTOR),
            new UVSpace(4, 6, 4),
            UVElement.ColorType.COMPLEX_ARGB,
            faces(
                UVFace.NORTH, new UVPos(20 - 16, 52),
                UVFace.SOUTH, new UVPos(28 - 16, 52),
                UVFace.EAST, new UVPos(0, 52),
                UVFace.WEST, new UVPos(24 - 16, 52),
                UVFace.UP, new UVPos(20 - 16, 48),
                UVFace.DOWN, clearRing()
            )
        )
    );

    static final UVModel LEFT_FORELEG = new UVModel(() -> namespace, "left_foreleg").addElement(
        new UVElement(
            new ElementVector(4F, 6F, 4F).div(DIV_FACTOR),
            new ElementVector(0F, -3F, 0F).div(DIV_FACTOR),
            new UVSpace(4, 6, 4),
            UVElement.ColorType.RGB,
            faces(
                UVFace.NORTH, new UVPos(20, 58),
                UVFace.SOUTH, new UVPos(28, 58),
                UVFace.EAST, new UVPos(16, 58),
                UVFace.WEST, new UVPos(24, 58),
                UVFace.DOWN, new UVPos(24, 48),
                UVFace.UP, ring(16, 4, 4, 58, false)
            )
        )
    ).addElement(
        new UVElement(
            new ElementVector(4F, 6F, 4F).div(DIV_FACTOR).inflate(0.25F),
            new ElementVector(0F, -3F, 0F).div(DIV_FACTOR),
            new UVSpace(4, 6, 4),
            UVElement.ColorType.COMPLEX_ARGB,
            faces(
                UVFace.NORTH, new UVPos(20 - 16, 58),
                UVFace.SOUTH, new UVPos(28 - 16, 58),
                UVFace.EAST, new UVPos(0, 58),
                UVFace.WEST, new UVPos(24 - 16, 58),
                UVFace.DOWN, new UVPos(24 - 16, 48),
                UVFace.UP, clearRing()
            )
        )
    );

    static final UVModel RIGHT_LEG = new UVModel(() -> namespace, "right_leg").addElement(
        new UVElement(
            new ElementVector(4F, 6F, 4F).div(DIV_FACTOR),
            new ElementVector(0F, -3F, 0F).div(DIV_FACTOR),
            new UVSpace(4, 6, 4),
            UVElement.ColorType.RGB,
            faces(
                UVFace.NORTH, new UVPos(4, 20),
                UVFace.SOUTH, new UVPos(12, 20),
                UVFace.EAST, new UVPos(0, 20),
                UVFace.WEST, new UVPos(8, 20),
                UVFace.UP, new UVPos(4, 16),
                UVFace.DOWN, ring(0, 4, 4, 25, true)
            )
        )
    ).addElement(
        new UVElement(
            new ElementVector(4F, 6F, 4F).div(DIV_FACTOR).inflate(0.25F),
            new ElementVector(0F, -3F, 0F).div(DIV_FACTOR),
            new UVSpace(4, 6, 4),
            UVElement.ColorType.COMPLEX_ARGB,
            faces(
                UVFace.NORTH, new UVPos(4, 20 + 16),
                UVFace.SOUTH, new UVPos(12, 20 + 16),
                UVFace.EAST, new UVPos(0, 20 + 16),
                UVFace.WEST, new UVPos(8, 20 + 16),
                UVFace.UP, new UVPos(4, 16 + 16),
                UVFace.DOWN, clearRing()
            )
        )
    );

    static final UVModel RIGHT_FORELEG = new UVModel(() -> namespace, "right_foreleg").addElement(
        new UVElement(
            new ElementVector(4F, 6F, 4F).div(DIV_FACTOR),
            new ElementVector(0F, -3F, 0F).div(DIV_FACTOR),
            new UVSpace(4, 6, 4),
            UVElement.ColorType.RGB,
            faces(
                UVFace.NORTH, new UVPos(4, 26),
                UVFace.SOUTH, new UVPos(12, 26),
                UVFace.EAST, new UVPos(0, 26),
                UVFace.WEST, new UVPos(8, 26),
                UVFace.DOWN, new UVPos(8, 16),
                UVFace.UP, ring(0, 4, 4, 26, false)
            )
        )
    ).addElement(
        new UVElement(
            new ElementVector(4F, 6F, 4F).div(DIV_FACTOR).inflate(0.25F),
            new ElementVector(0F, -3F, 0F).div(DIV_FACTOR),
            new UVSpace(4, 6, 4),
            UVElement.ColorType.COMPLEX_ARGB,
            faces(
                UVFace.NORTH, new UVPos(4, 26 + 16),
                UVFace.SOUTH, new UVPos(12, 26 + 16),
                UVFace.EAST, new UVPos(0, 26 + 16),
                UVFace.WEST, new UVPos(8, 26 + 16),
                UVFace.DOWN, new UVPos(8, 16 + 16),
                UVFace.UP, clearRing()
            )
        )
    );

    static final UVModel LEFT_ARM = new UVModel(() -> namespace, "left_arm").addElement(
        new UVElement(
            new ElementVector(4F, 6F, 4F).div(DIV_FACTOR),
            new ElementVector(0F, -3F, 0F).div(DIV_FACTOR),
            new UVSpace(4, 6, 4),
            UVElement.ColorType.RGB,
            faces(
                UVFace.NORTH, new UVPos(36, 52),
                UVFace.SOUTH, new UVPos(44, 52),
                UVFace.EAST, new UVPos(32, 52),
                UVFace.WEST, new UVPos(40, 52),
                UVFace.UP, new UVPos(36, 48),
                UVFace.DOWN, ring(32, 4, 4, 57, true)
            )
        )
    ).addElement(
        new UVElement(
            new ElementVector(4F, 6F, 4F).div(DIV_FACTOR).inflate(0.25F),
            new ElementVector(0F, -3F, 0F).div(DIV_FACTOR),
            new UVSpace(4, 6, 4),
            UVElement.ColorType.COMPLEX_ARGB,
            faces(
                UVFace.NORTH, new UVPos(36 + 16, 52),
                UVFace.SOUTH, new UVPos(44 + 16, 52),
                UVFace.EAST, new UVPos(32 + 16, 52),
                UVFace.WEST, new UVPos(40 + 16, 52),
                UVFace.UP, new UVPos(36 + 16, 48),
                UVFace.DOWN, clearRing()
            )
        )
    );

    static final UVModel LEFT_FOREARM = new UVModel(() -> namespace, "left_forearm").addElement(
        new UVElement(
            new ElementVector(4F, 6F, 4F).div(DIV_FACTOR),
            new ElementVector(0F, -3F, 0F).div(DIV_FACTOR),
            new UVSpace(4, 6, 4),
            UVElement.ColorType.RGB,
            faces(
                UVFace.NORTH, new UVPos(36, 58),
                UVFace.SOUTH, new UVPos(44, 58),
                UVFace.EAST, new UVPos(32, 58),
                UVFace.WEST, new UVPos(40, 58),
                UVFace.DOWN, new UVPos(40, 48),
                UVFace.UP, ring(32, 4, 4, 58, false)
            )
        )
    ).addElement(
        new UVElement(
            new ElementVector(4F, 6F, 4F).div(DIV_FACTOR).inflate(0.25F),
            new ElementVector(0F, -3F, 0F).div(DIV_FACTOR),
            new UVSpace(4, 6, 4),
            UVElement.ColorType.COMPLEX_ARGB,
            faces(
                UVFace.NORTH, new UVPos(36 + 16, 58),
                UVFace.SOUTH, new UVPos(44 + 16, 58),
                UVFace.EAST, new UVPos(32 + 16, 58),
                UVFace.WEST, new UVPos(40 + 16, 58),
                UVFace.DOWN, new UVPos(40 + 16, 48),
                UVFace.UP, clearRing()
            )
        )
    );

    static final UVModel RIGHT_ARM = new UVModel(() -> namespace, "right_arm").addElement(
        new UVElement(
            new ElementVector(4F, 6F, 4F).div(DIV_FACTOR),
            new ElementVector(0F, -3F, 0F).div(DIV_FACTOR),
            new UVSpace(4, 6, 4),
            UVElement.ColorType.RGB,
            faces(
                UVFace.NORTH, new UVPos(44, 20),
                UVFace.SOUTH, new UVPos(52, 20),
                UVFace.EAST, new UVPos(40, 20),
                UVFace.WEST, new UVPos(48, 20),
                UVFace.UP, new UVPos(44, 16),
                UVFace.DOWN, ring(40, 4, 4, 25, true)
            )
        )
    ).addElement(
        new UVElement(
            new ElementVector(4F, 6F, 4F).div(DIV_FACTOR).inflate(0.25F),
            new ElementVector(0F, -3F, 0F).div(DIV_FACTOR),
            new UVSpace(4, 6, 4),
            UVElement.ColorType.COMPLEX_ARGB,
            faces(
                UVFace.NORTH, new UVPos(44, 20 + 16),
                UVFace.SOUTH, new UVPos(52, 20 + 16),
                UVFace.EAST, new UVPos(40, 20 + 16),
                UVFace.WEST, new UVPos(48, 20 + 16),
                UVFace.UP, new UVPos(44, 16 + 16),
                UVFace.DOWN, clearRing()
            )
        )
    );

    static final UVModel RIGHT_FOREARM = new UVModel(() -> namespace, "right_forearm").addElement(
        new UVElement(
            new ElementVector(4F, 6F, 4F).div(DIV_FACTOR),
            new ElementVector(0F, -3F, 0F).div(DIV_FACTOR),
            new UVSpace(4, 6, 4),
            UVElement.ColorType.RGB,
            faces(
                UVFace.NORTH, new UVPos(44, 26),
                UVFace.SOUTH, new UVPos(52, 26),
                UVFace.EAST, new UVPos(40, 26),
                UVFace.WEST, new UVPos(48, 26),
                UVFace.DOWN, new UVPos(48, 16),
                UVFace.UP, ring(40, 4, 4, 26, false)
            )
        )
    ).addElement(
        new UVElement(
            new ElementVector(4F, 6F, 4F).div(DIV_FACTOR).inflate(0.25F),
            new ElementVector(0F, -3F, 0F).div(DIV_FACTOR),
            new UVSpace(4, 6, 4),
            UVElement.ColorType.COMPLEX_ARGB,
            faces(
                UVFace.NORTH, new UVPos(44, 26 + 16),
                UVFace.SOUTH, new UVPos(52, 26 + 16),
                UVFace.EAST, new UVPos(40, 26 + 16),
                UVFace.WEST, new UVPos(48, 26 + 16),
                UVFace.DOWN, new UVPos(48, 16 + 16),
                UVFace.UP, clearRing()
            )
        )
    );

    static final UVModel SLIM_LEFT_ARM = new UVModel(() -> namespace, "left_slim_arm").addElement(
        new UVElement(
            new ElementVector(3F, 6F, 4F).div(DIV_FACTOR),
            new ElementVector(0F, -3F, 0F).div(DIV_FACTOR),
            new UVSpace(3, 6, 4),
            UVElement.ColorType.RGB,
            faces(
                UVFace.NORTH, new UVPos(36, 52),
                UVFace.SOUTH, new UVPos(43, 52),
                UVFace.EAST, new UVPos(32, 52),
                UVFace.WEST, new UVPos(39, 52),
                UVFace.UP, new UVPos(36, 48),
                UVFace.DOWN, ring(32, 3, 4, 57, true)
            )
        )
    ).addElement(
        new UVElement(
            new ElementVector(3F, 6F, 4F).div(DIV_FACTOR).inflate(0.25F),
            new ElementVector(0F, -3F, 0F).div(DIV_FACTOR),
            new UVSpace(3, 6, 4),
            UVElement.ColorType.COMPLEX_ARGB,
            faces(
                UVFace.NORTH, new UVPos(36 + 16, 52),
                UVFace.SOUTH, new UVPos(43 + 16, 52),
                UVFace.EAST, new UVPos(32 + 16, 52),
                UVFace.WEST, new UVPos(39 + 16, 52),
                UVFace.UP, new UVPos(36 + 16, 48),
                UVFace.DOWN, clearRing()
            )
        )
    );

    static final UVModel SLIM_LEFT_FOREARM = new UVModel(() -> namespace, "left_slim_forearm").addElement(
        new UVElement(
            new ElementVector(3F, 6F, 4F).div(DIV_FACTOR),
            new ElementVector(0F, -3F, 0F).div(DIV_FACTOR),
            new UVSpace(3, 6, 4),
            UVElement.ColorType.RGB,
            faces(
                UVFace.NORTH, new UVPos(36, 58),
                UVFace.SOUTH, new UVPos(43, 58),
                UVFace.EAST, new UVPos(32, 58),
                UVFace.WEST, new UVPos(39, 58),
                UVFace.DOWN, new UVPos(39, 48),
                UVFace.UP, ring(32, 3, 4, 58, false)
            )
        )
    ).addElement(
        new UVElement(
            new ElementVector(3F, 6F, 4F).div(DIV_FACTOR).inflate(0.25F),
            new ElementVector(0F, -3F, 0F).div(DIV_FACTOR),
            new UVSpace(3, 6, 4),
            UVElement.ColorType.COMPLEX_ARGB,
            faces(
                UVFace.NORTH, new UVPos(36 + 16, 58),
                UVFace.SOUTH, new UVPos(43 + 16, 58),
                UVFace.EAST, new UVPos(32 + 16, 58),
                UVFace.WEST, new UVPos(39 + 16, 58),
                UVFace.DOWN, new UVPos(39 + 16, 48),
                UVFace.UP, clearRing()
            )
        )
    );

    static final UVModel SLIM_RIGHT_ARM = new UVModel(() -> namespace, "right_slim_arm").addElement(
        new UVElement(
            new ElementVector(3F, 6F, 4F).div(DIV_FACTOR),
            new ElementVector(0F, -3F, 0F).div(DIV_FACTOR),
            new UVSpace(3, 6, 4),
            UVElement.ColorType.RGB,
            faces(
                UVFace.NORTH, new UVPos(44, 20),
                UVFace.SOUTH, new UVPos(51, 20),
                UVFace.EAST, new UVPos(40, 20),
                UVFace.WEST, new UVPos(47, 20),
                UVFace.UP, new UVPos(44, 16),
                UVFace.DOWN, ring(40, 3, 4, 25, true)
            )
        )
    ).addElement(
        new UVElement(
            new ElementVector(3F, 6F, 4F).div(DIV_FACTOR).inflate(0.25F),
            new ElementVector(0F, -3F, 0F).div(DIV_FACTOR),
            new UVSpace(3, 6, 4),
            UVElement.ColorType.COMPLEX_ARGB,
            faces(
                UVFace.NORTH, new UVPos(44, 20 + 16),
                UVFace.SOUTH, new UVPos(51, 20 + 16),
                UVFace.EAST, new UVPos(40, 20 + 16),
                UVFace.WEST, new UVPos(47, 20 + 16),
                UVFace.UP, new UVPos(44, 16 + 16),
                UVFace.DOWN, clearRing()
            )
        )
    );

    static final UVModel SLIM_RIGHT_FOREARM = new UVModel(() -> namespace, "right_slim_forearm").addElement(
        new UVElement(
            new ElementVector(3F, 6F, 4F).div(DIV_FACTOR),
            new ElementVector(0F, -3F, 0F).div(DIV_FACTOR),
            new UVSpace(3, 6, 4),
            UVElement.ColorType.RGB,
            faces(
                UVFace.NORTH, new UVPos(44, 26),
                UVFace.SOUTH, new UVPos(51, 26),
                UVFace.EAST, new UVPos(40, 26),
                UVFace.WEST, new UVPos(47, 26),
                UVFace.DOWN, new UVPos(47, 16),
                UVFace.UP, ring(40, 3, 4, 26, false)
            )
        )
    ).addElement(
        new UVElement(
            new ElementVector(3F, 6F, 4F).div(DIV_FACTOR).inflate(0.25F),
            new ElementVector(0F, -3F, 0F).div(DIV_FACTOR),
            new UVSpace(3, 6, 4),
            UVElement.ColorType.COMPLEX_ARGB,
            faces(
                UVFace.NORTH, new UVPos(44, 26 + 16),
                UVFace.SOUTH, new UVPos(51, 26 + 16),
                UVFace.EAST, new UVPos(40, 26 + 16),
                UVFace.WEST, new UVPos(47, 26 + 16),
                UVFace.DOWN, new UVPos(47, 16 + 16),
                UVFace.UP, clearRing()
            )
        )
    );

    // Upper arm and thigh drawn UP from the elbow / knee: the emote rig hangs them from the joint, so the upper
    // piece, the joint piece and the lower piece share one display origin. The client then interpolates the three
    // translations identically and nothing can open at the elbow or knee between two ticks, however fast the limb moves.
    static final UVModel RIGHT_ARM_UP = new UVModel(() -> namespace, "right_arm_up").addElement(
        new UVElement(
            new ElementVector(4F, 6F, 4F).div(DIV_FACTOR),
            new ElementVector(0F, 3F, 0F).div(DIV_FACTOR),
            new UVSpace(4, 6, 4),
            UVElement.ColorType.RGB,
            faces(
                UVFace.NORTH, new UVPos(44, 20),
                UVFace.SOUTH, new UVPos(52, 20),
                UVFace.EAST, new UVPos(40, 20),
                UVFace.WEST, new UVPos(48, 20),
                UVFace.UP, new UVPos(44, 16),
                UVFace.DOWN, ring(40, 4, 4, 25, true)
            )
        )
    ).addElement(
        new UVElement(
            new ElementVector(4F, 6F, 4F).div(DIV_FACTOR).inflate(0.25F),
            new ElementVector(0F, 3F, 0F).div(DIV_FACTOR),
            new UVSpace(4, 6, 4),
            UVElement.ColorType.COMPLEX_ARGB,
            faces(
                UVFace.NORTH, new UVPos(44, 20 + 16),
                UVFace.SOUTH, new UVPos(52, 20 + 16),
                UVFace.EAST, new UVPos(40, 20 + 16),
                UVFace.WEST, new UVPos(48, 20 + 16),
                UVFace.UP, new UVPos(44, 16 + 16),
                UVFace.DOWN, clearRing()
            )
        )
    );

    static final UVModel LEFT_ARM_UP = new UVModel(() -> namespace, "left_arm_up").addElement(
        new UVElement(
            new ElementVector(4F, 6F, 4F).div(DIV_FACTOR),
            new ElementVector(0F, 3F, 0F).div(DIV_FACTOR),
            new UVSpace(4, 6, 4),
            UVElement.ColorType.RGB,
            faces(
                UVFace.NORTH, new UVPos(36, 52),
                UVFace.SOUTH, new UVPos(44, 52),
                UVFace.EAST, new UVPos(32, 52),
                UVFace.WEST, new UVPos(40, 52),
                UVFace.UP, new UVPos(36, 48),
                UVFace.DOWN, ring(32, 4, 4, 57, true)
            )
        )
    ).addElement(
        new UVElement(
            new ElementVector(4F, 6F, 4F).div(DIV_FACTOR).inflate(0.25F),
            new ElementVector(0F, 3F, 0F).div(DIV_FACTOR),
            new UVSpace(4, 6, 4),
            UVElement.ColorType.COMPLEX_ARGB,
            faces(
                UVFace.NORTH, new UVPos(36 + 16, 52),
                UVFace.SOUTH, new UVPos(44 + 16, 52),
                UVFace.EAST, new UVPos(32 + 16, 52),
                UVFace.WEST, new UVPos(40 + 16, 52),
                UVFace.UP, new UVPos(36 + 16, 48),
                UVFace.DOWN, clearRing()
            )
        )
    );

    static final UVModel SLIM_RIGHT_ARM_UP = new UVModel(() -> namespace, "right_slim_arm_up").addElement(
        new UVElement(
            new ElementVector(3F, 6F, 4F).div(DIV_FACTOR),
            new ElementVector(0F, 3F, 0F).div(DIV_FACTOR),
            new UVSpace(3, 6, 4),
            UVElement.ColorType.RGB,
            faces(
                UVFace.NORTH, new UVPos(44, 20),
                UVFace.SOUTH, new UVPos(51, 20),
                UVFace.EAST, new UVPos(40, 20),
                UVFace.WEST, new UVPos(47, 20),
                UVFace.UP, new UVPos(44, 16),
                UVFace.DOWN, ring(40, 3, 4, 25, true)
            )
        )
    ).addElement(
        new UVElement(
            new ElementVector(3F, 6F, 4F).div(DIV_FACTOR).inflate(0.25F),
            new ElementVector(0F, 3F, 0F).div(DIV_FACTOR),
            new UVSpace(3, 6, 4),
            UVElement.ColorType.COMPLEX_ARGB,
            faces(
                UVFace.NORTH, new UVPos(44, 20 + 16),
                UVFace.SOUTH, new UVPos(51, 20 + 16),
                UVFace.EAST, new UVPos(40, 20 + 16),
                UVFace.WEST, new UVPos(47, 20 + 16),
                UVFace.UP, new UVPos(44, 16 + 16),
                UVFace.DOWN, clearRing()
            )
        )
    );

    static final UVModel SLIM_LEFT_ARM_UP = new UVModel(() -> namespace, "left_slim_arm_up").addElement(
        new UVElement(
            new ElementVector(3F, 6F, 4F).div(DIV_FACTOR),
            new ElementVector(0F, 3F, 0F).div(DIV_FACTOR),
            new UVSpace(3, 6, 4),
            UVElement.ColorType.RGB,
            faces(
                UVFace.NORTH, new UVPos(36, 52),
                UVFace.SOUTH, new UVPos(43, 52),
                UVFace.EAST, new UVPos(32, 52),
                UVFace.WEST, new UVPos(39, 52),
                UVFace.UP, new UVPos(36, 48),
                UVFace.DOWN, ring(32, 3, 4, 57, true)
            )
        )
    ).addElement(
        new UVElement(
            new ElementVector(3F, 6F, 4F).div(DIV_FACTOR).inflate(0.25F),
            new ElementVector(0F, 3F, 0F).div(DIV_FACTOR),
            new UVSpace(3, 6, 4),
            UVElement.ColorType.COMPLEX_ARGB,
            faces(
                UVFace.NORTH, new UVPos(36 + 16, 52),
                UVFace.SOUTH, new UVPos(43 + 16, 52),
                UVFace.EAST, new UVPos(32 + 16, 52),
                UVFace.WEST, new UVPos(39 + 16, 52),
                UVFace.UP, new UVPos(36 + 16, 48),
                UVFace.DOWN, clearRing()
            )
        )
    );

    static final UVModel RIGHT_LEG_UP = new UVModel(() -> namespace, "right_leg_up").addElement(
        new UVElement(
            new ElementVector(4F, 6F, 4F).div(DIV_FACTOR),
            new ElementVector(0F, 3F, 0F).div(DIV_FACTOR),
            new UVSpace(4, 6, 4),
            UVElement.ColorType.RGB,
            faces(
                UVFace.NORTH, new UVPos(4, 20),
                UVFace.SOUTH, new UVPos(12, 20),
                UVFace.EAST, new UVPos(0, 20),
                UVFace.WEST, new UVPos(8, 20),
                UVFace.UP, new UVPos(4, 16),
                UVFace.DOWN, ring(0, 4, 4, 25, true)
            )
        )
    ).addElement(
        new UVElement(
            new ElementVector(4F, 6F, 4F).div(DIV_FACTOR).inflate(0.25F),
            new ElementVector(0F, 3F, 0F).div(DIV_FACTOR),
            new UVSpace(4, 6, 4),
            UVElement.ColorType.COMPLEX_ARGB,
            faces(
                UVFace.NORTH, new UVPos(4, 20 + 16),
                UVFace.SOUTH, new UVPos(12, 20 + 16),
                UVFace.EAST, new UVPos(0, 20 + 16),
                UVFace.WEST, new UVPos(8, 20 + 16),
                UVFace.UP, new UVPos(4, 16 + 16),
                UVFace.DOWN, clearRing()
            )
        )
    );

    static final UVModel LEFT_LEG_UP = new UVModel(() -> namespace, "left_leg_up").addElement(
        new UVElement(
            new ElementVector(4F, 6F, 4F).div(DIV_FACTOR),
            new ElementVector(0F, 3F, 0F).div(DIV_FACTOR),
            new UVSpace(4, 6, 4),
            UVElement.ColorType.RGB,
            faces(
                UVFace.NORTH, new UVPos(20, 52),
                UVFace.SOUTH, new UVPos(28, 52),
                UVFace.EAST, new UVPos(16, 52),
                UVFace.WEST, new UVPos(24, 52),
                UVFace.UP, new UVPos(20, 48),
                UVFace.DOWN, ring(16, 4, 4, 57, true)
            )
        )
    ).addElement(
        new UVElement(
            new ElementVector(4F, 6F, 4F).div(DIV_FACTOR).inflate(0.25F),
            new ElementVector(0F, 3F, 0F).div(DIV_FACTOR),
            new UVSpace(4, 6, 4),
            UVElement.ColorType.COMPLEX_ARGB,
            faces(
                UVFace.NORTH, new UVPos(20 - 16, 52),
                UVFace.SOUTH, new UVPos(28 - 16, 52),
                UVFace.EAST, new UVPos(0, 52),
                UVFace.WEST, new UVPos(24 - 16, 52),
                UVFace.UP, new UVPos(20 - 16, 48),
                UVFace.DOWN, clearRing()
            )
        )
    );

    // Joint pieces (elbows, knees): exactly as wide as the limb; emotes size and place them as the
    // hull between the end of the upper piece and the start of the lower one, so a bent joint has no gap.
    static final UVModel RIGHT_ELBOW = new UVModel(() -> namespace, "right_elbow").addElement(
        new UVElement(
            new ElementVector(4F, 2F, 4F).div(DIV_FACTOR),
            new ElementVector(0F, 0F, 0F).div(DIV_FACTOR),
            new UVSpace(4, 2, 4),
            UVElement.ColorType.RGB,
            faces(
                UVFace.NORTH, new UVPos(44, 25),
                UVFace.SOUTH, new UVPos(52, 25),
                UVFace.EAST, new UVPos(40, 25),
                UVFace.WEST, new UVPos(48, 25),
                UVFace.DOWN, ring(40, 4, 4, 26, true),
                UVFace.UP, ring(40, 4, 4, 25, false)
            )
        )
    ).addElement(
        new UVElement(
            new ElementVector(4F, 2F, 4F).div(DIV_FACTOR).inflate(0.25F),
            new ElementVector(0F, 0F, 0F).div(DIV_FACTOR),
            new UVSpace(4, 2, 4),
            UVElement.ColorType.COMPLEX_ARGB,
            faces(
                UVFace.NORTH, new UVPos(44, 41),
                UVFace.SOUTH, new UVPos(52, 41),
                UVFace.EAST, new UVPos(40, 41),
                UVFace.WEST, new UVPos(48, 41),
                UVFace.DOWN, clearRing(),
                UVFace.UP, clearRing()
            )
        )
    );

    static final UVModel LEFT_ELBOW = new UVModel(() -> namespace, "left_elbow").addElement(
        new UVElement(
            new ElementVector(4F, 2F, 4F).div(DIV_FACTOR),
            new ElementVector(0F, 0F, 0F).div(DIV_FACTOR),
            new UVSpace(4, 2, 4),
            UVElement.ColorType.RGB,
            faces(
                UVFace.NORTH, new UVPos(36, 57),
                UVFace.SOUTH, new UVPos(44, 57),
                UVFace.EAST, new UVPos(32, 57),
                UVFace.WEST, new UVPos(40, 57),
                UVFace.DOWN, ring(32, 4, 4, 58, true),
                UVFace.UP, ring(32, 4, 4, 57, false)
            )
        )
    ).addElement(
        new UVElement(
            new ElementVector(4F, 2F, 4F).div(DIV_FACTOR).inflate(0.25F),
            new ElementVector(0F, 0F, 0F).div(DIV_FACTOR),
            new UVSpace(4, 2, 4),
            UVElement.ColorType.COMPLEX_ARGB,
            faces(
                UVFace.NORTH, new UVPos(52, 57),
                UVFace.SOUTH, new UVPos(60, 57),
                UVFace.EAST, new UVPos(48, 57),
                UVFace.WEST, new UVPos(56, 57),
                UVFace.DOWN, clearRing(),
                UVFace.UP, clearRing()
            )
        )
    );

    static final UVModel SLIM_RIGHT_ELBOW = new UVModel(() -> namespace, "right_slim_elbow").addElement(
        new UVElement(
            new ElementVector(3F, 2F, 4F).div(DIV_FACTOR),
            new ElementVector(0F, 0F, 0F).div(DIV_FACTOR),
            new UVSpace(3, 2, 4),
            UVElement.ColorType.RGB,
            faces(
                UVFace.NORTH, new UVPos(44, 25),
                UVFace.SOUTH, new UVPos(51, 25),
                UVFace.EAST, new UVPos(40, 25),
                UVFace.WEST, new UVPos(47, 25),
                UVFace.DOWN, ring(40, 3, 4, 26, true),
                UVFace.UP, ring(40, 3, 4, 25, false)
            )
        )
    ).addElement(
        new UVElement(
            new ElementVector(3F, 2F, 4F).div(DIV_FACTOR).inflate(0.25F),
            new ElementVector(0F, 0F, 0F).div(DIV_FACTOR),
            new UVSpace(3, 2, 4),
            UVElement.ColorType.COMPLEX_ARGB,
            faces(
                UVFace.NORTH, new UVPos(44, 41),
                UVFace.SOUTH, new UVPos(51, 41),
                UVFace.EAST, new UVPos(40, 41),
                UVFace.WEST, new UVPos(47, 41),
                UVFace.DOWN, clearRing(),
                UVFace.UP, clearRing()
            )
        )
    );

    static final UVModel SLIM_LEFT_ELBOW = new UVModel(() -> namespace, "left_slim_elbow").addElement(
        new UVElement(
            new ElementVector(3F, 2F, 4F).div(DIV_FACTOR),
            new ElementVector(0F, 0F, 0F).div(DIV_FACTOR),
            new UVSpace(3, 2, 4),
            UVElement.ColorType.RGB,
            faces(
                UVFace.NORTH, new UVPos(36, 57),
                UVFace.SOUTH, new UVPos(43, 57),
                UVFace.EAST, new UVPos(32, 57),
                UVFace.WEST, new UVPos(39, 57),
                UVFace.DOWN, ring(32, 3, 4, 58, true),
                UVFace.UP, ring(32, 3, 4, 57, false)
            )
        )
    ).addElement(
        new UVElement(
            new ElementVector(3F, 2F, 4F).div(DIV_FACTOR).inflate(0.25F),
            new ElementVector(0F, 0F, 0F).div(DIV_FACTOR),
            new UVSpace(3, 2, 4),
            UVElement.ColorType.COMPLEX_ARGB,
            faces(
                UVFace.NORTH, new UVPos(52, 57),
                UVFace.SOUTH, new UVPos(59, 57),
                UVFace.EAST, new UVPos(48, 57),
                UVFace.WEST, new UVPos(55, 57),
                UVFace.DOWN, clearRing(),
                UVFace.UP, clearRing()
            )
        )
    );

    static final UVModel RIGHT_KNEE = new UVModel(() -> namespace, "right_knee").addElement(
        new UVElement(
            new ElementVector(4F, 2F, 4F).div(DIV_FACTOR),
            new ElementVector(0F, 0F, 0F).div(DIV_FACTOR),
            new UVSpace(4, 2, 4),
            UVElement.ColorType.RGB,
            faces(
                UVFace.NORTH, new UVPos(4, 25),
                UVFace.SOUTH, new UVPos(12, 25),
                UVFace.EAST, new UVPos(0, 25),
                UVFace.WEST, new UVPos(8, 25),
                UVFace.DOWN, ring(0, 4, 4, 26, true),
                UVFace.UP, ring(0, 4, 4, 25, false)
            )
        )
    ).addElement(
        new UVElement(
            new ElementVector(4F, 2F, 4F).div(DIV_FACTOR).inflate(0.25F),
            new ElementVector(0F, 0F, 0F).div(DIV_FACTOR),
            new UVSpace(4, 2, 4),
            UVElement.ColorType.COMPLEX_ARGB,
            faces(
                UVFace.NORTH, new UVPos(4, 41),
                UVFace.SOUTH, new UVPos(12, 41),
                UVFace.EAST, new UVPos(0, 41),
                UVFace.WEST, new UVPos(8, 41),
                UVFace.DOWN, clearRing(),
                UVFace.UP, clearRing()
            )
        )
    );

    static final UVModel LEFT_KNEE = new UVModel(() -> namespace, "left_knee").addElement(
        new UVElement(
            new ElementVector(4F, 2F, 4F).div(DIV_FACTOR),
            new ElementVector(0F, 0F, 0F).div(DIV_FACTOR),
            new UVSpace(4, 2, 4),
            UVElement.ColorType.RGB,
            faces(
                UVFace.NORTH, new UVPos(20, 57),
                UVFace.SOUTH, new UVPos(28, 57),
                UVFace.EAST, new UVPos(16, 57),
                UVFace.WEST, new UVPos(24, 57),
                UVFace.DOWN, ring(16, 4, 4, 58, true),
                UVFace.UP, ring(16, 4, 4, 57, false)
            )
        )
    ).addElement(
        new UVElement(
            new ElementVector(4F, 2F, 4F).div(DIV_FACTOR).inflate(0.25F),
            new ElementVector(0F, 0F, 0F).div(DIV_FACTOR),
            new UVSpace(4, 2, 4),
            UVElement.ColorType.COMPLEX_ARGB,
            faces(
                UVFace.NORTH, new UVPos(4, 57),
                UVFace.SOUTH, new UVPos(12, 57),
                UVFace.EAST, new UVPos(0, 57),
                UVFace.WEST, new UVPos(8, 57),
                UVFace.DOWN, clearRing(),
                UVFace.UP, clearRing()
            )
        )
    );

    static final UVModel CAPE = new UVModel(() -> namespace, "cape").addElement(
        new UVElement(
            new ElementVector(10F, 16F, 1F).div(DIV_FACTOR),
            new ElementVector(0F, -8F, 0.5F).div(DIV_FACTOR),
            new UVSpace(10, 16, 1),
            UVElement.ColorType.RGB,
            faces(
                UVFace.NORTH, new UVPos(12, 1),
                UVFace.SOUTH, new UVPos(1, 1),
                UVFace.EAST, new UVPos(11, 1),
                UVFace.WEST, new UVPos(0, 1),
                UVFace.UP, new UVPos(1, 0),
                UVFace.DOWN, new UVPos(11, 0)
            )
        )
    );

/** A model and the centre of its box relative to the model's origin, in blocks. */
record Shape(@NotNull UVModel model, @NotNull Vector3f center) {
    }

    /** The model and the centre of its inner box (BetterModel gives each box by its centre, in skin pixels). */
    private static @NotNull Shape shape(@NotNull UVModel model, float x, float y, float z) {
        return new Shape(model, new Vector3f(x, y, z).div(DIV_FACTOR));
    }

    /** The model drawn for each piece of the emote figure. */
    static @Nullable Shape of(@NotNull String piece, boolean slim) {
        return switch (piece) {
            case "head" -> shape(HEAD, 0F, 4F, 0F);
            case "chest" -> shape(CHEST, 0F, 2F, 0F);
            case "waist" -> shape(WAIST, 0F, 2F, 0F);
            case "hip" -> shape(HIP, 0F, 2F, 0F);
            case "rarmU" -> shape(slim ? SLIM_RIGHT_ARM : RIGHT_ARM, 0F, 3F, 0F);
            case "rarmL" -> shape(slim ? SLIM_RIGHT_FOREARM : RIGHT_FOREARM, 0F, -3F, 0F);
            case "larmU" -> shape(slim ? SLIM_LEFT_ARM : LEFT_ARM, 0F, 3F, 0F);
            case "larmL" -> shape(slim ? SLIM_LEFT_FOREARM : LEFT_FOREARM, 0F, -3F, 0F);
            case "rlegU" -> shape(RIGHT_LEG, 0F, 3F, 0F);
            case "rlegL" -> shape(RIGHT_FORELEG, 0F, -3F, 0F);
            case "llegU" -> shape(LEFT_LEG, 0F, 3F, 0F);
            case "llegL" -> shape(LEFT_FORELEG, 0F, -3F, 0F);
            case "rarmJ" -> shape(slim ? SLIM_RIGHT_ELBOW : RIGHT_ELBOW, 0F, 0F, 0F);
            case "larmJ" -> shape(slim ? SLIM_LEFT_ELBOW : LEFT_ELBOW, 0F, 0F, 0F);
            case "rlegJ" -> shape(RIGHT_KNEE, 0F, 0F, 0F);
            case "llegJ" -> shape(LEFT_KNEE, 0F, 0F, 0F);
            default -> null;
        };
    }

    /** The skin plus the painted inner faces (see {@link #ring}). */
    static @NotNull BufferedImage withRings(@NotNull BufferedImage skin) {
        var canvas = new BufferedImage(64, ringY + 4, BufferedImage.TYPE_INT_ARGB);
        for (int x = 0; x < Math.min(64, skin.getWidth()); x++)
            for (int y = 0; y < Math.min(64, skin.getHeight()); y++) canvas.setRGB(x, y, skin.getRGB(x, y));
        for (var f : RING_FILLS.values()) {
            if (f.row() < 0) continue;
            for (int i = 0; i < f.w(); i++) {
                for (int j = 0; j < f.d(); j++) {
                    int toFront = f.bottom() ? j : f.d() - 1 - j;
                    int toBack = f.d() - 1 - toFront;
                    int toEast = i;
                    int toWest = f.w() - 1 - i;
                    int side = f.bottom() ? f.d() - 1 - j : j;
                    int min = Math.min(Math.min(toFront, toBack), Math.min(toEast, toWest));
                    int color;
                    if (min == toFront) color = rgbOrClear(skin, f.u() + f.d() + i, f.row());
                    else if (min == toBack) color = rgbOrClear(skin, f.u() + 2 * f.d() + f.w() + (f.w() - 1 - i), f.row());
                    else if (min == toEast) color = rgbOrClear(skin, f.u() + side, f.row());
                    else color = rgbOrClear(skin, f.u() + f.d() + f.w() + (f.d() - 1 - side), f.row());
                    canvas.setRGB(f.x() + i, f.y() + j, color);
                }
            }
        }
        return canvas;
    }

    private static int rgbOrClear(@NotNull BufferedImage image, int x, int y) {
        return x >= 0 && x < image.getWidth() && y >= 0 && y < image.getHeight() ? image.getRGB(x, y) : 0;
    }

    /** Every file of the limb models: models, item definitions and the two pixel textures. */
    static void write(@NotNull Consumer<UVByteBuilder> sink) {
        for (var model : new UVModel[]{ HEAD, CHEST, WAIST, HIP, LEFT_LEG, LEFT_FORELEG, RIGHT_LEG, RIGHT_FORELEG, LEFT_ARM, LEFT_FOREARM,
            RIGHT_ARM, RIGHT_FOREARM, SLIM_LEFT_ARM, SLIM_LEFT_FOREARM, SLIM_RIGHT_ARM, SLIM_RIGHT_FOREARM, RIGHT_ELBOW, LEFT_ELBOW,
            SLIM_RIGHT_ELBOW, SLIM_LEFT_ELBOW, RIGHT_KNEE, LEFT_KNEE }) {
            model.asJson().forEach(sink);
        }
        sink.accept(UVTextureName.DEFAULT.normalPixel(namespace));
        sink.accept(UVTextureName.DEFAULT.translucentPixel(namespace));
    }
}
