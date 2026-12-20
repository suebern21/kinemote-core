package com.suebern.kinemote.rig;

import org.joml.Quaternionf;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RigPoseTest {

    @Test
    void rigDefinesSixteenPiecesForBothWideAndSlim() {
        var wide = Rig.pieces(false);
        var slim = Rig.pieces(true);

        assertEquals(16, wide.size());
        assertEquals(16, slim.size());

        // Slim arms are narrower than wide arms (3 px vs 4 px scaled by Rig.S)
        var wideArm = wide.stream().filter(p -> p.name().equals("rarmU")).findFirst().orElseThrow();
        var slimArm = slim.stream().filter(p -> p.name().equals("rarmU")).findFirst().orElseThrow();
        assertTrue(slimArm.w() < wideArm.w(), "Slim arm width should be smaller than wide arm width");
    }

    @Test
    void identityPosePreservesPieceCentersAndUnitRotation() {
        Pose pose = new Pose(false);
        pose.solve();

        Pose.Box box = new Pose.Box();
        for (Rig.Piece piece : Rig.pieces(false)) {
            pose.box(piece, box);
            assertEquals(piece.center().x, box.center.x, 1e-5f, piece.name() + " center.x");
            assertEquals(piece.center().y, box.center.y, 1e-5f, piece.name() + " center.y");
            assertEquals(piece.center().z, box.center.z, 1e-5f, piece.name() + " center.z");
            assertEquals(piece.w(), box.size.x, 1e-5f, piece.name() + " size.x");
            assertEquals(piece.h(), box.size.y, 1e-5f, piece.name() + " size.y");
            assertEquals(piece.d(), box.size.z, 1e-5f, piece.name() + " size.z");
            assertEquals(1f, Math.abs(box.rotation.dot(new Quaternionf())), 1e-5f, piece.name() + " identity rotation");
        }
    }

    @Test
    void parentNodeTranslationPropagatesToChildPieces() {
        Pose pose = new Pose(false);
        pose.set(Rig.BODY, 0f, 1.5f, 0f, 0f, 0f, 0f, 1f, 1f, 1f);
        pose.solve();

        var head = Rig.pieces(false).stream().filter(p -> p.name().equals("head")).findFirst().orElseThrow();
        Pose.Box box = new Pose.Box();
        pose.box(head, box);

        assertEquals(head.center().x, box.center.x, 1e-5f);
        assertEquals(head.center().y + 1.5f, box.center.y, 1e-5f);
        assertEquals(head.center().z, box.center.z, 1e-5f);
    }

    @Test
    void resetRestoresDefaultTransform() {
        Pose pose = new Pose(true);
        pose.addRotation(Rig.HEAD, 45f, 30f, 0f);
        pose.reset();
        pose.solve();

        var head = Rig.pieces(true).stream().filter(p -> p.name().equals("head")).findFirst().orElseThrow();
        Pose.Box box = new Pose.Box();
        pose.box(head, box);
        assertEquals(1f, Math.abs(box.rotation.dot(new Quaternionf())), 1e-5f);
    }
}
