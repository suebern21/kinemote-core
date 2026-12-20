package com.suebern.kinemote.emote;

import com.suebern.kinemote.emote.api.EmoteOptions;
import com.suebern.kinemote.sched.Sched;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.*;
import org.bukkit.plugin.EventExecutor;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.File;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

public final class EmoteAutoEvents implements Listener {
    private final Plugin plugin;
    private final EmoteRegistry registry;
    private final File file;
    private volatile YamlConfiguration yaml = new YamlConfiguration();

    private final Set<UUID> joining = ConcurrentHashMap.newKeySet();
    private final Map<UUID, Sched.Handle> joinTimeout = new ConcurrentHashMap<>();

    private final Set<UUID> banned = ConcurrentHashMap.newKeySet();

    private final Set<UUID> dead = ConcurrentHashMap.newKeySet();

    private final Map<UUID, Long> lastActivity = new ConcurrentHashMap<>();
    private final Set<UUID> afk = ConcurrentHashMap.newKeySet();
    private final Map<UUID, String> afkEmote = new ConcurrentHashMap<>();
    private volatile String afkSource = "builtin";

    EmoteAutoEvents(@NotNull Plugin plugin, @NotNull EmoteRegistry registry) {
        this.plugin = plugin;
        this.registry = registry;
        this.file = new File(new File(plugin.getDataFolder(), "emotes"), "events.yml");
    }

    public void start() {
        reload();
        Bukkit.getPluginManager().registerEvents(this, plugin);
        hookAfk();
        for (var player : Bukkit.getOnlinePlayers()) watchAfk(player);
    }

    public synchronized void reload() {
        file.getParentFile().mkdirs();
        var y = new YamlConfiguration();
        if (file.exists()) {
            try {
                y.load(file);
            } catch (Exception e) {
                plugin.getLogger().log(Level.WARNING, "emotes/events.yml has an error", e);
            }
        }
        boolean changed = false;
        changed |= def(y, "join.max-wait-seconds", 30, null);
        changed |= def(y, "ban.emote", "", "When banned (replaces the quit emote)");
        changed |= def(y, "teleport.from", "", "Copy that stays where the player was");
        changed |= def(y, "teleport.min-distance", 8, "Blocks: shorter teleports are not animated");
        changed |= def(y, "teleport.causes", List.of("COMMAND", "PLUGIN", "ENDER_PEARL", "UNKNOWN"), "Paper teleport causes that animate");
        changed |= def(y, "afk.builtin-minutes", 5, null);
        changed |= def(y, "bends", true, "Bent elbows, knees and spine in these animations");
        changed |= def(y, "disabled-worlds", List.of(), null);
        yaml = y;
        if (changed) {
            try {
                y.save(file);
            } catch (Exception e) {
                plugin.getLogger().log(Level.WARNING, "Could not save emotes/events.yml", e);
            }
        }
    }

    private static boolean def(@NotNull YamlConfiguration y, @NotNull String path, @NotNull Object value, @Nullable String comment) {
        if (y.contains(path)) return false;
        y.set(path, value);
        return true;
    }

    private @Nullable String emote(@NotNull String path, @NotNull Location where) {
        var id = yaml.getString(path, "");
        if (id == null || id.isBlank()) return null;
        if (where.getWorld() != null && yaml.getStringList("disabled-worlds").contains(where.getWorld().getName())) return null;
        return id.trim().toLowerCase(Locale.ROOT);
    }

    private @Nullable String moment(@NotNull Moments.Moment m, @NotNull Player player) {
        return moment(m, player, player.getLocation());
    }

    private @Nullable String moment(@NotNull Moments.Moment m, @NotNull Player player, @NotNull Location where) {
        if (where.getWorld() != null && yaml.getStringList("disabled-worlds").contains(where.getWorld().getName())) return null;
        return registry.moments().pick(player, m);
    }

    private boolean bends() {
        return yaml.getBoolean("bends", true);
    }

    private void play(@NotNull Player player, @NotNull String id, @NotNull String source) {
        var error = registry.play(player, id, EmoteOptions.builder().bends(bends()).build(), source);
        if (error != null) plugin.getLogger().info("[" + source + "] " + error);
    }

    private void later(@NotNull Player player, @NotNull Runnable task) {
        Sched.entity(player, task);
    }

    private void watchAfk(@NotNull Player player) {
        Sched.entityTimer(player, () -> checkAfk(player), null, 100L, 100L);
    }

