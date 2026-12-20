package com.suebern.kinemote.emote;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class EmoteEaseTest {

    @Test
    void parsesEasePrefixesAndCaseInsensitively() {
        assertEquals(EmoteEase.INOUTQUAD, EmoteEase.fromString("EASEINOUTQUAD"));
        assertEquals(EmoteEase.INOUTQUAD, EmoteEase.fromString("easeInOutQuad"));
        assertEquals(EmoteEase.INSINE, EmoteEase.fromString("insine"));
        assertEquals(EmoteEase.LINEAR, EmoteEase.fromString("linear"));
    }

    @Test
    void fallsBackToLinearOnUnknownOrNullInput() {
        assertEquals(EmoteEase.LINEAR, EmoteEase.fromString("unknown_curve"));
        assertEquals(EmoteEase.LINEAR, EmoteEase.fromString(""));
        assertEquals(EmoteEase.LINEAR, EmoteEase.fromString(null));
    }

    @Test
    void boundaryValuesHoldForStandardCurves() {
        EmoteEase[] standard = {
            EmoteEase.LINEAR,
            EmoteEase.INSINE, EmoteEase.OUTSINE, EmoteEase.INOUTSINE,
            EmoteEase.INQUAD, EmoteEase.OUTQUAD, EmoteEase.INOUTQUAD,
            EmoteEase.INCUBIC, EmoteEase.OUTCUBIC, EmoteEase.INOUTCUBIC,
            EmoteEase.INQUART, EmoteEase.OUTQUART, EmoteEase.INOUTQUART,
            EmoteEase.INQUINT, EmoteEase.OUTQUINT, EmoteEase.INOUTQUINT,
            EmoteEase.INCIRC, EmoteEase.OUTCIRC, EmoteEase.INOUTCIRC
        };
        for (EmoteEase ease : standard) {
            assertEquals(0f, ease.invoke(0f, null), 1e-4f, ease + " at t=0");
            assertEquals(1f, ease.invoke(1f, null), 1e-4f, ease + " at t=1");
        }
    }

    @Test
    void constantAlwaysReturnsZero() {
        assertEquals(0f, EmoteEase.CONSTANT.invoke(0f, null), 1e-6f);
        assertEquals(0f, EmoteEase.CONSTANT.invoke(0.5f, null), 1e-6f);
        assertEquals(0f, EmoteEase.CONSTANT.invoke(1f, null), 1e-6f);
    }

    @Test
    void inOutSymmetryAtMidpoint() {
        assertEquals(0.5f, EmoteEase.INOUTSINE.invoke(0.5f, null), 1e-4f);
        assertEquals(0.5f, EmoteEase.INOUTQUAD.invoke(0.5f, null), 1e-4f);
        assertEquals(0.5f, EmoteEase.INOUTCUBIC.invoke(0.5f, null), 1e-4f);
    }
}
