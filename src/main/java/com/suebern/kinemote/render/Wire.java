package com.suebern.kinemote.render;

import io.netty.buffer.Unpooled;
import org.bukkit.World;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * The server's own classes, reached by name (Paper runs with Mojang's names): display entities that exist only as packets, the
 * way BetterModelAnim draws its models. Nothing here is ever added to a world, so it is never ticked, saved or tracked by the
 * server; every viewer is told about it by hand, and every change of one tick reaches the viewer in a single bundle.
 */
final class Wire {
    private static volatile Wire instance;

    private final Constructor<?> itemDisplay;
    private final Object itemDisplayType;
    private final Method worldHandle, bukkitEntity, entityId, entityUuid, setPos, entityData, packDirty, nonDefault;
    private final Constructor<?> addPacket, dataPacket, removePacket, bundlePacket, friendlyBuf;
    private final Object zero;
    private final Method teleport, moveOf, passengersDecode, writeVarInt, writeVarIntArray;
    private final Object passengersCodec;
    private final Method playerHandle, send;
    private final Field connection;
    // Ids of the display's data entries, read from the server so a version bump cannot silently shift them.
    private final Method valueId;
    private final int startDeltaId;
    private final java.util.Set<Integer> transformIds = new java.util.HashSet<>();

    private Wire(@NotNull World world) throws ReflectiveOperationException {
        ClassLoader loader = world.getClass().getClassLoader();
        worldHandle = world.getClass().getMethod("getHandle");
        Object level = worldHandle.invoke(world);
        Class<?> entity = Class.forName("net.minecraft.world.entity.Entity", false, loader);
        Class<?> entityType = Class.forName("net.minecraft.world.entity.EntityType", false, loader);
        Class<?> levelClass = Class.forName("net.minecraft.world.level.Level", false, loader);
        Class<?> display = Class.forName("net.minecraft.world.entity.Display$ItemDisplay", false, loader);
        itemDisplay = display.getConstructor(entityType, levelClass);
        itemDisplayType = entityType.getField("ITEM_DISPLAY").get(null);
        bukkitEntity = entity.getMethod("getBukkitEntity");
        entityId = entity.getMethod("getId");
        entityUuid = entity.getMethod("getUUID");
        setPos = entity.getMethod("setPos", double.class, double.class, double.class);
        entityData = entity.getMethod("getEntityData");
        Class<?> synched = Class.forName("net.minecraft.network.syncher.SynchedEntityData", false, loader);
        packDirty = synched.getMethod("packDirty");
        nonDefault = synched.getMethod("getNonDefaultValues");
        Class<?> vec3 = Class.forName("net.minecraft.world.phys.Vec3", false, loader);
        zero = vec3.getField("ZERO").get(null);
        String game = "net.minecraft.network.protocol.game.";
        addPacket = Class.forName(game + "ClientboundAddEntityPacket", false, loader).getConstructor(int.class, UUID.class, double.class,
            double.class, double.class, float.class, float.class, entityType, int.class, vec3, double.class);
        dataPacket = Class.forName(game + "ClientboundSetEntityDataPacket", false, loader).getConstructor(int.class, List.class);
        removePacket = Class.forName(game + "ClientboundRemoveEntitiesPacket", false, loader).getConstructor(int[].class);
        bundlePacket = Class.forName(game + "ClientboundBundlePacket", false, loader).getConstructor(Iterable.class);
        Class<?> moveRotation = Class.forName("net.minecraft.world.entity.PositionMoveRotation", false, loader);
        moveOf = moveRotation.getMethod("of", entity);
        teleport = Class.forName(game + "ClientboundTeleportEntityPacket", false, loader).getMethod("teleport", int.class, moveRotation,
            Set.class, boolean.class);
        Class<?> passengers = Class.forName(game + "ClientboundSetPassengersPacket", false, loader);
        passengersCodec = passengers.getField("STREAM_CODEC").get(null);
        passengersDecode = Class.forName("net.minecraft.network.codec.StreamDecoder", false, loader).getMethod("decode", Object.class);
        Class<?> friendly = Class.forName("net.minecraft.network.FriendlyByteBuf", false, loader);
        friendlyBuf = friendly.getConstructor(io.netty.buffer.ByteBuf.class);
        writeVarInt = friendly.getMethod("writeVarInt", int.class);
        writeVarIntArray = friendly.getMethod("writeVarIntArray", int[].class);
        Class<?> craftPlayer = Class.forName(world.getClass().getPackageName() + ".entity.CraftPlayer", false, loader);
        playerHandle = craftPlayer.getMethod("getHandle");
        Class<?> serverPlayer = Class.forName("net.minecraft.server.level.ServerPlayer", false, loader);
        connection = serverPlayer.getField("connection");
        Class<?> packet = Class.forName("net.minecraft.network.protocol.Packet", false, loader);
        send = connection.getType().getMethod("send", packet);
        Class<?> dataValue = Class.forName("net.minecraft.network.syncher.SynchedEntityData$DataValue", false, loader);
        valueId = dataValue.getMethod("id");
        Class<?> accessor = Class.forName("net.minecraft.network.syncher.EntityDataAccessor", false, loader);
        Method accessorId = accessor.getMethod("id");
        Class<?> base = Class.forName("net.minecraft.world.entity.Display", false, loader);
        startDeltaId = (int) accessorId.invoke(staticField(base, "DATA_TRANSFORMATION_INTERPOLATION_START_DELTA_TICKS_ID"));
        for (String name : new String[] { "DATA_TRANSLATION_ID", "DATA_SCALE_ID", "DATA_LEFT_ROTATION_ID", "DATA_RIGHT_ROTATION_ID" })
            transformIds.add((int) accessorId.invoke(staticField(base, name)));
        // A first display proves the whole chain before any rig relies on it.
        new Fake(this, level);
    }

