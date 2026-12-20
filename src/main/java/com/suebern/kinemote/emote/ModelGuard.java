package com.suebern.kinemote.emote;

import com.suebern.kinemote.render.DisplayRig;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.util.BoundingBox;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Keeps the animated body out of walls. Emotes that travel on their own (a walk, a dash) are checked every tick: the body is
 * measured against the blocks, slid along the wall it meets or, when the admin asks for it, the emote is cancelled. A body that
 * ends up trapped for good also cancels the emote.
 */
final class ModelGuard {
    /** What a tick decided: stop the emote, and whether the rig has to be moved and drawn again. */
    record Step(boolean cancel, boolean changed) {
        static final Step NONE = new Step(false, false), CANCEL = new Step(true, false);
    }

    private static final double HALF = 0.38, HEIGHT = 1.8, LIFT = 0.1, CATCH_UP = 0.4;
    private static final int TRAPPED_TICKS = 20;

    private final World world;
    private final double scale;
    private final EmoteRules.Wall wall;
    private @Nullable DisplayRig.Where rest;
    private double restBaseX, restBaseZ;
    private double allowedX, allowedZ;
    private double shiftX, shiftZ;
    private boolean ignore;
    private int trapped;
    private boolean hitWall;

    ModelGuard(@NotNull World world, double scale, @NotNull EmoteRules.Wall wall) {
        this.world = world;
        this.scale = scale;
        this.wall = wall;
    }

    /** Shift the rig must have so the body stays where it is allowed to be. */
    double shiftX() {
        return shiftX;
    }

    double shiftZ() {
        return shiftZ;
    }

    /** True when the body met a wall at any moment of the emote. */
    boolean hitWall() {
        return hitWall;
    }

    /** Where the body is allowed to be, relative to the base it was started from. */
    double allowedX() {
        return allowedX;
    }

    double allowedZ() {
        return allowedZ;
    }

    Step tick(@NotNull DisplayRig rig, @NotNull Location base) {
        var focus = rig.focus();
        if (!focus.world().equals(world.getUID())) return Step.NONE;
        if (rest == null) {
            rest = focus;
            restBaseX = base.getX();
            restBaseZ = base.getZ();
            ignore = wall == EmoteRules.Wall.IGNORE || collides(base, 0, 0);
            return Step.NONE;
        }
        // Only what the animation moves on its own counts: when the model follows a walking player the base moves too, and adding
        // that walk again put the body far away, inside things that were not there ("something is in the way" on flat ground).
        double wantedX = (focus.x() - base.getX()) - (rest.x() - restBaseX) - shiftX, wantedZ = (focus.z() - base.getZ()) - (rest.z() - restBaseZ) - shiftZ;
        if (ignore) {
            allowedX = wantedX;
            allowedZ = wantedZ;
            return Step.NONE;
        }
        double beforeX = shiftX, beforeZ = shiftZ;
        if (shiftX == 0 && shiftZ == 0 && Math.abs(wantedX) < 0.02 && Math.abs(wantedZ) < 0.02) {
            allowedX = wantedX;
            allowedZ = wantedZ;
            return Step.NONE;
        }
        if (!collides(base, wantedX, wantedZ)) {
            trapped = 0;
            double nextX = allowedX + Math.clamp(wantedX - allowedX, -CATCH_UP, CATCH_UP);
            double nextZ = allowedZ + Math.clamp(wantedZ - allowedZ, -CATCH_UP, CATCH_UP);
            if (!collides(base, nextX, nextZ)) {
                allowedX = nextX;
                allowedZ = nextZ;
            }
        } else {
            hitWall = true;
            if (wall == EmoteRules.Wall.CANCEL) {
                return Step.CANCEL;
            }
            if (!collides(base, wantedX, allowedZ)) allowedX = wantedX;
            else if (!collides(base, allowedX, wantedZ)) allowedZ = wantedZ;
            if (collides(base, allowedX, allowedZ) && ++trapped > TRAPPED_TICKS) {
                return Step.CANCEL;
            }
        }
        shiftX = allowedX - wantedX;
        shiftZ = allowedZ - wantedZ;
        return new Step(false, Math.abs(shiftX - beforeX) > 1.0E-4 || Math.abs(shiftZ - beforeZ) > 1.0E-4);
    }

    private boolean collides(@NotNull Location base, double dx, double dz) {
        return blocked(world, base.getX() + dx, base.getY(), base.getZ() + dz, scale);
    }

    static boolean blocked(@NotNull World world, double x, double y, double z, double scale) {
        double half = HALF * scale;
        var box = new BoundingBox(x - half, y + LIFT, z - half, x + half, y + HEIGHT * scale, z + half);
        for (double cx : new double[] { box.getMinX(), box.getMaxX() }) {
            for (double cz : new double[] { box.getMinZ(), box.getMaxZ() }) {
                if (!world.isChunkLoaded(((int) Math.floor(cx)) >> 4, ((int) Math.floor(cz)) >> 4)) return true;
            }
        }
        return world.hasCollisionsIn(box);
    }

    /** Whether a player could stand at the place: room for the body, no fire or lava, and ground within a few blocks. */
    static boolean safeToStand(@NotNull Location place, double scale) {
        var world = place.getWorld();
        if (world == null || blocked(world, place.getX(), place.getY(), place.getZ(), scale)) return false;
        if (!world.getWorldBorder().isInside(place)) return false;
        for (int up = 0; up <= 1; up++) {
            if (dangerous(place.clone().add(0, up, 0).getBlock().getType())) return false;
        }
        for (int down = 0; down <= 4; down++) {
            var type = place.clone().subtract(0, down + 0.05, 0).getBlock().getType();
            if (dangerous(type)) return false;
            if (type.isSolid() || type == Material.WATER) return true;
        }
        return false;
    }

    private static boolean dangerous(@NotNull Material type) {
        return switch (type) {
            case LAVA, FIRE, SOUL_FIRE, CAMPFIRE, SOUL_CAMPFIRE, MAGMA_BLOCK, CACTUS, SWEET_BERRY_BUSH, WITHER_ROSE, POWDER_SNOW, COBWEB, CAULDRON -> true;
            default -> false;
        };
    }
}
