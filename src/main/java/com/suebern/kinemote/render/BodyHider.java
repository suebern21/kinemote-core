package com.suebern.kinemote.render;

import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import com.suebern.kinemote.sched.Sched;
import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;

import java.util.EnumMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.Map;
import java.util.UUID;

public final class BodyHider implements Listener {
    private static final EquipmentSlot[] SLOTS = { EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET,
        EquipmentSlot.HAND, EquipmentSlot.OFF_HAND };
    private static final double RANGE = 64;

    private final Plugin plugin;
    private final NamespacedKey marker;
    private final Map<UUID, Boolean> wasInvisible = new ConcurrentHashMap<>();
    private final Map<UUID, Sched.Handle> loops = new ConcurrentHashMap<>();
    private final Audience audience;
    private final PacketGuard guard;

    public BodyHider(@NotNull Plugin plugin, @NotNull Audience audience) {
        this.plugin = plugin;
        this.audience = audience;
        this.marker = new NamespacedKey(plugin, "emote_invisible");
        // What is held goes out of sight by rewriting the packets that would draw it (as BetterModelAnim does), not by sending an
        // empty hand every few ticks: nothing flashes when the player changes slot.
        this.guard = new PacketGuard(plugin, p -> Sched.entityLater(p, p::updateInventory, 1L));
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        for (var online : Bukkit.getOnlinePlayers()) guard.inject(online);
    }

    public void hide(@NotNull Player player) {
        if (wasInvisible.containsKey(player.getUniqueId())) return;
        wasInvisible.put(player.getUniqueId(), player.isInvisible());
        player.getPersistentDataContainer().set(marker, PersistentDataType.BYTE, (byte) 1);
        player.setInvisible(true);
        guard.hide(player);
        send(player, true);
        if (guard.ready()) player.updateInventory();
        var uuid = player.getUniqueId();
        loops.put(uuid, Sched.entityTimer(player, () -> send(player, true), () -> wasInvisible.remove(uuid), 5L, 5L));
    }

    public void show(@NotNull Player player) {
        var loop = loops.remove(player.getUniqueId());
        if (loop != null) loop.cancel();
        var was = wasInvisible.remove(player.getUniqueId());
        if (was == null) return;
        player.setInvisible(was);
        player.getPersistentDataContainer().remove(marker);
        guard.show(player);
        send(player, false);
        player.updateInventory();
    }

    public boolean hidden(@NotNull UUID uuid) {
        return wasInvisible.containsKey(uuid);
    }

    public void stop() {
        loops.values().forEach(Sched.Handle::cancel);
        loops.clear();
        guard.stop();
        if (Sched.folia()) {
            wasInvisible.clear();
            return;
        }
        for (var uuid : new java.util.ArrayList<>(wasInvisible.keySet())) {
            var p = plugin.getServer().getPlayer(uuid);
            if (p != null) show(p);
        }
    }

    private void send(Player player, boolean empty) {
        Map<EquipmentSlot, ItemStack> items = new EnumMap<>(EquipmentSlot.class);
        var equipment = player.getEquipment();
        for (var slot : SLOTS) items.put(slot, empty ? new ItemStack(org.bukkit.Material.AIR) : equipment.getItem(slot));
        // An invisible player still draws what is in the hands and on the body, in the third-person view and in the first-person one.
        // The player's own screen is emptied too, so the item is only ever seen in the hand of the model. This is a picture sent to
        // that one client: the real inventory is never touched, and it is sent back whole when the inventory opens and when the emote ends.
        // The player's own screen is never emptied: what is held stays in the hand, in the player's view, always.
        if (!guard.ready() && !empty && !screenOpen(player)) player.sendEquipmentChange(player, items);
        var location = player.getLocation();
        var at = new DisplayRig.Where(location.getWorld().getUID(), location.getX(), location.getY(), location.getZ());
        audience.near(at, RANGE).forEach(uuid -> {
            var viewer = Bukkit.getPlayer(uuid);
            if (viewer != null && viewer != player) viewer.sendEquipmentChange(player, items);
        });
    }

    /** The server sends the slot again when the player changes what is held; the model's hand stays the only place it is seen. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onHeld(org.bukkit.event.player.PlayerItemHeldEvent event) {
        again(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onSwap(org.bukkit.event.player.PlayerSwapHandItemsEvent event) {
        again(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onDrop(org.bukkit.event.player.PlayerDropItemEvent event) {
        again(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onClick(org.bukkit.event.inventory.InventoryCloseEvent event) {
        if (!(event.getPlayer() instanceof Player player)) return;
        guard.screen(player.getUniqueId(), false);
        again(player);
    }

    @EventHandler
    public void onQuit(org.bukkit.event.player.PlayerQuitEvent event) {
        guard.eject(event.getPlayer().getUniqueId());
    }

    private boolean screenOpen(@NotNull Player player) {
        return player.getOpenInventory().getTopInventory().getType() != org.bukkit.event.inventory.InventoryType.CRAFTING
            || player.getOpenInventory().getCursor() != null && !player.getOpenInventory().getCursor().getType().isAir();
    }

    /** With any screen open the player sees the real thing, so a click never lands on a slot that looks empty. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onOpen(org.bukkit.event.inventory.InventoryOpenEvent event) {
        if (!(event.getPlayer() instanceof Player player) || !wasInvisible.containsKey(player.getUniqueId())) return;
        guard.screen(player.getUniqueId(), true);
        Sched.entityLater(player, () -> {
            if (!guard.ready()) {
                var equipment = player.getEquipment();
                Map<EquipmentSlot, ItemStack> real = new EnumMap<>(EquipmentSlot.class);
                for (var slot : SLOTS) real.put(slot, equipment.getItem(slot));
                player.sendEquipmentChange(player, real);
            }
            player.updateInventory();
        }, 1L);
    }

    private void again(@NotNull Player player) {
        if (!wasInvisible.containsKey(player.getUniqueId())) return;
        for (long delay : new long[] { 1L, 3L }) Sched.entityLater(player, () -> {
            if (player.isOnline() && wasInvisible.containsKey(player.getUniqueId())) {
                send(player, true);
                if (guard.ready()) player.updateInventory();
            }
        }, delay);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onJoin(PlayerJoinEvent event) {
        var p = event.getPlayer();
        guard.inject(p);
        if (wasInvisible.containsKey(p.getUniqueId())) return;
        if (p.getPersistentDataContainer().has(marker, PersistentDataType.BYTE)) {
            p.getPersistentDataContainer().remove(marker);
            p.setInvisible(false);
        }
    }
}
