package com.suebern.kinemote.render;

import com.suebern.kinemote.sched.Sched;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;

public final class Audience implements Listener {
    public static final double RANGE = 64;
    private static final long PERIOD = 10L;

    private final Plugin plugin;
    private final Map<UUID, Sched.Handle> loops = new ConcurrentHashMap<>();
    private final Map<UUID, DisplayRig.Where> positions = new ConcurrentHashMap<>();
    private final Set<DisplayRig> rigs = ConcurrentHashMap.newKeySet();

    public Audience(@NotNull Plugin plugin) {
        this.plugin = plugin;
    }

    public void start() {
        Bukkit.getPluginManager().registerEvents(this, plugin);
        for (var player : Bukkit.getOnlinePlayers()) track(player);
    }

    public void stop() {
        loops.values().forEach(Sched.Handle::cancel);
        loops.clear();
        positions.clear();
        rigs.clear();
    }

    public void register(@NotNull DisplayRig rig) {
        rigs.add(rig);
        var where = rig.where();
        positions.forEach((uuid, at) -> {
            if (!at.world().equals(where.world()) || where.distanceSquared(at.x(), at.y(), at.z()) > RANGE * RANGE) return;
            var viewer = Bukkit.getPlayer(uuid);
            if (viewer != null) Sched.entity(viewer, () -> evaluate(viewer, rig));
        });
    }

    public void unregister(@NotNull DisplayRig rig) {
        rigs.remove(rig);
    }

    public @NotNull Stream<UUID> near(@NotNull DisplayRig.Where center, double range) {
        return positions.entrySet().stream()
            .filter(entry -> entry.getValue().world().equals(center.world())
                && center.distanceSquared(entry.getValue().x(), entry.getValue().y(), entry.getValue().z()) <= range * range)
            .map(Map.Entry::getKey);
    }

    private void track(@NotNull Player player) {
        var uuid = player.getUniqueId();
        loops.computeIfAbsent(uuid, key -> Sched.entityTimer(player, () -> tick(player), () -> untrack(uuid), 1L, PERIOD));
    }

    private void untrack(@NotNull UUID uuid) {
        var loop = loops.remove(uuid);
        if (loop != null) loop.cancel();
        positions.remove(uuid);
        for (var rig : rigs) rig.forget(uuid);
    }

    private void tick(@NotNull Player player) {
        if (!player.isOnline()) return;
        var location = player.getLocation();
        positions.put(player.getUniqueId(), new DisplayRig.Where(location.getWorld().getUID(), location.getX(), location.getY(), location.getZ()));
        for (var rig : rigs) evaluate(player, rig);
    }

    private void evaluate(@NotNull Player viewer, @NotNull DisplayRig rig) {
        if (rig.closed() || !viewer.isOnline()) return;
        var location = viewer.getLocation();
        var at = new DisplayRig.Where(location.getWorld().getUID(), location.getX(), location.getY(), location.getZ());
        if (rig.wants(viewer, at, RANGE)) rig.show(viewer);
        else rig.hide(viewer);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        track(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        untrack(event.getPlayer().getUniqueId());
    }

    /**
     * A new world or a respawn makes the client drop every entity it knew. The models are drawn only in packets, so nothing would
     * send them again: the viewer is forgotten here and the next check shows each model to it from scratch.
     */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onWorld(PlayerChangedWorldEvent event) {
        refresh(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onRespawn(PlayerRespawnEvent event) {
        refresh(event.getPlayer());
    }

    private void refresh(@NotNull Player player) {
        var uuid = player.getUniqueId();
        for (var rig : rigs) rig.forget(uuid);
        Sched.entityLater(player, () -> tick(player), 2L);
    }
}
