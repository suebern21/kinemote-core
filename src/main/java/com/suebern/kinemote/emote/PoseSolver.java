package com.suebern.kinemote.emote;

import com.suebern.kinemote.rig.Pose;
import com.suebern.kinemote.rig.Rig;
import org.joml.Quaternionf;
import org.joml.Vector3f;

final class PoseSolver {
    private static final float S = Rig.S;
    private static final float PX = Rig.PX;
    private static final float RAD = (float) (180 / Math.PI);

    private static final float LIMB_HALF = 2 * S / 16F, SLIM_ARM_HALF = 1.5F * S / 16F;

    private static final float JOINT_HEIGHT = 2 * S / 16F;
    private static final float JOINT_MIN = 0.01F;

    private static final float JOINT_SIDE = 1.0F; // the limb's own width; Seams sets the elbow a fixed step inside it

    private static final float JOINT_SEAM = 0.005F * S / 16F;
    private static final float JOINT_MAX_BEND = (float) Math.toRadians(179);

    private static final Vector3f TORSO_CENTER = Rig.internal(0, 16.875F, 0);
    private static final Vector3f WAIST_PIVOT = Rig.internal(0, 15, 0);
    private static final Vector3f CHEST_PIVOT = Rig.internal(0, 18.75F, 0);

    private final Vector3f R_ARM_CENTER, R_FOREARM_PIVOT, L_ARM_CENTER, L_FOREARM_PIVOT;
    private static final Vector3f R_LEG_CENTER = Rig.internal(1.875F, 5.625F, 0), R_FORELEG_PIVOT = Rig.internal(1.875F, 5.625F, 0);
    private static final Vector3f L_LEG_CENTER = Rig.internal(-1.875F, 5.625F, 0), L_FORELEG_PIVOT = Rig.internal(-1.875F, 5.625F, 0);

    private final EmoteData emote;
    private final Pose pose;
    private final boolean bends;
    private final float armHalf;
    private final Quaternionf q = new Quaternionf();
    private final Vector3f euler = new Vector3f(), tmp = new Vector3f();

    PoseSolver(EmoteData emote, Pose pose, boolean bends, boolean slim) {
        this.emote = emote;
        this.pose = pose;
        this.bends = bends;
        this.armHalf = slim ? SLIM_ARM_HALF : LIMB_HALF;
        // The elbow sits where the two halves of the arm meet (same point as the rig's forearm and elbow nodes).
        float armX = slim ? Rig.ARM_X_SLIM : Rig.ARM_X;
        R_ARM_CENTER = Rig.internal(armX, Rig.ELBOW_Y, 0);
        R_FOREARM_PIVOT = Rig.internal(armX, Rig.ELBOW_Y, 0);
        L_ARM_CENTER = Rig.internal(-armX, Rig.ELBOW_Y, 0);
        L_FOREARM_PIVOT = Rig.internal(-armX, Rig.ELBOW_Y, 0);
    }

    private float v(EmoteData.Part part, EmoteData.Axis axis, int tick, boolean loop, float current) {
        return part == null ? current : emote.value(axis, tick, loop, current);
    }

    void sample(int tick, boolean loop) {
        var body = emote.part("body");
        if (body != null) {
            float px = v(body, body.x, tick, loop, 0), py = v(body, body.y, tick, loop, 0), pz = v(body, body.z, tick, loop, 0);
            float rx = v(body, body.pitch, tick, loop, 0), ry = v(body, body.yaw, tick, loop, 0), rz = v(body, body.roll, tick, loop, 0);
            pose.set(Rig.BODY, -px, py, -pz, -rx * RAD, ry * RAD, -rz * RAD, 1, 1, 1);
            float sx = v(body, body.scaleX, tick, loop, 1), sy = v(body, body.scaleY, tick, loop, 1), sz = v(body, body.scaleZ, tick, loop, 1);
            pose.set(Rig.SCALE, 0, 0, 0, 0, 0, 0, sx, sy, sz);
        }
        part(tick, loop, "head", Rig.E_HEAD, 0, 0, 0);
        part(tick, loop, "torso", Rig.TORSO, 0, 0, 0);
        part(tick, loop, "rightArm", Rig.R_ARM, -5, 2, 0);
        part(tick, loop, "leftArm", Rig.L_ARM, 5, 2, 0);
        part(tick, loop, "rightLeg", Rig.R_LEG, -1.9F, 12, 0.1F);
        part(tick, loop, "leftLeg", Rig.L_LEG, 1.9F, 12, 0.1F);
        if (!bends) {
            for (var joint : new int[] { Rig.R_ELBOW, Rig.L_ELBOW, Rig.R_KNEE, Rig.L_KNEE })
                pose.set(joint, 0, 0, 0, 0, 0, 0, 1, JOINT_MIN, 1);
            return;
        }

        var torso = emote.part("torso");
        float bodyAxis = bendValue(body, true, tick, loop), bodyBend = bendValue(body, false, tick, loop);
        float meshAxis = bodyAxis + bendValue(torso, true, tick, loop), meshBend = bodyBend + bendValue(torso, false, tick, loop);
        if (hasBend(body) || hasBend(torso)) {
            bendAround(Rig.WAIST, meshAxis, meshBend / 2, true, TORSO_CENTER, WAIST_PIVOT);
            bendAround(Rig.CHEST, meshAxis, meshBend / 2, true, TORSO_CENTER, CHEST_PIVOT);
        }
        if (hasBend(body)) {
            bendAround(Rig.UPPER, bodyAxis, bodyBend, true, TORSO_CENTER, TORSO_CENTER);
        }
        limbBend(tick, loop, "rightArm", Rig.R_FOREARM, Rig.R_ELBOW, armHalf, R_ARM_CENTER, R_FOREARM_PIVOT);
        limbBend(tick, loop, "leftArm", Rig.L_FOREARM, Rig.L_ELBOW, armHalf, L_ARM_CENTER, L_FOREARM_PIVOT);
        limbBend(tick, loop, "rightLeg", Rig.R_FORELEG, Rig.R_KNEE, LIMB_HALF, R_LEG_CENTER, R_FORELEG_PIVOT);
        limbBend(tick, loop, "leftLeg", Rig.L_FORELEG, Rig.L_KNEE, LIMB_HALF, L_LEG_CENTER, L_FORELEG_PIVOT);
    }