    private static Object staticField(Class<?> owner, String name) throws ReflectiveOperationException {
        Field field = owner.getDeclaredField(name);
        field.setAccessible(true);
        return field.get(null);
    }

    /**
     * The client restarts a display's blend whenever the start-delay entry arrives, even if the pose did not change: the piece
     * then replays its last step from the beginning. The server forces that entry dirty on every call, so it is dropped from
     * any update that carries no new pose (BetterModelAnim only ever sends it together with one).
     */
    private @Nullable List<?> withoutIdleRestart(@NotNull List<?> values) throws ReflectiveOperationException {
        boolean moved = false;
        for (Object value : values) if (transformIds.contains((int) valueId.invoke(value))) moved = true;
        if (moved) return values;
        var kept = new ArrayList<Object>(values.size());
        for (Object value : values) if ((int) valueId.invoke(value) != startDeltaId) kept.add(value);
        return kept.isEmpty() ? null : kept;
    }

    /** The shared wiring, built on first use; throws if this server's classes are not the expected ones. */
    static @NotNull Wire of(@NotNull World world) {
        var ready = instance;
        if (ready != null) return ready;
        synchronized (Wire.class) {
            if (instance == null) {
                try {
                    instance = new Wire(world);
                } catch (ReflectiveOperationException e) {
                    throw new IllegalStateException("Kinemote cannot draw models on this server version", e);
                }
            }
            return instance;
        }
    }

    @NotNull Fake display(@NotNull World world) {
        try {
            return new Fake(this, worldHandle.invoke(world));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** One bundle with every packet of the list: the client applies all of it in the same frame. */
    @NotNull Object bundle(@NotNull List<Object> packets) {
        try {
            return bundlePacket.newInstance(new ArrayList<>(packets));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    @NotNull Object remove(int @NotNull [] ids) {
        try {
            return removePacket.newInstance((Object) ids);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Tells the client these entities ride the given vehicle (only the client: the server never sees them as passengers). */
    @NotNull Object passengers(int vehicle, int @NotNull [] riders) {
        var raw = Unpooled.buffer();
        try {
            Object buf = friendlyBuf.newInstance(raw);
            writeVarInt.invoke(buf, vehicle);
            writeVarIntArray.invoke(buf, (Object) riders);
            return passengersDecode.invoke(passengersCodec, buf);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        } finally {
            raw.release();
        }
    }

    int entityId(@NotNull Player player) {
        try {
            return entityId.invoke(playerHandle.invoke(player)) instanceof Integer id ? id : player.getEntityId();
        } catch (ReflectiveOperationException e) {
            return player.getEntityId();
        }
    }

    void send(@NotNull Player player, @NotNull Object packet) {
        try {
            Object handle = playerHandle.invoke(player);
            Object conn = connection.get(handle);
            if (conn != null) send.invoke(conn, packet);
        } catch (ReflectiveOperationException ignored) {
            // the player left while the packet was on its way
        }
    }

    /** A display entity that only exists in packets. Its Bukkit face is used to set its data, exactly as for a real one. */
    static final class Fake {
        private final Wire wire;
        private final Object handle;
        final ItemDisplay api;
        final int id;
        private final UUID uuid;
        private double x, y, z;

        private Fake(Wire wire, Object level) throws ReflectiveOperationException {
            this.wire = wire;
            this.handle = wire.itemDisplay.newInstance(wire.itemDisplayType, level);
            this.api = (ItemDisplay) wire.bukkitEntity.invoke(handle);
            this.id = (int) wire.entityId.invoke(handle);
            this.uuid = (UUID) wire.entityUuid.invoke(handle);
        }

        void at(double x, double y, double z) {
            this.x = x;
            this.y = y;
            this.z = z;
            try {
                wire.setPos.invoke(handle, x, y, z);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        }

        @NotNull Object spawn() {
            try {
                return wire.addPacket.newInstance(id, uuid, x, y, z, 0F, 0F, wire.itemDisplayType, 0, wire.zero, 0D);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        }

        @NotNull Object teleport() {
            try {
                return wire.teleport.invoke(null, id, wire.moveOf.invoke(null, handle), Set.of(), false);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        }

        /** Everything a new viewer needs (null if the display is still all defaults). */
        @Nullable Object full() {
            return data(wire.nonDefault);
        }

        /** Only what changed since the last call (null if nothing did). */
        @Nullable Object dirty() {
            return data(wire.packDirty, true);
        }

        private Object data(Method which) {
            return data(which, false);
        }

        private Object data(Method which, boolean update) {
            try {
                Object values = which.invoke(wire.entityData.invoke(handle));
                if (!(values instanceof List<?> list) || list.isEmpty()) return null;
                if (update) list = wire.withoutIdleRestart(list);
                if (list == null) return null;
                return wire.dataPacket.newInstance(id, list);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        }
    }
}