    private void vanishFor(@NotNull Player player, boolean hidden) {
        for (var other : Bukkit.getOnlinePlayers()) {
            if (other == player) continue;
            Sched.entity(other, () -> {
                if (hidden) other.hidePlayer(plugin, player);
                else other.showPlayer(plugin, player);
            });
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        var player = event.getPlayer();
        touch(player);
        watchAfk(player);
        for (var uuid : joining) {
            var hidden = Bukkit.getPlayer(uuid);
            if (hidden != null) player.hidePlayer(plugin, hidden);
        }
        var id = moment(Moments.Moment.JOIN, player);
        if (id == null) return;
        joining.add(player.getUniqueId());
        vanishFor(player, true);

        int limit = Math.max(1, yaml.getInt("join.max-wait-seconds", 30));
        joinTimeout.put(player.getUniqueId(), Sched.entityLater(player, () -> playJoin(player, id), limit * 20L));
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPack(PlayerResourcePackStatusEvent event) {
        var player = event.getPlayer();
        if (!joining.contains(player.getUniqueId())) return;
        var status = event.getStatus();
        if (status == PlayerResourcePackStatusEvent.Status.ACCEPTED || status == PlayerResourcePackStatusEvent.Status.DOWNLOADED) return;
        var id = moment(Moments.Moment.JOIN, player);
        if (id == null) {
            reveal(player);
            return;
        }

        Sched.entityLater(player, () -> playJoin(player, id), 10L);
    }

    private void playJoin(@NotNull Player player, @NotNull String id) {
        var task = joinTimeout.remove(player.getUniqueId());
        if (task != null) task.cancel();
        if (!player.isOnline() || !joining.contains(player.getUniqueId())) return;
        var error = registry.playCopy(player, player.getLocation(), id, bends(), () -> reveal(player));
        if (error != null) {
            plugin.getLogger().info("[join] " + error);
            reveal(player);
        }
    }

    private void reveal(@NotNull Player player) {
        if (!joining.remove(player.getUniqueId())) return;
        if (!player.isOnline()) return;
        vanishFor(player, false);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onHiddenDamage(EntityDamageEvent event) {
        if (joining.contains(event.getEntity().getUniqueId())) event.setCancelled(true);
        else if (event instanceof EntityDamageByEntityEvent byEntity && joining.contains(byEntity.getDamager().getUniqueId()))
            event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onKick(PlayerKickEvent event) {
        if (event.getCause() != PlayerKickEvent.Cause.BANNED) return;
        var player = event.getPlayer();
        var id = emote("ban.emote", player.getLocation());
        if (id == null) return;
        banned.add(player.getUniqueId());
        registry.playCopy(player, player.getLocation(), id, bends(), null);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        var player = event.getPlayer();
        var uuid = player.getUniqueId();
        lastActivity.remove(uuid);
        afk.remove(uuid);
        afkEmote.remove(uuid);
        dead.remove(uuid);
        var task = joinTimeout.remove(uuid);
        if (task != null) task.cancel();
        boolean wasJoining = joining.remove(uuid);
        if (banned.remove(uuid) || wasJoining) return;
        var id = moment(Moments.Moment.QUIT, player);
        if (id != null) registry.playCopy(player, player.getLocation(), id, bends(), null);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onDeath(PlayerDeathEvent event) {
        var player = event.getEntity();
        var killer = player.getKiller();
        var id = moment(Moments.Moment.DEATH, player);
        if (id != null) {
            dead.add(player.getUniqueId());
            vanishFor(player, true);
            registry.playCopy(player, player.getLocation(), id, bends(), null);
        }
        if (killer != null && killer != player) {
            var kill = moment(Moments.Moment.KILL, killer);
            if (kill != null) later(killer, () -> {
                if (killer.isOnline() && !killer.isDead()) play(killer, kill, "kill");
            });
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onRespawn(PlayerRespawnEvent event) {
        var player = event.getPlayer();
        Sched.entityLater(player, () -> {
            if (!player.isOnline()) return;
            if (dead.remove(player.getUniqueId()))
                vanishFor(player, false);
            var id = moment(Moments.Moment.RESPAWN, player);
            if (id != null) play(player, id, "respawn");
        }, 2L);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        var player = event.getPlayer();
        if (joining.contains(player.getUniqueId()) || dead.contains(player.getUniqueId())) return;

        if (registry.returning(player)) return;
        if (!yaml.getStringList("teleport.causes").contains(event.getCause().name())) return;
        var from = event.getFrom();
        var to = event.getTo();
        double min = yaml.getDouble("teleport.min-distance", 8);
        if (from.getWorld() == to.getWorld() && from.distanceSquared(to) < min * min) return;
        var out = emote("teleport.from", from);
        if (out != null) registry.playCopy(player, from.clone(), out, bends(), null);
        var in = moment(Moments.Moment.TELEPORT, player, to);
        if (in != null) Sched.entityLater(player, () -> {
            if (player.isOnline()) play(player, in, "teleport");
        }, 2L);
    }

    private void hookAfk() {
        if (hook("Essentials", "net.ess3.api.events.AfkStatusChangeEvent", null, "essentials")) return;
        if (hook("CMI", "com.Zrips.CMI.events.CMIAfkEnterEvent", "com.Zrips.CMI.events.CMIAfkLeaveEvent", null)) return;
        afkSource = "builtin";
        plugin.getLogger().info("Emote AFK: built-in detector (" + yaml.getInt("afk.builtin-minutes", 5) + " min).");
    }

    private boolean hook(@NotNull String pluginName, @NotNull String enterClass, @Nullable String leaveClass, @Nullable String mode) {
        var other = Bukkit.getPluginManager().getPlugin(pluginName);
        if (other == null || !other.isEnabled()) return false;
        try {
            var loader = other.getClass().getClassLoader();
            @SuppressWarnings("unchecked")
            var enter = (Class<? extends Event>) Class.forName(enterClass, true, loader);
            EventExecutor onEnter = (listener, event) -> {
                if (!enter.isInstance(event)) return;
                var player = afkPlayer(event);
                if (player == null) return;
                boolean nowAfk = true;
                if ("essentials".equals(mode)) {
                    try {
                        nowAfk = (boolean) event.getClass().getMethod("getValue").invoke(event);
                    } catch (ReflectiveOperationException e) {
                        return;
                    }
                }
                if (nowAfk) afkStart(player);
                else afkEnd(player);
            };
            Bukkit.getPluginManager().registerEvent(enter, this, EventPriority.MONITOR, onEnter, plugin, true);
            if (leaveClass != null) {
                @SuppressWarnings("unchecked")
                var leave = (Class<? extends Event>) Class.forName(leaveClass, true, loader);
                EventExecutor onLeave = (listener, event) -> {
                    if (!leave.isInstance(event)) return;
                    var player = afkPlayer(event);
                    if (player != null) afkEnd(player);
                };
                Bukkit.getPluginManager().registerEvent(leave, this, EventPriority.MONITOR, onLeave, plugin, true);
            }
            afkSource = pluginName;
            plugin.getLogger().info("Emote AFK: using the AFK of " + pluginName + ".");
            return true;
        } catch (Throwable t) {
            plugin.getLogger().log(Level.WARNING, "Could not connect to the AFK of " + pluginName + "; using the built-in detector", t);
            return false;
        }
    }

    private static @Nullable Player afkPlayer(@NotNull Event event) {
        if (event instanceof PlayerEvent playerEvent) return playerEvent.getPlayer();
        try {
            var user = event.getClass().getMethod("getAffected").invoke(event);
            var base = user.getClass().getMethod("getBase").invoke(user);
            return base instanceof Player p ? p : null;
        } catch (Throwable ignored) {
        }
        try {
            var p = event.getClass().getMethod("getPlayer").invoke(event);
            return p instanceof Player player ? player : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private void afkStart(@NotNull Player player) {
        if (!afk.add(player.getUniqueId())) return;
        var id = moment(Moments.Moment.AFK, player);
        if (id != null && !registry.isPlaying(player)) {
            afkEmote.put(player.getUniqueId(), id);
            play(player, id, "afk");
        }
    }

    private void afkEnd(@NotNull Player player) {
        if (!afk.remove(player.getUniqueId())) return;
        var id = afkEmote.remove(player.getUniqueId());
        if (id != null && registry.current(player).map(id::equals).orElse(false)) registry.stop(player);
    }

    private void touch(@NotNull Player player) {
        lastActivity.put(player.getUniqueId(), System.currentTimeMillis());
        if (afkSource.equals("builtin") && afk.contains(player.getUniqueId())) afkEnd(player);
    }

    private void checkAfk(@NotNull Player player) {
        if (!afkSource.equals("builtin") || !player.isOnline()) return;
        long limit = Math.max(1, yaml.getInt("afk.builtin-minutes", 5)) * 60_000L;
        long now = System.currentTimeMillis();
        long last = lastActivity.computeIfAbsent(player.getUniqueId(), k -> now);
        if (now - last >= limit) afkStart(player);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMoveActivity(PlayerMoveEvent event) {
        var from = event.getFrom();
        var to = event.getTo();
        if (from.getYaw() != to.getYaw() || from.getPitch() != to.getPitch() || from.distanceSquared(to) > 0.0001) touch(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onChatActivity(io.papermc.paper.event.player.AsyncChatEvent event) {
        var player = event.getPlayer();
        Sched.entity(player, () -> touch(player));
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onInteractActivity(PlayerInteractEvent event) {
        touch(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onCommandActivity(PlayerCommandPreprocessEvent event) {
        touch(event.getPlayer());
    }
}