    private boolean hasBend(EmoteData.Part part) {
        return part != null && (part.bend.enabled || part.bendDirection.enabled);
    }

    private float bendValue(EmoteData.Part part, boolean axis, int tick, boolean loop) {
        if (part == null) return 0;
        return emote.value(axis ? part.bendDirection : part.bend, tick, loop, 0);
    }

    private void part(int tick, boolean loop, String name, int bone, float dx, float dy, float dz) {
        var p = emote.part(name);
        if (p == null) return;
        float x = v(p, p.x, tick, loop, dx) - dx, y = v(p, p.y, tick, loop, dy) - dy, z = v(p, p.z, tick, loop, dz) - dz;
        float rx = v(p, p.pitch, tick, loop, 0), ry = v(p, p.yaw, tick, loop, 0), rz = v(p, p.roll, tick, loop, 0);
        float sx = v(p, p.scaleX, tick, loop, 1), sy = v(p, p.scaleY, tick, loop, 1), sz = v(p, p.scaleZ, tick, loop, 1);
        pose.set(bone, x * PX, -y * PX, -z * PX, rx * RAD, -ry * RAD, -rz * RAD, sx, sy, sz);
    }

    private void limbBend(int tick, boolean loop, String name, int bone, int joint, float halfX, Vector3f center, Vector3f pivot) {
        var p = emote.part(name);
        float axis = 0, bend = 0;
        if (hasBend(p)) {
            axis = bendValue(p, true, tick, loop);
            bend = bendValue(p, false, tick, loop);
            bendAround(bone, axis, bend, false, center, pivot);
        }

        float before = bend, after = bend;
        if (hasBend(p)) {
            before = bendValue(p, false, Math.max(0, tick - 1), loop);
            after = bendValue(p, false, tick + 1, loop);
        }
        jointPiece(joint, axis, bend, before, after, halfX, center, pivot);
    }

    private float[] tickSlack(float bend, float before, float after) {
        float a = Math.min(Math.abs(bend), JOINT_MAX_BEND), across = 0, along = 0;
        for (float other : new float[] { before, after }) {
            float b = Math.min(Math.abs(other), JOINT_MAX_BEND), mid = (a + b) / 2;
            across = Math.max(across, (float) (Math.cos(mid / 2) - (Math.cos(a / 2) + Math.cos(b / 2)) / 2));
            along = Math.max(along, (float) (Math.sin(mid / 2) - (Math.sin(a / 2) + Math.sin(b / 2)) / 2));
        }
        return new float[] { Math.max(0, across) * LIMB_HALF, Math.max(0, along) * LIMB_HALF };
    }

