package com.suebern.kinemote.rig;

import org.joml.Vector3f;

import java.util.List;

public final class Rig {
    public static final float S = 0.9375F;
    public static final float PX = S / 16F;

    public static final int SCALE = 0, BODY = 1, TORSO = 2, UPPER = 3, E_HEAD = 4, R_ARM = 5, L_ARM = 6, R_LEG = 7, L_LEG = 8,
        HIP = 9, WAIST = 10, CHEST = 11, HEAD = 12,
        R_UARM = 13, R_FOREARM = 14, R_ELBOW = 15, L_UARM = 16, L_FOREARM = 17, L_ELBOW = 18,
        R_ULEG = 19, R_FORELEG = 20, R_KNEE = 21, L_ULEG = 22, L_FORELEG = 23, L_KNEE = 24;
    public static final int NODES = 25;

    static final int[] PARENT = {
        -1, SCALE, BODY, BODY, UPPER, UPPER, UPPER, BODY, BODY,
        TORSO, HIP, WAIST, E_HEAD,
        R_ARM, R_ARM, R_ARM, L_ARM, L_ARM, L_ARM,
        R_LEG, R_LEG, R_LEG, L_LEG, L_LEG, L_LEG
    };

    /**
     * Where the forearm bends: the middle of the arm (vanilla y 18, its 12 px split in two) and the arm's own centre line (vanilla x 6, or
     * 5.5 for slim arms). It used to be (5, 16.5), off the real meeting faces by 0.4 px down and 0.7 px (0.2 slim) inwards, so the
     * forearm turned around the wrong point and the elbow opened a hole on the outside of every bend.
     */
    public static final float ARM_X = 6 * S, ARM_X_SLIM = 5.5F * S, ELBOW_Y = 18 * S;

    private static final float[][] ORIGIN_BB = {
        { 0, 0, 0 }, { 0, 11.2F, 0 }, { 0, 22.5F, 0 }, { 0, 16.875F, 0 }, { 0, 22.5F, 0 },
        { 4.6875F, 20.625F, 0 }, { -4.6875F, 20.625F, 0 }, { 1.875F, 11.25F, 0 }, { -1.875F, 11.25F, 0 },
        { 0, 11.25F, 0 }, { 0, 15, 0 }, { 0, 18.75F, 0 }, { 0, 22.5F, 0 },
        { ARM_X, ELBOW_Y, 0 }, { ARM_X, ELBOW_Y, 0 }, { ARM_X, ELBOW_Y, 0 }, { -ARM_X, ELBOW_Y, 0 }, { -ARM_X, ELBOW_Y, 0 }, { -ARM_X, ELBOW_Y, 0 },
        { 1.875F, 5.625F, 0 }, { 1.875F, 5.625F, 0 }, { 1.875F, 5.625F, 0 },
        { -1.875F, 5.625F, 0 }, { -1.875F, 5.625F, 0 }, { -1.875F, 5.625F, 0 }
    };

    private static final Vector3f[] ORIGIN = new Vector3f[NODES], ORIGIN_SLIM = new Vector3f[NODES];

    static {
        for (int i = 0; i < NODES; i++) {
            ORIGIN[i] = internal(ORIGIN_BB[i][0], ORIGIN_BB[i][1], ORIGIN_BB[i][2]);
            float x = ORIGIN_BB[i][0];
            boolean arm = i >= R_UARM && i <= L_ELBOW;
            ORIGIN_SLIM[i] = internal(arm ? Math.signum(x) * ARM_X_SLIM : x, ORIGIN_BB[i][1], ORIGIN_BB[i][2]);
        }
    }

    public static Vector3f internal(float bx, float by, float bz) {
        return new Vector3f(-bx / 16F, by / 16F, -bz / 16F);
    }

    public static int parent(int node) {
        return PARENT[node];
    }

    public static Vector3f origin(int node) {
        return ORIGIN[node];
    }

    public static Vector3f origin(int node, boolean slim) {
        return slim ? ORIGIN_SLIM[node] : ORIGIN[node];
    }

    public enum Kind {
        HEAD,

        LIMB,

        JOINT
    }

    public record Piece(String name, int node, String key, Kind kind, Vector3f center, float w, float h, float d, String blockKey) {
    }

    private static Piece limb(String name, int node, String key, float cx, float cy, float w, float h, float d) {
        return new Piece(name, node, key, Kind.LIMB, internal(cx, cy, 0), w / 16F, h / 16F, d / 16F, key);
    }

    private static Piece joint(String name, int node, String key, float ox, float oy, boolean arm, boolean slim) {
        float s = PX;
        float half = (arm && slim) ? 1.5F * s : 2 * s;
        return new Piece(name, node, key, Kind.JOINT, internal(ox, oy, 0), 2 * half, 2 * s, 4 * s, null);
    }

    private static final List<Piece> NORMAL = build(false), SLIM = build(true);

    public static List<Piece> pieces(boolean slim) {
        return slim ? SLIM : NORMAL;
    }

    private static List<Piece> build(boolean slim) {
        float armW = 3.75F * (slim ? 0.75F : 1F), armCx = 3.75F + armW / 2;
        return List.of(
            limb("hip", HIP, "torso8", 0, 13.125F, 7.5F, 3.75F, 3.75F),
            limb("waist", WAIST, "torso4", 0, 16.875F, 7.5F, 3.75F, 3.75F),
            limb("chest", CHEST, "torso0", 0, 20.625F, 7.5F, 3.75F, 3.75F),
            new Piece("head", HEAD, null, Kind.HEAD, internal(0, 26.25F, 0), 7.5F / 16F, 7.5F / 16F, 7.5F / 16F, null),
            limb("rarmU", R_UARM, "rarmU", armCx, 19.6875F, armW, 5.625F, 3.75F),
            limb("rarmL", R_FOREARM, "rarmL", armCx, 14.0625F, armW, 5.625F, 3.75F),
            limb("larmU", L_UARM, "larmU", -armCx, 19.6875F, armW, 5.625F, 3.75F),
            limb("larmL", L_FOREARM, "larmL", -armCx, 14.0625F, armW, 5.625F, 3.75F),
            limb("rlegU", R_ULEG, "rlegU", 1.875F, 8.4375F, 3.75F, 5.625F, 3.75F),
            limb("rlegL", R_FORELEG, "rlegL", 1.875F, 2.8125F, 3.75F, 5.625F, 3.75F),
            limb("llegU", L_ULEG, "llegU", -1.875F, 8.4375F, 3.75F, 5.625F, 3.75F),
            limb("llegL", L_FORELEG, "llegL", -1.875F, 2.8125F, 3.75F, 5.625F, 3.75F),
            joint("rarmJ", R_ELBOW, "rarmJ", slim ? ARM_X_SLIM : ARM_X, ELBOW_Y, true, slim),
            joint("larmJ", L_ELBOW, "larmJ", -(slim ? ARM_X_SLIM : ARM_X), ELBOW_Y, true, slim),
            joint("rlegJ", R_KNEE, "rlegJ", 1.875F, 5.625F, false, slim),
            joint("llegJ", L_KNEE, "llegJ", -1.875F, 5.625F, false, slim)
        );
    }

    public static final Vector3f RIGHT_HAND = internal(5.625F, 10.875F, 0), LEFT_HAND = internal(-5.625F, 10.875F, 0);
}
