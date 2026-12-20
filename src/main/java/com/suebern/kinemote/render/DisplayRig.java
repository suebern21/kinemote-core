package com.suebern.kinemote.render;

import com.suebern.kinemote.rig.Pose;
import com.suebern.kinemote.rig.Rig;
import com.suebern.kinemote.skin.RigSet;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Transformation;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The model on screen, drawn the way BetterModelAnim draws its models: every piece is an item display that exists only in packets
 * (nothing is added to the world), and every change of one tick goes to each viewer in one bundle, so the client starts every piece's
 * blend in the same frame. Separate entity updates could reach the client across two of its ticks; one piece then started its blend a
 * tick after its neighbours, and in a fast bend the elbow jumped away from the arm for a moment.
 *
 * <p>All methods may be called from any thread (Folia: the owner's and each viewer's region); the rig guards itself.</p>
 */
public final class DisplayRig {
    /** Scoreboard tag of the real entities older versions spawned; still used to clear any a crash left in a world. */
    public static final String TAG = "kinemote_rig";

    private static final Quaternionf SPIN = new Quaternionf().rotateY((float) Math.PI);
    private static final int RIGHT = 0, LEFT = 1;

    private final Plugin plugin;
    private final Wire wire;
    private final boolean slim;
    private final List<Rig.Piece> pieces;
    private final int focusPiece;
    private Pose lastPose;
    private final Wire.Fake[] parts;
    private final Wire.Fake[] hands = new Wire.Fake[2];
    private final boolean[] handShown = new boolean[2];
    private final boolean[] skull;
    private final Set<UUID> audience = ConcurrentHashMap.newKeySet();
    private final Pose.Box[] boxes;
    private final boolean[] usable;
    private final Seams seams;
    private final Quaternionf yawRot = new Quaternionf(), world = new Quaternionf();
    private final Vector3f size = new Vector3f(), center = new Vector3f(), trans = new Vector3f(), scaleVec = new Vector3f(), offset = new Vector3f(),
        headForward = new Vector3f(), headUp = new Vector3f();
    private final Location base;
    private final UUID owner;
    private final float scale;
    private volatile float yaw;
    private volatile boolean ownHeadHidden;
    private volatile boolean closed;
    private volatile boolean privateOnly;
    private volatile boolean ownerVanished;
    private volatile Where where;
    private volatile Where focus;
    private volatile Eye eye;
    private volatile RigSet set;
    private ItemStack headItem;
    /** Resource-pack mode: the centre of each piece's model box (null for pieces drawn as heads or blocks). */
    private final Vector3f[] packCenter;
    private final Vector3f packScale = new Vector3f(), packOffset = new Vector3f();

    /** Where the head of the model is and where it points: its centre, forward and up directions. */
    public record Eye(@NotNull UUID world, double x, double y, double z, double fx, double fy, double fz, double ux, double uy, double uz) {
    }

    public record Where(@NotNull UUID world, double x, double y, double z) {
        public double distanceSquared(double px, double py, double pz) {
            double dx = x - px, dy = y - py, dz = z - pz;
            return dx * dx + dy * dy + dz * dz;
        }
    }

    public DisplayRig(@NotNull Plugin plugin, @NotNull Location base, float yaw, float scale, boolean slim, @Nullable UUID owner) {
        this.plugin = plugin;
        this.base = base.clone();
        this.base.setYaw(0F);
        this.base.setPitch(0F);
        this.yaw = yaw;
        this.scale = scale;
        this.slim = slim;
        this.owner = owner;
        this.where = new Where(base.getWorld().getUID(), base.getX(), base.getY(), base.getZ());
        this.pieces = Rig.pieces(slim);
        int waist = 0;
        for (int i = 0; i < pieces.size(); i++) if (pieces.get(i).name().equals("waist")) waist = i;
        this.focusPiece = waist;
        this.boxes = new Pose.Box[pieces.size()];
        for (int i = 0; i < boxes.length; i++) boxes[i] = new Pose.Box();
        this.usable = new boolean[pieces.size()];
        this.seams = new Seams(pieces);
        this.skull = new boolean[pieces.size()];
        this.packCenter = new Vector3f[pieces.size()];
        this.wire = Wire.of(base.getWorld());
        this.parts = new Wire.Fake[pieces.size()];
        for (int i = 0; i < parts.length; i++) parts[i] = create(ItemDisplay.ItemDisplayTransform.NONE);
        hands[RIGHT] = create(ItemDisplay.ItemDisplayTransform.THIRDPERSON_RIGHTHAND);
        hands[LEFT] = create(ItemDisplay.ItemDisplayTransform.THIRDPERSON_LEFTHAND);
    }