    private void jointPiece(int joint, float axis, float bend, float before, float after, float halfX,
                            Vector3f center, Vector3f pivot) {
        float half = Math.min(Math.abs(bend), JOINT_MAX_BEND) / 2;
        if (half < 1E-4F) {
            pose.set(joint, 0, 0, 0, 0, 0, 0, 1, JOINT_MIN, 1);
            return;
        }
        float nx = (float) Math.cos(axis), nz = (float) Math.sin(axis);

        q.identity().rotateAxis(bend, nx, 0, -nz);
        pivot.sub(center, tmp);
        q.transform(tmp).add(center).sub(pivot);
        float dx = tmp.x, dy = tmp.y, dz = tmp.z;

        float[] box = hull(nx, nz, bend, halfX, dx, dy, dz);
        float minX = box[0], minY = box[1], minZ = box[2], maxX = box[3], maxY = box[4], maxZ = box[5];
        float spanX = maxX - minX, spanY = maxY - minY, spanZ = maxZ - minZ;
        tmp.set((minX + maxX) / 2, (minY + maxY) / 2, (minZ + maxZ) / 2);
        q.identity().rotateAxis(bend / 2, nx, 0, -nz);
        q.transform(tmp);
        float px = tmp.x, py = tmp.y, pz = tmp.z;
        q.getEulerAnglesZYX(euler);

        var slack = tickSlack(bend, before, after);
        // Resource-pack mode: the elbow is exactly the box around the two limb ends of this tick, as wide and as thick as the
        // limb; the depth shader draws it a hair behind the limbs where they overlap. Heads mode (no shader) keeps its margins.
        boolean exact = com.suebern.kinemote.render.Seams.packSameWidth();
        float across = exact ? 0F : JOINT_SEAM + slack[0];
        float along = exact ? 0F : slack[1];
        float scaleX = Math.max(JOINT_MIN, (spanX * (1 + (JOINT_SIDE - 1) * nx * nx) + 2 * across * nz * nz) / (2 * halfX));
        float scaleY = Math.max(JOINT_MIN, (spanY + 2 * along) / JOINT_HEIGHT);
        float scaleZ = Math.max(JOINT_MIN, (spanZ * (1 + (JOINT_SIDE - 1) * nz * nz) + 2 * across * nx * nx) / (2 * LIMB_HALF));
        if (exact) {
            // Across the bend the box around the two ends gets thinner as the joint bends (2·h·cos of half the bend): the elbow
            // looked smaller than the arm. It keeps the limb's full width and thickness at any angle; the depth shader hides it
            // wherever it runs inside the limbs.
            scaleX = Math.max(scaleX, 1F);
            scaleZ = Math.max(scaleZ, 1F);
        }
        // The box drawn for a piece is centred on its position (a head, or a block, both centred). The resource-pack model of
        // BetterModelAnim had its origin on the bottom face, which is why it was lifted half its height here; with centred boxes
        // that lift put the whole elbow piece half a piece too high and left the outer wedge of every bend open.
        pose.set(joint, px, py, pz, euler.x * RAD, euler.y * RAD, euler.z * RAD, scaleX, scaleY, scaleZ);
    }

    /** Box around the two end faces of a joint bent by {@code bend}, in the frame turned half way: min x, y, z then max x, y, z. */
    private float[] hull(float nx, float nz, float bend, float halfX, float dx, float dy, float dz) {
        float minX = Float.MAX_VALUE, minY = Float.MAX_VALUE, minZ = Float.MAX_VALUE;
        float maxX = -Float.MAX_VALUE, maxY = -Float.MAX_VALUE, maxZ = -Float.MAX_VALUE;
        var turned = new Quaternionf().rotateAxis(bend / 2, nx, 0, -nz).conjugate();
        var full = new Quaternionf().rotateAxis(bend, nx, 0, -nz);
        var c3 = new Vector3f();
        for (int c = 0; c < 8; c++) {
            float cx = (c & 1) == 0 ? -halfX : halfX, cz = (c & 2) == 0 ? -LIMB_HALF : LIMB_HALF;
            c3.set(cx, 0, cz);
            if ((c & 4) != 0) full.transform(c3).add(dx, dy, dz);
            turned.transform(c3);
            minX = Math.min(minX, c3.x); maxX = Math.max(maxX, c3.x);
            minY = Math.min(minY, c3.y); maxY = Math.max(maxY, c3.y);
            minZ = Math.min(minZ, c3.z); maxZ = Math.max(maxZ, c3.z);
        }
        return new float[] { minX, minY, minZ, maxX, maxY, maxZ };
    }

    private void bendAround(int bone, float axis, float bend, boolean down, Vector3f center, Vector3f pivot) {
        bendAround(bone, axis, bend, down, center, pivot, 1, 1, 1);
    }

    private void bendAround(int bone, float axis, float bend, boolean down, Vector3f center, Vector3f pivot,
                            float sx, float sy, float sz) {
        float nx = (float) Math.cos(axis), nz = (float) Math.sin(axis) * (down ? -1 : 1);

        q.identity().rotateAxis(bend, nx, 0, -nz);
        q.getEulerAnglesZYX(euler);

        pivot.sub(center, tmp);
        q.transform(tmp).add(center).sub(pivot);
        pose.set(bone, tmp.x, tmp.y, tmp.z, euler.x * RAD, euler.y * RAD, euler.z * RAD, sx, sy, sz);
    }
}
