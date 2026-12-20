package com.suebern.kinemote.emote;

import com.google.gson.JsonParser;
import com.suebern.kinemote.rig.Pose;
import com.suebern.kinemote.rig.Rig;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class EmoteRunTest {

    private static EmoteData sampleEmote(boolean looped) {
        String json = """
            {
              "name": "TestWave",
              "emote": {
                "beginTick": 0,
                "endTick": 10,
                "stopTick": 10,
                "isLoop": %s,
                "returnTick": 4,
                "degrees": true,
                "moves": [
                  { "tick": 0, "easing": "LINEAR", "rightArm": { "pitch": -45.0, "bend": 25.0 } },
                  { "tick": 10, "easing": "EASEINOUTQUAD", "rightArm": { "pitch": -110.0, "bend": 60.0 } }
                ]
              }
            }
            """.formatted(looped);
        return EmoteData.read("test_wave", JsonParser.parseString(json).getAsJsonObject());
    }

    @Test
    void oneShotEmoteStopsAfterStopTick() {
        EmoteRun run = new EmoteRun(sampleEmote(false), EmoteSettings.Loop.ONCE, true, false);
        assertTrue(run.hasMovement());

        int frames = 0;
        while (run.sample()) {
            run.pose().solve();
            frames++;
            assertTrue(frames <= 20, "One-shot emote should terminate");
        }
        assertEquals(14, frames, "Ticks 0..stopTick (endTick + 3 return ticks) should produce 14 frames");
    }

    @Test
    void forcedLoopContinuesIndefinitely() {
        EmoteRun run = new EmoteRun(sampleEmote(false), EmoteSettings.Loop.LOOP, true, true);
        for (int i = 0; i < 35; i++) {
            assertTrue(run.sample(), "Looped emote should keep sampling at tick " + i);
            run.pose().solve();
        }
        assertEquals(35, run.tick());
    }

    @Test
    void nativeLoopRespectsOriginalAndOnceOverride() {
        EmoteRun original = new EmoteRun(sampleEmote(true), EmoteSettings.Loop.ORIGINAL, true, false);
        for (int i = 0; i < 30; i++) {
            assertTrue(original.sample(), "Original infinite emote should keep looping at tick " + i);
        }

        EmoteRun once = new EmoteRun(sampleEmote(true), EmoteSettings.Loop.ONCE, false, false);
        int frames = 0;
        while (once.sample()) frames++;
        assertEquals(11, frames, "Loop.ONCE should override native infinite loop");
    }

    @Test
    void emoteWithoutLimbMovesReportsNoMovement() {
        String json = """
            {
              "emote": {
                "endTick": 10,
                "moves": []
              }
            }
            """;
        EmoteData empty = EmoteData.read("empty", JsonParser.parseString(json).getAsJsonObject());
        EmoteRun run = new EmoteRun(empty, EmoteSettings.Loop.ONCE, true, false);
        assertFalse(run.hasMovement());
    }

    @Test
    void solverProducesFiniteTransformsWithAndWithoutBends() {
        for (boolean bends : new boolean[] { true, false }) {
            EmoteRun run = new EmoteRun(sampleEmote(false), EmoteSettings.Loop.ONCE, bends, false);
            Pose.Box box = new Pose.Box();
            while (run.sample()) {
                run.pose().solve();
                for (Rig.Piece piece : Rig.pieces(false)) {
                    run.pose().box(piece, box);
                    assertTrue(Float.isFinite(box.center.x) && Float.isFinite(box.center.y) && Float.isFinite(box.center.z));
                    assertTrue(Float.isFinite(box.rotation.x) && Float.isFinite(box.rotation.y)
                        && Float.isFinite(box.rotation.z) && Float.isFinite(box.rotation.w));
                }
            }
        }
    }

    @Test
    void slugNormalizesAccentsSpacesAndSymbols() {
        assertEquals("baile_epico", EmoteRegistry.slug("¡Baile Épico!"));
        assertEquals("nights_without_dancing", EmoteRegistry.slug("Nights   Without Dancing"));
        assertEquals("emote", EmoteRegistry.slug("   ---   "));
    }
}