    private Wire.Fake create(ItemDisplay.ItemDisplayTransform transform) {
        var fake = wire.display(base.getWorld());
        fake.at(base.getX(), base.getY(), base.getZ());
        var d = fake.api;
        d.setItemDisplayTransform(transform);
        d.setBillboard(Display.Billboard.FIXED);
        d.setInterpolationDelay(0);
        d.setInterpolationDuration(1);
        d.setTeleportDuration(1);
        d.setViewRange(1.5F);
        d.setShadowRadius(0F);
        return fake;
    }

    // ---- Viewers ------------------------------------------------------------------------------------------------------

    public void show(@NotNull Player viewer) {
        synchronized (this) {
            if (closed || !audience.add(viewer.getUniqueId())) return;
            wire.send(viewer, wire.bundle(spawnPackets(viewer)));
        }
    }

    /** Everything a viewer needs to see the model as it is now: the pieces, their full data and, when riding, who carries them. */
    private List<Object> spawnPackets(Player viewer) {
        var packets = new ArrayList<Object>();
        for (int i = 0; i < parts.length; i++) {
            if (isOwnHead(i, viewer)) continue;
            spawn(parts[i], packets);
        }
        for (int h = 0; h < hands.length; h++) if (handShown[h]) spawn(hands[h], packets);
        if (riding) packets.add(passengers());
        return packets;
    }

    private static void spawn(Wire.Fake fake, List<Object> packets) {
        packets.add(fake.spawn());
        var data = fake.full();
        if (data != null) packets.add(data);
    }

    public void hide(@NotNull Player viewer) {
        synchronized (this) {
            if (!audience.remove(viewer.getUniqueId())) return;
            wire.send(viewer, wire.remove(allIds()));
        }
    }

    /** Drops a viewer without telling its client (it left, or its client already forgot every entity: new world, respawn). */
    public void forget(@NotNull UUID viewer) {
        audience.remove(viewer);
    }

    private int[] allIds() {
        int[] ids = new int[parts.length + hands.length];
        for (int i = 0; i < parts.length; i++) ids[i] = parts[i].id;
        for (int h = 0; h < hands.length; h++) ids[parts.length + h] = hands[h].id;
        return ids;
    }

    /** Sends one bundle to every viewer (each viewer gets its own copy of the list, minus what it must not see). */
    private void broadcast(List<Object> packets, @Nullable Object ownerOnlyLeaves) {
        if (packets.isEmpty()) return;
        Object shared = null;
        for (var id : audience) {
            var viewer = plugin.getServer().getPlayer(id);
            if (viewer == null || !viewer.isOnline()) continue;
            if (ownerOnlyLeaves != null && id.equals(owner) && ownHeadHidden) {
                var mine = new ArrayList<Object>(packets);
                mine.remove(ownerOnlyLeaves);
                if (!mine.isEmpty()) wire.send(viewer, wire.bundle(mine));
                continue;
            }
            if (shared == null) shared = wire.bundle(packets);
            wire.send(viewer, shared);
        }
    }

    public boolean wants(@NotNull Player viewer, @NotNull Where at, double range) {
        if (owner != null && viewer.getUniqueId().equals(owner)) return true;
        if (privateOnly || ownerVanished) return false;
        var mine = where;
        return mine.world().equals(at.world()) && mine.distanceSquared(at.x(), at.y(), at.z()) <= range * range;
    }

    public void privateOnly(boolean value) {
        privateOnly = value;
    }

    public void ownerVanished(boolean value) {
        ownerVanished = value;
    }

    public @Nullable UUID owner() {
        return owner;
    }

    public @NotNull Where focus() {
        var at = focus;
        return at != null ? at : where;
    }

    public @Nullable Eye eye() {
        return eye;
    }

    public @NotNull Where where() {
        return where;
    }

    public boolean sees(@NotNull UUID viewer) {
        return audience.contains(viewer);
    }

    public @NotNull Set<UUID> audience() {
        return audience;
    }

