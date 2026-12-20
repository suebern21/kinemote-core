package com.suebern.kinemote.render;

import io.netty.channel.Channel;
import io.netty.channel.ChannelDuplexHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelPromise;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.logging.Level;

/**
 * Keeps what a player is holding and wearing out of sight while the emote model holds and wears it, the way BetterModelAnim does:
 * the packets that would draw it are rewritten on their way out, so it never shows for a tick and then goes away.
 *
 * <ul>
 *   <li>Everybody who receives the equipment of an emoting player gets an empty one.</li>
 *   <li>The emoting player's own screen has the armour slots, the off hand and the selected hotbar slot emptied (a picture sent to
 *       that client only: the real inventory is never touched). While any inventory screen is open the real items are sent.</li>
 *   <li>When the player moves to another hotbar slot the whole inventory is sent again one tick later, so the new slot is emptied and
 *       the old one comes back.</li>
 * </ul>
 */
final class PacketGuard {
    private static final String HANDLER = "kinemote_guard";
    /** Slots of the player's own inventory menu: armour 5 to 8, off hand 45; the hotbar starts at 36. */
    private static final int[] BODY_SLOTS = { 5, 6, 7, 8, 45 };
    private static final int HOTBAR = 36;

    private final Plugin plugin;
    private final Map<Integer, UUID> hidden = new ConcurrentHashMap<>();
    private final Set<UUID> screens = ConcurrentHashMap.newKeySet();
    private final Map<UUID, Channel> channels = new ConcurrentHashMap<>();
    private final Consumer<Player> afterHeld;
    private volatile boolean ready;

    private Method getHandle;
    private Field connectionField, networkField, channelField;
    private Class<?> equipmentPacket, slotPacket, contentPacket, bundlePacket, carriedPacket, itemStackClass;
    private Method equipmentEntity, equipmentSlots, slotContainer, slotState, slotIndex, contentContainer, contentState, contentItems, contentCarried, bundleSubs;
    private Constructor<?> equipmentNew, slotNew, contentNew, bundleNew;
    private Method pairOf, pairFirst, pairSecond;
    private Object empty;

    PacketGuard(@NotNull Plugin plugin, @NotNull Consumer<Player> afterHeld) {
        this.plugin = plugin;
        this.afterHeld = afterHeld;
        try {
            setup();
            ready = true;
        } catch (Throwable t) {
            plugin.getLogger().log(Level.WARNING, "Could not prepare the packet filter for held items; they are hidden by the slower way", t);
        }
    }

    boolean ready() {
        return ready;
    }

    private void setup() throws Exception {
        var craft = Class.forName(plugin.getServer().getClass().getPackageName() + ".entity.CraftPlayer");
        getHandle = craft.getMethod("getHandle");
        var serverPlayer = getHandle.getReturnType();
        connectionField = serverPlayer.getField("connection");
        var listener = connectionField.getType();
        for (Class<?> c = listener; c != null && networkField == null; c = c.getSuperclass()) {
            for (var f : c.getDeclaredFields()) {
                if (f.getType().getName().equals("net.minecraft.network.Connection")) {
                    f.setAccessible(true);
                    networkField = f;
                    break;
                }
            }
        }
        if (networkField == null) throw new NoSuchFieldException("net.minecraft.network.Connection");
        channelField = networkField.getType().getField("channel");
        var loader = serverPlayer.getClassLoader();
        itemStackClass = Class.forName("net.minecraft.world.item.ItemStack", false, loader);
        empty = itemStackClass.getField("EMPTY").get(null);
        equipmentPacket = Class.forName("net.minecraft.network.protocol.game.ClientboundSetEquipmentPacket", false, loader);
        equipmentEntity = equipmentPacket.getMethod("getEntity");
        equipmentSlots = equipmentPacket.getMethod("getSlots");
        equipmentNew = equipmentPacket.getConstructor(int.class, List.class);
        slotPacket = Class.forName("net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket", false, loader);
        slotContainer = slotPacket.getMethod("getContainerId");
        slotState = slotPacket.getMethod("getStateId");
        slotIndex = slotPacket.getMethod("getSlot");
        slotNew = slotPacket.getConstructor(int.class, int.class, int.class, itemStackClass);
        contentPacket = Class.forName("net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket", false, loader);
        contentContainer = accessor(contentPacket, "containerId", "getContainerId");
        contentState = accessor(contentPacket, "stateId", "getStateId");
        contentItems = accessor(contentPacket, "items", "getItems");
        contentCarried = accessor(contentPacket, "carriedItem", "getCarriedItem");
        contentNew = contentPacket.getConstructor(int.class, int.class, List.class, itemStackClass);
        bundlePacket = Class.forName("net.minecraft.network.protocol.game.ClientboundBundlePacket", false, loader);
        bundleSubs = bundlePacket.getMethod("subPackets");
        bundleNew = bundlePacket.getConstructor(Iterable.class);
        carriedPacket = Class.forName("net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket", false, loader);
        var pair = Class.forName("com.mojang.datafixers.util.Pair", false, loader);
        pairOf = pair.getMethod("of", Object.class, Object.class);
        pairFirst = pair.getMethod("getFirst");
        pairSecond = pair.getMethod("getSecond");
    }

