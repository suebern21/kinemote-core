package com.suebern.kinemote.emote;

import com.suebern.kinemote.rig.Pose;
import com.suebern.kinemote.rig.Rig;
import org.jetbrains.annotations.NotNull;

public final class EmoteRun {
    private final EmoteData emote;
    private final EmoteSettings.Loop loop;
    private final PoseSolver solver;
    private final Pose pose;
    private int tick;
    private final boolean hasMovement;

    public EmoteRun(@NotNull EmoteData emote, @NotNull EmoteSettings.Loop loop, boolean bends, boolean slim) {
        this.emote = emote;
        this.loop = loop;
        this.pose = new Pose(slim);
        this.solver = new PoseSolver(emote, pose, bends, slim);
        this.hasMovement = movement(emote);
    }

    private static boolean movement(EmoteData emote) {
        for (var name : emote.parts.keySet()) {
            if (name.endsWith("Item")) continue;
            var p = emote.part(name);
            if (p != null) return true;
        }
        return false;
    }

    public boolean hasMovement() {
        return hasMovement;
    }

    public @NotNull Pose pose() {
        return pose;
    }

    public int tick() {
        return tick;
    }

    public boolean sample() {
        int t = tick;
        boolean cycle = false;
        int at;
        if (emote.isInfinite && loop != EmoteSettings.Loop.ONCE) {
            int first = emote.endTick + 1;
            if (t < first) {
                at = t;
            } else {
                int length = Math.max(1, emote.endTick - emote.returnToTick + 1);
                at = emote.returnToTick + (t - first) % length;
                cycle = true;
            }
        } else {
            int last = emote.isInfinite ? emote.endTick : emote.stopTick;
            if (loop == EmoteSettings.Loop.LOOP) {
                at = t % (last + 1);
            } else {
                if (t > last) return false;
                at = t;
            }
        }
        pose.reset();
        solver.sample(at, cycle);
        tick++;

        if (tick > 1_000_000_000) tick = emote.endTick + 1;
        return true;
    }
}