    private boolean isOwnHead(int piece, Player viewer) {
        return ownHeadHidden && owner != null && pieces.get(piece).kind() == Rig.Kind.HEAD && packCenter[piece] == null
            && viewer.getUniqueId().equals(owner);
    }

    private int headIndex() {
        for (int i = 0; i < pieces.size(); i++) if (pieces.get(i).kind() == Rig.Kind.HEAD) return i;
        return -1;
    }

    public void ownHeadHidden(boolean hidden) {
        synchronized (this) {
            if (closed || owner == null || ownHeadHidden == hidden) return;
            ownHeadHidden = hidden;
            var player = plugin.getServer().getPlayer(owner);
            int head = headIndex();
            if (player == null || head < 0 || !audience.contains(owner) || packCenter[head] != null) return;
            if (hidden) {
                wire.send(player, wire.remove(new int[] { parts[head].id }));
            } else {
                var packets = new ArrayList<Object>();
                spawn(parts[head], packets);
                if (riding) packets.add(passengers());
                wire.send(player, wire.bundle(packets));
            }
        }
    }

    public boolean ownHeadHidden() {
        return ownHeadHidden;
    }

    // ---- Looks --------------------------------------------------------------------------------------------------------

    public void dress(@NotNull RigSet set, @Nullable Player headPlayer) {
        ItemStack skullItem = null;
        if (headPlayer != null && set.pack().isEmpty() && !set.blocks().isEmpty()) {
            skullItem = new ItemStack(Material.PLAYER_HEAD);
            if (skullItem.getItemMeta() instanceof org.bukkit.inventory.meta.SkullMeta meta) {
                meta.setPlayerProfile(headPlayer.getPlayerProfile());
                skullItem.setItemMeta(meta);
            }
        }
        redress(set, skullItem);
    }

    public void redress(@NotNull RigSet set, @Nullable ItemStack headStack) {
        Pose again;
        synchronized (this) {
            if (closed) return;
            this.set = set;
            if (headStack != null) headItem = headStack;
            for (int i = 0; i < parts.length; i++) {
                var piece = pieces.get(i);
                if (set.waiting()) {
                    packCenter[i] = null;
                    skull[i] = false;
                    parts[i].api.setItemStack(null);
                    continue;
                }
                var packed = set.pack().get(piece.name());
                if (packed != null) {
                    packCenter[i] = packed.center();
                    skull[i] = false;
                    parts[i].api.setItemStack(packed.item().clone());
                } else if (!set.blocks().isEmpty()) {
                    // Experimental basic no-pack fallback: native player head + rigid blocks (no joints).
                    packCenter[i] = null;
                    if (piece.kind() == Rig.Kind.HEAD) {
                        skull[i] = true;
                        parts[i].api.setItemStack(headItem != null ? headItem.clone() : new ItemStack(Material.PLAYER_HEAD));
                    } else if (piece.kind() == Rig.Kind.LIMB) {
                        skull[i] = false;
                        var mat = set.blocks().get(piece.key());
                        parts[i].api.setItemStack(mat != null ? new ItemStack(mat) : null);
                    } else {
                        skull[i] = false;
                        parts[i].api.setItemStack(null);
                    }
                } else {
                    packCenter[i] = null;
                    skull[i] = false;
                    parts[i].api.setItemStack(null);
                }
            }
            again = lastPose;
        }
        if (again != null) apply(again);
        else flush();
    }

    public void hands(@Nullable ItemStack right, @Nullable ItemStack left) {
        synchronized (this) {
            if (closed) return;
            var spawns = new ArrayList<Object>();
            var removes = new ArrayList<Integer>();
            ItemStack[] items = { right, left };
            for (int h = 0; h < hands.length; h++) {
                boolean show = items[h] != null && !items[h].getType().isAir();
                hands[h].api.setItemStack(show ? items[h] : null);
                if (show && !handShown[h]) spawn(hands[h], spawns);
                if (!show && handShown[h]) removes.add(hands[h].id);
                handShown[h] = show;
            }
            if (!removes.isEmpty()) spawns.add(wire.remove(removes.stream().mapToInt(Integer::intValue).toArray()));
            if (riding && !spawns.isEmpty()) spawns.add(passengers());
            broadcast(spawns, null);
        }
        flush();
    }

