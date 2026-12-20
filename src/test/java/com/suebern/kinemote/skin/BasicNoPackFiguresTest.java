package com.suebern.kinemote.skin;

import com.suebern.kinemote.rig.Rig;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BasicNoPackFiguresTest {

    @Test
    void basicSetCoversAllLimbsAndExcludesJoints() {
        RigSet set = BasicNoPackFigures.basicSet(false);

        assertTrue(set.pack().isEmpty(), "Basic no-pack mode must not depend on resource pack items");
        assertTrue(set.urls().isEmpty(), "Basic no-pack mode must not upload MineSkin textures");
        assertFalse(set.waiting(), "Basic no-pack mode should be ready immediately");

        for (Rig.Piece piece : Rig.pieces(false)) {
            if (piece.kind() == Rig.Kind.LIMB) {
                assertTrue(set.blocks().containsKey(piece.key()), "Missing fallback block for limb: " + piece.key());
            } else if (piece.kind() == Rig.Kind.JOINT) {
                assertFalse(set.blocks().containsKey(piece.key()), "Joints must be excluded in basic no-pack mode: " + piece.key());
            }
        }
    }

    @Test
    void preservesSlimFlag() {
        assertTrue(BasicNoPackFigures.basicSet(true).slim());
        assertFalse(BasicNoPackFigures.basicSet(false).slim());
    }
}
