package com.suebern.kinemote.pack;

import org.jetbrains.annotations.NotNull;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Map;

/**
 * Depth ladder for the resource-pack mode (Minecraft 1.21.5 only).
 *
 * <p>Pieces of the limb model that touch share planes, and the client cannot tell which one to draw in front, so they flicker. The
 * heads mode fixes it by making each piece a hair narrower than the one it touches; the pack mode does it in the vertex shader
 * instead and every piece keeps the same width. Each piece's model uses its own copy of the one-colour pixel texture, whose colour
 * carries the piece's rank (a few units below white on green and blue, 1 % at most: unseen). {@code entity.vsh} reads that colour at the
 * vertex, pushes the vertex away from the eye by {@code rank} steps along its line of sight (so nothing moves or changes size
 * on screen) and divides the colour back out, so the skin keeps its
 * exact colours. Anything else drawn with that shader (mobs, armour, items) never has such a texel and is not touched.
 *
 * <p>All of it lives in a pack overlay for pack format 55, the one of 1.21.5: other versions load their shader files in another way
 * and would refuse this one, so they simply get the plain pack. A client running shader packs (Iris, OptiFine) replaces this shader
 * and does without it.
 */
public final class DepthShader {
    private DepthShader() {
    }

    static final String OVERLAY = "kinemote_depth_1_21_5";

    /**
     * One step pushes a vertex this far away from the eye, in blocks, along its own line of sight: the point stays on the same spot
     * of the screen and only its depth changes, by the same distance near or far. A fixed number of depth-buffer steps did not do:
     * at a few blocks it came to well under a thousandth of a block, less than an elbow tilts out of line with the arm while the
     * client blends a fast bend between two ticks, so the elbow's side showed through the arm's for a moment.
     */
    private static final String STEP = "0.0008";

    /** The vertex shader of 1.21.5 (core/entity.vsh) with the depth ladder added; everything else is vanilla's own. */
    /** Test switch (pack.yml {@code depth-shader-debug}): tints every ranked piece red so it can be seen that the shader runs. */
    public static volatile boolean debug;

    static String vertex() {
        return debug ? VERTEX.replace("vertexColor.rgb /= texel.rgb; }", "vertexColor.rgb /= texel.rgb; vertexColor.gb *= 0.3; }") : VERTEX;
    }

    static final String VERTEX = """
        #version 150

        #moj_import <minecraft:light.glsl>
        #moj_import <minecraft:fog.glsl>

        in vec3 Position;
        in vec4 Color;
        in vec2 UV0;
        in ivec2 UV1;
        in ivec2 UV2;
        in vec3 Normal;

        uniform sampler2D Sampler0;
        uniform sampler2D Sampler1;
        uniform sampler2D Sampler2;

        uniform mat4 ModelViewMat;
        uniform mat4 ProjMat;
        uniform mat4 TextureMat;
        uniform int FogShape;

        uniform vec3 Light0_Direction;
        uniform vec3 Light1_Direction;

        out float vertexDistance;
        out vec4 vertexColor;
        out vec4 lightMapColor;
        out vec4 overlayColor;
        out vec2 texCoord0;

        void main() {
            // Kinemote depth ladder: the texel under this vertex says which rank the piece has (white = none).
            vec4 texel = texelFetch(Sampler0, ivec2(UV0 * vec2(textureSize(Sampler0, 0))), 0);
            ivec3 gap = ivec3(255) - ivec3(texel.rgb * 255.0 + 0.5);
            int rank = gap.g * 4 + gap.b;
            bool ranked = rank > 0 && gap.r == 0 && gap.g <= 3 && gap.b <= 3 && gap.g >= 0 && gap.b >= 0;
            vec4 kmView = ModelViewMat * vec4(Position, 1.0);
            if (ranked) {
                float kmDist = length(kmView.xyz);
                if (kmDist > 1.0e-4) kmView.xyz *= 1.0 + float(rank) * %STEP% / kmDist;
            }
            gl_Position = ProjMat * kmView;

            vertexDistance = fog_distance(Position, FogShape);
        #ifdef NO_CARDINAL_LIGHTING
            vertexColor = Color;
        #else
            vertexColor = minecraft_mix_light(Light0_Direction, Light1_Direction, Normal, Color);
        #endif
            lightMapColor = texelFetch(Sampler2, UV2 / 16, 0);
            overlayColor = texelFetch(Sampler1, UV1, 0);

            texCoord0 = UV0;
        #ifdef APPLY_TEXTURE_MATRIX
            texCoord0 = (TextureMat * vec4(UV0, 0.0, 1.0)).xy;
        #endif

            if (ranked) { vertexColor.rgb /= texel.rgb; }
        }
        """.replace("%STEP%", STEP);

    /** Rank of a piece: the lower, the nearer. Touching pieces never share one. 0 = not marked. */
    static int rank(@NotNull String model) {
        return switch (model) {
            case "right_arm", "right_slim_arm" -> 1;
            case "left_arm", "left_slim_arm" -> 2;
            case "right_forearm", "right_slim_forearm" -> 3;
            case "left_forearm", "left_slim_forearm" -> 4;
            case "right_leg" -> 5;
            case "left_leg" -> 6;
            case "right_foreleg" -> 7;
            case "left_foreleg" -> 8;
            case "right_elbow", "right_slim_elbow" -> 9;
            case "left_elbow", "left_slim_elbow" -> 10;
            case "right_knee" -> 11;
            case "left_knee" -> 12;
            case "chest" -> 13;
            case "waist" -> 14;
            case "hip" -> 15;
            default -> 0;
        };
    }

    /** The one-colour texture of a rank: white with green and blue lowered by the rank's two base-4 digits. */
    static byte @NotNull [] texture(int rank, int alpha) {
        var image = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        int argb = alpha << 24 | 255 << 16 | (255 - (rank >> 2)) << 8 | (255 - (rank & 3));
        for (int x = 0; x < 16; x++) for (int y = 0; y < 16; y++) image.setRGB(x, y, argb);
        try (var out = new ByteArrayOutputStream()) {
            javax.imageio.ImageIO.write(image, "png", out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static final String NORMAL = "kinemote:item/player_limb/normal_pixel";
    static final String TRANSLUCENT = "kinemote:item/player_limb/translucent_pixel";

    /** A model pointed at its rank's textures. Its faces only use the middle of the texture, so a vertex never sits on its edge. */
    static @NotNull String retarget(@NotNull String json, int rank) {
        return json.replace(NORMAL, NORMAL + "_r" + rank).replace(TRANSLUCENT, TRANSLUCENT + "_r" + rank)
            .replace("\"uv\":[0,0,16,16]", "\"uv\":[6,6,10,10]");
    }

    static void textures(@NotNull Map<String, byte[]> into, int rank) {
        into.put("assets/kinemote/textures/item/player_limb/normal_pixel_r" + rank + ".png", texture(rank, 255));
        into.put("assets/kinemote/textures/item/player_limb/translucent_pixel_r" + rank + ".png", texture(rank, 128));
    }
}