    // ---- Riding -------------------------------------------------------------------------------------------------------
    // The model rides the player as BetterModelAnim's does: the client moves it with the player's body in the same frame. Only the
    // client is told (the server never sees these passengers). A passenger sits at the top of its vehicle, so every piece is drawn
    // that much lower.
    private volatile boolean riding;
    private volatile double rideHeight = 1.8D;
    private volatile int carrier = -1;

    public boolean riding() {
        return riding;
    }

    public boolean ride(@NotNull Player player) {
        synchronized (this) {
            if (closed) return false;
            if (riding) return true;
            rideHeight = player.getHeight();
            carrier = wire.entityId(player);
            riding = true;
            for (var p : parts) p.api.setTeleportDuration(0);
            for (var h : hands) h.api.setTeleportDuration(0);
            // Riding lowers every piece by the player's height: the new places go in the same bundle as the news that they ride.
            if (lastPose != null) place(lastPose);
            send(passengers());
        }
        return true;
    }

    /** Every tick: the height the model hangs from follows the player's pose, and once a second every viewer is told again. */
    public void keepRiding(@NotNull Player player, int age) {
        if (!riding || closed) return;
        rideHeight = player.getHeight();
        if (age % 20 == 0) resync(player);
    }

    private Object passengers() {
        int[] riders = new int[parts.length + hands.length];
        int n = 0;
        for (var p : parts) riders[n++] = p.id;
        for (int h = 0; h < hands.length; h++) if (handShown[h]) riders[n++] = hands[h].id;
        return wire.passengers(carrier, java.util.Arrays.copyOf(riders, n));
    }

    /** Tells every viewer again which entities ride the player (the server's own passenger updates would otherwise erase them). */
    public void resync(@NotNull Player player) {
        synchronized (this) {
            if (!riding || closed) return;
            broadcast(List.of(passengers()), null);
        }
    }

    // ---- Place --------------------------------------------------------------------------------------------------------

    public void move(@NotNull Location to, float yaw) {
        this.yaw = yaw;
        synchronized (this) {
            if (closed || to.getWorld() != base.getWorld()) return;
            if (to.getX() == base.getX() && to.getY() == base.getY() && to.getZ() == base.getZ()) return;
            base.setX(to.getX());
            base.setY(to.getY());
            base.setZ(to.getZ());
            where = new Where(where.world(), base.getX(), base.getY(), base.getZ());
            for (var p : parts) p.at(base.getX(), base.getY(), base.getZ());
            for (var h : hands) h.at(base.getX(), base.getY(), base.getZ());
            if (riding) return;
            var packets = new ArrayList<Object>();
            for (var p : parts) packets.add(p.teleport());
            for (int h = 0; h < hands.length; h++) if (handShown[h]) packets.add(hands[h].teleport());
            broadcast(packets, null);
        }
    }

    public void yaw(float yaw) {
        this.yaw = yaw;
    }

    public float yaw() {
        return yaw;
    }

    public @NotNull Location location() {
        synchronized (this) {
            return base.clone();
        }
    }

    public boolean valid() {
        return !closed;
    }

    // ---- Pose ---------------------------------------------------------------------------------------------------------

    public void apply(@NotNull Pose pose) {
        synchronized (this) {
            if (closed) return;
            lastPose = pose;
            place(pose);
        }
        flush();
    }

    /** Sends what changed since the last bundle, all pieces together. */
    private void flush() {
        synchronized (this) {
            send(null);
        }
    }

    /** What changed since the last bundle, plus one extra packet if given, in one bundle to every viewer. */
    private void send(@Nullable Object extra) {
        synchronized (this) {
            if (closed) return;
            var packets = new ArrayList<Object>(parts.length + hands.length);
            Object ownHead = null;
            int head = headIndex();
            for (int i = 0; i < parts.length; i++) {
                var data = parts[i].dirty();
                if (data == null) continue;
                packets.add(data);
                if (i == head && packCenter[i] == null) ownHead = data;
            }
            for (int h = 0; h < hands.length; h++) {
                var data = hands[h].dirty();
                if (data != null && handShown[h]) packets.add(data);
            }
            if (extra != null) packets.add(extra);
            broadcast(packets, ownHead);
        }
    }