    private static Method accessor(Class<?> type, String... names) throws NoSuchMethodException {
        for (var name : names) {
            try {
                return type.getMethod(name);
            } catch (NoSuchMethodException ignored) {
                // next name
            }
        }
        throw new NoSuchMethodException(type.getName() + " " + String.join("/", names));
    }

    /** Starts filtering for a player. Safe to call again. */
    void inject(@NotNull Player player) {
        if (!ready || channels.containsKey(player.getUniqueId())) return;
        try {
            var handle = getHandle.invoke(player);
            var channel = (Channel) channelField.get(networkField.get(connectionField.get(handle)));
            var uuid = player.getUniqueId();
            channel.eventLoop().execute(() -> {
                if (channel.pipeline().get(HANDLER) != null) channel.pipeline().remove(HANDLER);
                var anchor = channel.pipeline().get("packet_handler") != null ? "packet_handler" : null;
                var handler = new Handler(player);
                if (anchor != null) channel.pipeline().addBefore(anchor, HANDLER, handler);
                else channel.pipeline().addLast(HANDLER, handler);
            });
            channels.put(uuid, channel);
        } catch (Throwable t) {
            plugin.getLogger().log(Level.WARNING, "Could not filter the packets of " + player.getName(), t);
        }
    }

    void eject(@NotNull UUID uuid) {
        var channel = channels.remove(uuid);
        screens.remove(uuid);
        if (channel == null) return;
        channel.eventLoop().execute(() -> {
            if (channel.pipeline().get(HANDLER) != null) channel.pipeline().remove(HANDLER);
        });
    }

    void stop() {
        for (var uuid : new ArrayList<>(channels.keySet())) eject(uuid);
        hidden.clear();
    }

    void hide(@NotNull Player player) {
        hidden.put(player.getEntityId(), player.getUniqueId());
    }

    void show(@NotNull Player player) {
        hidden.remove(player.getEntityId());
    }

    /** True while an inventory screen is open for the player: the real items are sent then, so no click lands on an empty-looking slot. */
    void screen(@NotNull UUID uuid, boolean open) {
        if (open) screens.add(uuid);
        else screens.remove(uuid);
    }

    private final class Handler extends ChannelDuplexHandler {
        private final Player player;
        private final UUID uuid;

        Handler(Player player) {
            this.player = player;
            this.uuid = player.getUniqueId();
        }

        @Override
        public void write(ChannelHandlerContext ctx, Object msg, ChannelPromise promise) throws Exception {
            Object out = msg;
            try {
                out = filter(msg);
            } catch (Throwable t) {
                plugin.getLogger().log(Level.FINE, "Packet filter skipped a packet", t);
            }
            super.write(ctx, out, promise);
        }

        @Override
        public void channelRead(ChannelHandlerContext ctx, Object msg) throws Exception {
            if (carriedPacket.isInstance(msg) && hidden.containsValue(uuid)) afterHeld.accept(player);
            super.channelRead(ctx, msg);
        }

        private Object filter(Object msg) throws Exception {
            if (hidden.isEmpty()) return msg;
            if (equipmentPacket.isInstance(msg)) {
                if (!hidden.containsKey((int) equipmentEntity.invoke(msg))) return msg;
                var slots = (List<?>) equipmentSlots.invoke(msg);
                var blank = new ArrayList<Object>(slots.size());
                for (var pair : slots) blank.add(pairOf.invoke(null, pairFirst.invoke(pair), empty));
                return equipmentNew.newInstance((int) equipmentEntity.invoke(msg), blank);
            }
            if (slotPacket.isInstance(msg) && own()) {
                int container = (int) slotContainer.invoke(msg), slot = (int) slotIndex.invoke(msg);
                if (container == 0 && body(slot)) return slotNew.newInstance(container, (int) slotState.invoke(msg), slot, empty);
                return msg;
            }
            if (contentPacket.isInstance(msg) && own()) {
                int container = (int) contentContainer.invoke(msg);
                if (container != 0) return msg;
                var items = new ArrayList<Object>((List<?>) contentItems.invoke(msg));
                for (int slot : BODY_SLOTS) if (slot < items.size()) items.set(slot, empty);
                int held = HOTBAR + player.getInventory().getHeldItemSlot();
                if (held < items.size()) items.set(held, empty);
                return contentNew.newInstance(container, (int) contentState.invoke(msg), items, contentCarried.invoke(msg));
            }
            if (bundlePacket.isInstance(msg)) {
                var changed = false;
                var list = new ArrayList<Object>();
                for (var sub : (Iterable<?>) bundleSubs.invoke(msg)) {
                    var filtered = filter(sub);
                    changed |= filtered != sub;
                    list.add(filtered);
                }
                return changed ? bundleNew.newInstance(list) : msg;
            }
            return msg;
        }

        /** This connection belongs to a player whose emote is playing and who has no inventory screen open. */
        private boolean own() {
            return hidden.containsValue(uuid) && !screens.contains(uuid);
        }

        private boolean body(int slot) {
            for (int s : BODY_SLOTS) if (s == slot) return true;
            return slot == HOTBAR + player.getInventory().getHeldItemSlot();
        }
    }
}
