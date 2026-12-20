package com.suebern.kinemote.render;

import com.suebern.kinemote.rig.Pose;
import com.suebern.kinemote.rig.Rig;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.List;

/**
 * Keeps the faces of the rig's pieces from ever lying in one plane, quiet or moving.
 *
 * <p>Every piece gets a fixed place in a ladder of widths: a piece that overlaps another is always a set number of steps narrower on
 * the sides where the two could meet. The steps never change from one tick to the next, so the client's blend between two poses never
 * sweeps a face through its neighbour (the old separator moved pieces only on the ticks where it found a shared plane, and the blend
 * of that jump was itself a flicker). One step is 0.0025 blocks at normal size (0.04 px of skin), which a 24-bit depth buffer still
 * tells apart beyond 20 blocks.
 *
 * <p>Steps per side, x (across the body) then z (front to back); right limbs one quarter step more, so crossed arms or legs never tie;
 * legs half a step more than arms, so a hand on a knee never ties either:
 * <pre>
 *   head, chest           0     0
 *   waist                 1     1
 *   hip                   2     2
 *   upper arm             0     1        upper leg   0.5   1.5
 *   forearm               1     2        lower leg   1.5   2.5
 *   elbow, knee           2     3        (on the bend's axis / across it), plus the limb's extra
 * </pre>
 * The elbow and knee are therefore always inside the limb's sides and only their diagonal outer face shows.
 *
 * <p>Boxes arrive already scaled to the world and in the rig's own space (before the body yaw), and are changed in place.
 */
public final class Seams {
    /** One step at normal size (blocks). */
    private static final float STEP = 0.0025F;
    /** Never more than this share of an arm's width per step: tiny players keep their shape. */
    private static final float STEP_SHARE = 0.06F;
    private static final float MIN_SIZE = 0.01F;

    /**
     * TEMPORARY TEST (2 Dec): the two halves of a limb no longer reach into each other. Each is cut short at the joint by
     * h·tan(θ/2), so their inner corners just touch and nothing overlaps; the halves can then be the same width, and the elbow or
     * knee alone fills the open wedge, a step inside. false = back to the ladder of v82 (forearm one step narrower).
     */
    static final boolean TEMP_MEET = false;
    /** Beyond this bend the cut would eat too much of the limb: it stops growing and the lower half goes a step inside instead. */
    private static final float MEET_MAX = (float) Math.toRadians(100), MEET_FULL = (float) Math.toRadians(115);

    private static volatile boolean packSameWidth;

    /** True while the resource pack carries the depth shader (1.21.5): pack pieces then keep the same width; otherwise they get the ladder. */
    public static void packSameWidth(boolean on) {
        packSameWidth = on;
    }

    public static boolean packSameWidth() {
        return packSameWidth;
    }

    private final float[] sideX, sideZ;
    private final int[] jointUpper, jointLower;
    private final int armRef;
    private final Vector3f a = new Vector3f(), b = new Vector3f(), axis = new Vector3f(), outer = new Vector3f(), shift = new Vector3f();
    private final Quaternionf conjugate = new Quaternionf();

    public Seams(List<Rig.Piece> pieces) {
        int n = pieces.size();
        sideX = new float[n];
        sideZ = new float[n];
        jointUpper = new int[n];
        jointLower = new int[n];
        int ref = -1;
        for (int i = 0; i < n; i++) {
            String name = pieces.get(i).name();
            jointUpper[i] = jointLower[i] = -1;
            boolean right = name.startsWith("r");
            boolean leg = name.contains("leg");
            float extra = (right ? 0.25F : 0F) + (leg ? 0.5F : 0F);
            switch (name) {
                case "waist" -> { sideX[i] = 1; sideZ[i] = 1; }
                case "hip" -> { sideX[i] = 2; sideZ[i] = 2; }
                case "rarmU", "larmU", "rlegU", "llegU" -> { sideX[i] = extra; sideZ[i] = 1 + extra; }
                case "rarmL", "larmL", "rlegL", "llegL" -> { sideX[i] = TEMP_MEET ? extra : 1 + extra; sideZ[i] = TEMP_MEET ? 1 + extra : 2 + extra; }
                case "rarmJ", "larmJ", "rlegJ", "llegJ" -> {
                    sideX[i] = TEMP_MEET ? 1 + extra : 2 + extra;
                    sideZ[i] = TEMP_MEET ? 2 + extra : 3 + extra;
                    String limb = name.substring(0, name.length() - 1);
                    for (int k = 0; k < n; k++) {
                        if (pieces.get(k).name().equals(limb + "U")) jointUpper[i] = k;
                        if (pieces.get(k).name().equals(limb + "L")) jointLower[i] = k;
                    }
                }
                default -> { }
            }
            if (name.equals("rarmU")) ref = i;
        }
        armRef = ref;
    }