    private void place(Pose pose) {
        yawRot.identity().rotateY((float) Math.toRadians(-yaw));
        for (int i = 0; i < parts.length; i++) {
            var box = boxes[i];
            pose.box(pieces.get(i), box);
            box.size.mul(scale);
            box.center.mul(scale);
            usable[i] = packCenter[i] == null;
        }
        seams.apply(boxes, usable);
        for (int i = 0; i < parts.length; i++) {
            var piece = pieces.get(i);
            var box = boxes[i];
            size.set(box.size);
            center.set(box.center);
            yawRot.transform(center, trans);
            if (i == focusPiece) focus = new Where(where.world(), base.getX() + trans.x, base.getY() + trans.y, base.getZ() + trans.z);
            world.set(yawRot).mul(box.rotation);
            if (piece.kind() == Rig.Kind.HEAD) {
                world.transform(0F, 0F, 1F, headForward);
                world.transform(0F, 1F, 0F, headUp);
                eye = new Eye(where.world(), base.getX() + trans.x, base.getY() + trans.y, base.getZ() + trans.z,
                    headForward.x, headForward.y, headForward.z, headUp.x, headUp.y, headUp.z);
            }
            if (riding) trans.y -= (float) rideHeight;
            var display = parts[i].api;
            if (packCenter[i] != null) {
                // The pack model is drawn at its natural size; joints are stretched per axis. Its box is not centred on the model's
                // origin, so the origin goes where it puts the box centre on the piece centre.
                packScale.set(size.x / piece.w(), size.y / piece.h(), size.z / piece.d());
                packOffset.set(packCenter[i]).mul(packScale);
                world.transform(packOffset);
                trans.sub(packOffset);
                display.setTransformation(new Transformation(new Vector3f(trans), new Quaternionf(world), new Vector3f(packScale), new Quaternionf()));
            } else if (skull[i]) {
                scaleVec.set(size).mul(2F);
                world.transform(0F, size.y / 2F, 0F, offset);
                trans.add(offset);
                display.setTransformation(new Transformation(new Vector3f(trans), new Quaternionf(world), new Vector3f(scaleVec), new Quaternionf(SPIN)));
            } else {
                display.setTransformation(new Transformation(new Vector3f(trans), new Quaternionf(world), new Vector3f(size), new Quaternionf()));
            }
            // The client only blends from the old pose to the new one when the start of the blend comes with it.
            display.setInterpolationDelay(0);
        }
        placeHand(RIGHT, pose, Rig.R_FOREARM);
        placeHand(LEFT, pose, Rig.L_FOREARM);
    }

    private final Pose.Box handBox = new Pose.Box();
    private static final Rig.Piece[] HAND_PIECES = {
        new Rig.Piece("rhand", Rig.R_FOREARM, null, Rig.Kind.LIMB, Rig.RIGHT_HAND, 0F, 0F, 0F, null),
        new Rig.Piece("lhand", Rig.L_FOREARM, null, Rig.Kind.LIMB, Rig.LEFT_HAND, 0F, 0F, 0F, null)
    };

    private void placeHand(int hand, Pose pose, int node) {
        if (!handShown[hand]) return;
        pose.box(node == Rig.R_FOREARM ? HAND_PIECES[0] : HAND_PIECES[1], handBox);
        center.set(handBox.center).mul(scale);
        yawRot.transform(center, trans);
        // The hand bone of BetterModelAnim's rig: turned a quarter so a held item points forward, like the vanilla hand.
        world.set(yawRot).mul(handBox.rotation).rotateX((float) (Math.PI / 2));
        if (riding) trans.y -= (float) rideHeight;
        var display = hands[hand].api;
        display.setTransformation(new Transformation(new Vector3f(trans), new Quaternionf(world), new Vector3f(scale, scale, scale), new Quaternionf()));
        display.setInterpolationDelay(0);
    }

    public void close() {
        synchronized (this) {
            if (closed) return;
            var ids = allIds();
            var viewers = new ArrayList<Player>();
            for (var id : audience) {
                var viewer = plugin.getServer().getPlayer(id);
                if (viewer != null && viewer.isOnline()) viewers.add(viewer);
            }
            closed = true;
            audience.clear();
            var remove = wire.remove(ids);
            for (var viewer : viewers) wire.send(viewer, remove);
        }
    }

    public boolean closed() {
        return closed;
    }

    public boolean slim() {
        return slim;
    }

    public @Nullable RigSet set() {
        return set;
    }
}
