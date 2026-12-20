package com.suebern.kinemote.skin;

import org.jetbrains.annotations.NotNull;

record Limb(int u, int v, int outerU, int outerV, int width, int height, int depth) {
    static @NotNull Limb of(@NotNull String name, boolean slim) {
        int armWidth = slim ? 3 : 4;
        return switch (name) {
            case "head" -> new Limb(0, 0, 32, 0, 8, 8, 8);
            case "torso" -> new Limb(16, 16, 16, 32, 8, 12, 4);
            case "rarm" -> new Limb(40, 16, 40, 32, armWidth, 12, 4);
            case "larm" -> new Limb(32, 48, 48, 48, armWidth, 12, 4);
            case "rleg" -> new Limb(0, 16, 0, 32, 4, 12, 4);
            case "lleg" -> new Limb(16, 48, 0, 48, 4, 12, 4);
            default -> throw new IllegalArgumentException(name);
        };
    }

    static int @NotNull [] @NotNull [] faces(int u, int v, int width, int height, int depth) {
        return new int[][] {
            { u + depth, v, width, depth },
            { u + depth + width, v, width, depth },
            { u, v + depth, depth, height },
            { u + depth, v + depth, width, height },
            { u + depth + width, v + depth, depth, height },
            { u + 2 * depth + width, v + depth, width, height }
        };
    }

    int @NotNull [] @NotNull [] baseFaces() {
        return faces(u, v, width, height, depth);
    }

    int @NotNull [] @NotNull [] outerFaces() {
        return faces(outerU, outerV, width, height, depth);
    }
}