    /**
     * @param boxes  one per piece, in the order of the rig's pieces
     * @param usable true for pieces drawn from skin heads; the others (pack models) keep their width while the depth shader is delivered
     */
    public void apply(Pose.Box[] boxes, boolean[] usable) {
        float step = STEP;
        if (armRef >= 0) step = Math.min(step, boxes[armRef].size.x * STEP_SHARE);
        if (TEMP_MEET) {
            for (int i = 0; i < boxes.length; i++) if (jointUpper[i] >= 0 && jointLower[i] >= 0) meet(i, boxes, step);
        }
        for (int i = 0; i < boxes.length; i++) {
            var box = boxes[i];
            if (packSameWidth && !usable[i]) continue;
            if (jointUpper[i] >= 0 && jointLower[i] >= 0) {
                if (!TEMP_MEET) joint(box, boxes[jointUpper[i]], boxes[jointLower[i]], sideX[i] * step, sideZ[i] * step);
                continue;
            }
            if (sideX[i] > 0F) box.size.x = Math.max(MIN_SIZE, box.size.x - 2F * sideX[i] * step);
            if (sideZ[i] > 0F) box.size.z = Math.max(MIN_SIZE, box.size.z - 2F * sideZ[i] * step);
        }
    }

    private final Vector3f corner = new Vector3f(), low = new Vector3f(), high = new Vector3f(), dirA = new Vector3f(), dirB = new Vector3f();

    /** TEMPORARY TEST: cuts both halves short so they only touch at the inner corner, and rebuilds the elbow over the wedge between them. */
    private void meet(int j, Pose.Box[] boxes, float step) {
        var up = boxes[jointUpper[j]];
        var lo = boxes[jointLower[j]];
        var joint = boxes[j];
        up.rotation.transform(dirA.set(0F, 1F, 0F));
        lo.rotation.transform(dirB.set(0F, -1F, 0F));
        float theta = (float) Math.acos(Math.max(-1F, Math.min(1F, -dirA.dot(dirB))));
        if (theta < 1.0E-3F) {
            joint.size.set(MIN_SIZE);
            return;
        }
        float h = Math.max(half(up, dirB), half(lo, dirA));
        float cut = h * (float) Math.tan(Math.min(theta, MEET_MAX) * 0.5F);
        cut = Math.min(cut, Math.min(up.size.y, lo.size.y) * 0.45F);
        shorten(up, cut, false);
        shorten(lo, cut, true);
        // Past MEET_MAX the halves overlap again at the inner crease: the lower one slides a step inside, gradually.
        float deep = Math.max(0F, Math.min(1F, (theta - MEET_MAX) / (MEET_FULL - MEET_MAX)));
        if (deep > 0F) {
            lo.size.x = Math.max(MIN_SIZE, lo.size.x - 2F * step * deep);
            lo.size.z = Math.max(MIN_SIZE, lo.size.z - 2F * step * deep);
        }
        // The elbow: the box, in its own frame, around the two end faces that face each other.
        conjugate.set(joint.rotation).conjugate();
        low.set(Float.MAX_VALUE);
        high.set(-Float.MAX_VALUE);
        for (int c = 0; c < 8; c++) {
            var box = c < 4 ? up : lo;
            float sy = c < 4 ? -0.5F : 0.5F;
            corner.set(((c & 1) == 0 ? -0.5F : 0.5F) * box.size.x, sy * box.size.y, ((c & 2) == 0 ? -0.5F : 0.5F) * box.size.z);
            box.rotation.transform(corner).add(box.center);
            conjugate.transform(corner);
            low.min(corner);
            high.max(corner);
        }
        joint.size.set(high).sub(low);
        corner.set(high).add(low).mul(0.5F);
        joint.rotation.transform(corner);
        joint.center.set(corner);
        joint(joint, up, lo, sideX[j] * step, sideZ[j] * step);
    }

    private void shorten(Pose.Box box, float cut, boolean top) {
        if (cut <= 0F) return;
        box.size.y = Math.max(MIN_SIZE, box.size.y - cut);
        box.rotation.transform(corner.set(0F, (top ? -cut : cut) * 0.5F, 0F));
        box.center.add(corner);
    }

    /** Half of the thickness of a box seen along the way the neighbouring half leans, in the plane of the bend. */
    private float half(Pose.Box box, Vector3f toward) {
        conjugate.set(box.rotation).conjugate();
        conjugate.transform(corner.set(toward));
        float flat = (float) Math.hypot(corner.x, corner.z);
        if (flat < 1.0E-4F) return box.size.z * 0.5F;
        return Math.abs(corner.x) / flat * box.size.x * 0.5F + Math.abs(corner.z) / flat * box.size.z * 0.5F;
    }

    /** The elbow's sides lie on the bend's axis: those are pulled in by {@code inset}, whatever way the limb bends. */
    private void joint(Pose.Box joint, Pose.Box upper, Pose.Box lower, float side, float across) {
        if (joint.size.x <= MIN_SIZE && joint.size.z <= MIN_SIZE) return;
        upper.rotation.transform(a.set(0F, 1F, 0F));
        lower.rotation.transform(b.set(0F, 1F, 0F));
        a.cross(b, axis);
        if (axis.lengthSquared() < 1.0E-8F) return;
        axis.normalize();
        conjugate.set(joint.rotation).conjugate().transform(axis);
        // On the bend's axis lie the sides; across it lie the front and back, which a gentle bend leaves almost in the plane of the
        // limb's own front and back. Both are pulled inside the limb.
        float ax = axis.x * axis.x, az = axis.z * axis.z;
        joint.size.x = Math.max(MIN_SIZE, joint.size.x - 2F * (side * ax + across * (1F - ax)));
        joint.size.z = Math.max(MIN_SIZE, joint.size.z - 2F * (side * az + across * (1F - az)));
    }
}
