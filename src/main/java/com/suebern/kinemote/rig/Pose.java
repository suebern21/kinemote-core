package com.suebern.kinemote.rig;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public final class Pose {
    private final float[] pos = new float[Rig.NODES * 3];
    private final float[] rot = new float[Rig.NODES * 3];
    private final float[] scl = new float[Rig.NODES * 3];
    private final Matrix4f[] world = new Matrix4f[Rig.NODES];
    private final Matrix3f lin = new Matrix3f();
    private final Vector3f v = new Vector3f();

    private final boolean slim;

    public Pose() {
        this(false);
    }

    public Pose(boolean slim) {
        this.slim = slim;
        for (int i = 0; i < Rig.NODES; i++) world[i] = new Matrix4f();
        reset();
    }

    public void reset() {
        java.util.Arrays.fill(pos, 0F);
        java.util.Arrays.fill(rot, 0F);
        java.util.Arrays.fill(scl, 1F);
    }

    public void set(int node, float px, float py, float pz, float rx, float ry, float rz, float sx, float sy, float sz) {
        int i = node * 3;
        pos[i] = px; pos[i + 1] = py; pos[i + 2] = pz;
        rot[i] = rx; rot[i + 1] = ry; rot[i + 2] = rz;
        scl[i] = sx; scl[i + 1] = sy; scl[i + 2] = sz;
    }

    public void addRotation(int node, float rx, float ry, float rz) {
        int i = node * 3;
        rot[i] += rx; rot[i + 1] += ry; rot[i + 2] += rz;
    }

    private static final float DEG = (float) (Math.PI / 180);

    public void solve() {
        for (int n = 0; n < Rig.NODES; n++) {
            int p = Rig.parent(n);
            var m = world[n];
            if (p < 0) m.identity(); else m.set(world[p]);
            var o = Rig.origin(n, slim);
            int i = n * 3;
            m.translate(o.x + pos[i], o.y + pos[i + 1], o.z + pos[i + 2]);
            if (rot[i] != 0F || rot[i + 1] != 0F || rot[i + 2] != 0F) m.rotateZYX(rot[i + 2] * DEG, rot[i + 1] * DEG, rot[i] * DEG);
            if (scl[i] != 1F || scl[i + 1] != 1F || scl[i + 2] != 1F) m.scale(scl[i], scl[i + 1], scl[i + 2]);
            m.translate(-o.x, -o.y, -o.z);
        }
    }

    public static final class Box {
        public final Vector3f center = new Vector3f();
        public final Quaternionf rotation = new Quaternionf();
        public final Vector3f size = new Vector3f();
    }

    public void box(Rig.Piece piece, Box out) {
        var m = world[piece.node()];
        m.transformPosition(piece.center(), out.center);
        m.get3x3(lin);
        float sx = lin.getColumn(0, v).length();
        float sy = lin.getColumn(1, v).length();
        float sz = lin.getColumn(2, v).length();
        if (sx < 1E-6F) sx = 1E-6F;
        if (sy < 1E-6F) sy = 1E-6F;
        if (sz < 1E-6F) sz = 1E-6F;
        lin.m00(lin.m00() / sx).m01(lin.m01() / sx).m02(lin.m02() / sx);
        lin.m10(lin.m10() / sy).m11(lin.m11() / sy).m12(lin.m12() / sy);
        lin.m20(lin.m20() / sz).m21(lin.m21() / sz).m22(lin.m22() / sz);
        out.rotation.setFromNormalized(lin).normalize();
        out.size.set(piece.w() * sx, piece.h() * sy, piece.d() * sz);
    }
}
