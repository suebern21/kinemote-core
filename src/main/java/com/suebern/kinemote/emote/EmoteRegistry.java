package com.suebern.kinemote.emote;

import com.suebern.kinemote.lang.Lang;
import com.google.gson.JsonParser;
import com.suebern.kinemote.emote.api.EmoteEndEvent;
import com.suebern.kinemote.emote.api.EmoteEndReason;
import com.suebern.kinemote.emote.api.EmoteOptions;
import com.suebern.kinemote.emote.api.EmoteStartEvent;
import com.suebern.kinemote.render.Audience;
import com.suebern.kinemote.render.BodyHider;
import com.suebern.kinemote.render.DisplayRig;
import com.suebern.kinemote.sched.Sched;
import com.suebern.kinemote.skin.ArmorLook;
import com.suebern.kinemote.skin.BasicNoPackFigures;
import com.suebern.kinemote.skin.FigureSource;
import com.suebern.kinemote.skin.PackFigures;
import com.suebern.kinemote.pack.PackDelivery;
import com.suebern.kinemote.skin.RigSet;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.stream.Stream;

public final class EmoteRegistry implements Listener {
    private static EmoteRegistry instance;

    public static @NotNull EmoteRegistry get() {
        return Objects.requireNonNull(instance, "EmoteRegistry has not been started");
    }

    public static void start(@NotNull Plugin plugin) {
        if (instance != null) return;
        instance = new EmoteRegistry(plugin);
        plugin.getServer().getPluginManager().registerEvents(instance, plugin);
        instance.startRenderer();
        instance.audience = new Audience(plugin);
        instance.audience.start();
        instance.hider = new BodyHider(plugin, instance.audience);
        instance.moments = new Moments(plugin, instance);
        instance.moments.reload();
        instance.menu = new EmoteMenu(plugin, instance);
        instance.menu.start();
        instance.autoEvents = new EmoteAutoEvents(plugin, instance);
        instance.players = new EmotePlayers(plugin, instance);
        instance.players.start();
        if (!Sched.folia()) instance.sweep();
        Sched.global(() -> instance.autoEvents.start());
    }

    private EmoteMenu menu;
    private Moments moments;
    private EmoteAutoEvents autoEvents;
    private EmotePlayers players;
    private @Nullable FigureSource heads;
    private @Nullable PackDelivery delivery;

    private volatile boolean basicNoPack;

    private void startRenderer() {
        var mode = plugin.getConfig().getString("renderer", "pack").trim().toLowerCase(Locale.ROOT);
        if ("basic".equals(mode) || "nopack".equals(mode) || "no-pack".equals(mode)) {
            basicNoPack = true;
            heads = new BasicNoPackFigures(plugin, true);
            return;
        }
        basicNoPack = false;
        delivery = new PackDelivery(plugin);
        delivery.enable();
        var own = org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(new java.io.File(plugin.getDataFolder(), "pack.yml"))
            .getString("own-head", "hide");
        heads = new PackFigures(plugin, !"show".equalsIgnoreCase(own));
    }

    /** Builds the pack again and delivers it again (after changing pack.yml). */
    public synchronized void rebuildPack() {
        if (delivery != null) delivery.disable();
        delivery = new PackDelivery(plugin);
        delivery.enable();
    }

    private @Nullable String notReady() {
        return heads == null ? Lang.tr("Emotes are not ready yet.") : null;
    }
    private BodyHider hider;
    private Audience audience;

    public @NotNull EmotePlayers players() {
        return players;
    }

    private final Map<String, String> registered = new ConcurrentHashMap<>();

    public @Nullable String register(@NotNull String id, @NotNull String json) {
        var key = slug(id);
        try {
            EmoteData.read(key, JsonParser.parseString(json).getAsJsonObject());
        } catch (Exception e) {
            return Lang.tr("The emote {0} could not be read: {1}", id, e.getMessage());
        }
        registered.put(key, json);
        reloadEmotes();
        return null;
    }

    public @Nullable FigureSource heads() {
        return heads;
    }

    public @Nullable PackDelivery delivery() {
        return delivery;
    }

    public @NotNull Moments moments() {
        return moments;
    }

    public @NotNull EmoteMenu menu() {
        return menu;
    }

    public record Entry(@NotNull EmoteData data, @NotNull String folder, boolean hasBends) {
    }

    private static final class Active {
        final UUID uuid;
        final String id;
        final Location start;
        final EmoteSettings.Settings settings;
        final String source;
        final DisplayRig rig;
        final EmoteRun run;

        final boolean follow;

        final boolean look;
        boolean exitGlide;
        /** "Real" hands: the model holds what the player holds, and follows it when the player changes it. */
        boolean realRight, realLeft;
        ItemStack shownRight, shownLeft;
        /** The body's own turn when it follows where the player looks: it catches up with the gaze in a few ticks. */
        float bodyYaw = Float.NaN;
        EmoteRules rules = EmoteRules.BUILT_IN;
        ModelGuard guard;
        Consumer<RigSet> follower;
        Sched.Handle timeout = Sched.Handle.NONE;
        Sched.Handle ticker = Sched.Handle.NONE;
        int age;

        Active(UUID uuid, String id, Location start, EmoteSettings.Settings settings, String source, DisplayRig rig, EmoteRun run,
               boolean follow, boolean look) {
            this.uuid = uuid;
            this.id = id;
            this.start = start;
            this.settings = settings;
            this.source = source;
            this.rig = rig;
            this.run = run;
            this.follow = follow;
            this.look = look;
        }
    }

    private static final class Copy {
        final DisplayRig rig;
        final EmoteRun run;
        final Runnable onEnd;
        boolean done;
        Sched.Handle timeout = Sched.Handle.NONE;
        Sched.Handle ticker = Sched.Handle.NONE;
        int age;

        Copy(DisplayRig rig, EmoteRun run, Runnable onEnd) {
            this.rig = rig;
            this.run = run;
            this.onEnd = onEnd;
        }
    }

    private final Plugin plugin;
    private volatile Map<String, Entry> emotes = Map.of();
    private final Map<UUID, Active> active = new ConcurrentHashMap<>();
    private final Set<Copy> copies = ConcurrentHashMap.newKeySet();
    private volatile List<String> broken = List.of();
    private final EmoteSettings settings;
    private final Categories categories;

    public @NotNull Categories categories() {
        return categories;
    }

    private EmoteRegistry(Plugin plugin) {
        this.plugin = plugin;
        this.settings = new EmoteSettings(plugin);
        this.categories = new Categories(plugin);
        this.settings.categories(categories);
    }

    static float scaleOf(@NotNull Player player) {
        var attr = player.getAttribute(org.bukkit.attribute.Attribute.SCALE);
        return attr != null ? (float) attr.getValue() : 1F;
    }

    public @NotNull EmoteSettings settings() {
        return settings;
    }

    public @NotNull Plugin plugin() {
        return plugin;
    }

    private void sweep() {
        int removed = 0;
        for (var world : plugin.getServer().getWorlds()) {
            for (var display : world.getEntitiesByClass(ItemDisplay.class)) {
                if (display.getScoreboardTags().contains(DisplayRig.TAG)) {
                    display.remove();
                    removed++;
                }
            }
        }
        if (removed > 0) plugin.getLogger().info("Removed " + removed + " leftover emote displays.");
    }

    public synchronized void reload() {
        categories.reload();
        settings.reload();
        if (autoEvents != null) autoEvents.reload();
        reloadEmotes();
        if (players != null) players.refresh();
    }

    private static final Set<String> NOT_EMOTES = Set.of("internal");

    public synchronized void reloadEmotes() {
        var folder = plugin.getDataFolder();
        new File(folder, "emotes").mkdirs();
        var map = new TreeMap<String, Entry>();
        var bad = new ArrayList<String>();
        try (Stream<Path> stream = Files.walk(folder.toPath())) {
            stream.filter(p -> Files.isRegularFile(p) && p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".json"))
                .filter(p -> {
                    var rel = folder.toPath().relativize(p);
                    return rel.getNameCount() < 2 || !NOT_EMOTES.contains(rel.getName(0).toString().toLowerCase(Locale.ROOT));
                })
                .sorted()
                .forEach(p -> {
                    var file = p.getFileName().toString();
                    try {
                        var text = Files.readString(p, StandardCharsets.UTF_8);
                        if (text.startsWith("\uFEFF")) text = text.substring(1);

                        if (!text.contains("\"emote\"")) return;
                        var base = slug(file.substring(0, file.length() - 5));
                        var id = base;
                        for (int n = 2; map.containsKey(id); n++) id = base + "_" + n;
                        var data = EmoteData.read(id, JsonParser.parseString(text).getAsJsonObject());
                        var rel = folder.toPath().relativize(p.getParent()).toString().replace('\\', '/');
                        map.put(id, new Entry(data, rel, hasBends(data)));
                    } catch (Exception e) {
                        bad.add(folder.toPath().relativize(p) + " (" + e.getMessage() + ")");
                    }
                });
        } catch (Exception e) {
            plugin.getLogger().log(Level.WARNING, "Could not read the emotes folder", e);
        }
        registered.forEach((id, json) -> {
            if (map.containsKey(id)) return;
            try {
                var data = EmoteData.read(id, JsonParser.parseString(json).getAsJsonObject());
                map.put(id, new Entry(data, "plugins", hasBends(data)));
            } catch (Exception e) {
                bad.add(id + " (" + e.getMessage() + ")");
            }
        });
        emotes = Collections.unmodifiableMap(map);
        broken = List.copyOf(bad);
        plugin.getLogger().info("Emotes loaded: " + map.size()
            + " (with bends: " + map.values().stream().filter(Entry::hasBends).count() + ")"
            + (bad.isEmpty() ? "" : ", with errors: " + bad.size()));
    }

    private static boolean hasBends(EmoteData data) {
        for (var name : data.parts.keySet()) {
            var p = data.part(name);
            if (p != null && (p.bend.enabled || p.bendDirection.enabled)) return true;
        }
        return false;
    }

    public static String slug(String name) {
        var n = Normalizer.normalize(name, Normalizer.Form.NFKD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
        n = n.replaceAll("[^a-z0-9]+", "_").replaceAll("^_+|_+$", "");
        return n.isEmpty() ? "emote" : n;
    }

    public @NotNull Map<String, Entry> emotes() {
        return emotes;
    }

    public @NotNull List<String> broken() {
        return broken;
    }

    public @Nullable String play(@NotNull Player player, @NotNull String id, boolean bends) {
        return play(player, id, EmoteOptions.builder().bends(bends).build(), "command");
    }

    public @Nullable String play(@NotNull Player player, @NotNull String id, @NotNull EmoteOptions options, @NotNull String source) {
        var entry = emotes.get(id.toLowerCase(Locale.ROOT));
        if (entry == null) return Lang.tr("That emote does not exist: {0}", id);
        var emoteId = entry.data().id;
        var me = player.getUniqueId();
        if (active.containsKey(me)) {
            stop(player, EmoteEndReason.REPLACED);
        }
        var s = merge(options.standalone() ? EmoteSettings.builtIn() : settings.of(emoteId), options);
        boolean bends = !basicNoPack && (options.bends() == null || options.bends());
        var run = new EmoteRun(entry.data(), s.loop(), bends, false);
        if (!run.hasMovement()) return Lang.tr("The emote {0} has no movement.", id);
        var start = new EmoteStartEvent(player, emoteId, source);
        Bukkit.getPluginManager().callEvent(start);
        if (start.isCancelled()) return Lang.tr("Another plugin blocked the emote {0}.", emoteId);
        stop(player, EmoteEndReason.REPLACED);
        var uuid = player.getUniqueId();

        var figures = heads;
        if (figures == null) return notReady();
        var set = figures.acquire(player, s.drawArmor() ? ArmorLook.of(player) : ArmorLook.NONE);
        var right = options.rightHand() != null ? options.rightHand() : s.rightHand().pick();
        var left = options.leftHand() != null ? options.leftHand() : s.leftHand().pick();
        boolean realRight = options.rightHand() == null && s.rightHand().mode() == EmoteSettings.HandMode.NORMAL;
        boolean realLeft = options.leftHand() == null && s.leftHand().mode() == EmoteSettings.HandMode.NORMAL;
        if (realRight) right = held(player, true);
        if (realLeft) left = held(player, false);

        var rules = options.standalone() ? EmoteRules.BUILT_IN : settings.rules(emoteId);
        if (options.control() != null) rules = rules.withControl(options.control());
        var origin = player.getLocation();

        var real = new EmoteRun(entry.data(), s.loop(), bends, set.slim());
        var rig = new DisplayRig(plugin, origin, player.getBodyYaw(), scaleOf(player), set.slim(), uuid);
        rig.dress(set, player);
        rig.hands(right, left);

        rig.ownHeadHidden(!Boolean.FALSE.equals(options.hideOwnHead()) && figures.hideOwnHead());
        var current = new Active(uuid, emoteId, origin, s, source, rig, real, true, true);
        current.rules = rules;
        current.realRight = realRight;
        current.realLeft = realLeft;
        current.shownRight = right;
        current.shownLeft = left;
        current.exitGlide = false;
        current.guard = new ModelGuard(origin.getWorld(), scaleOf(player), current.rules.wall());
        active.put(uuid, current);

        if (!real.sample()) {
            active.remove(uuid, current);
            rig.close();
            return Lang.tr("The emote {0} has no movement.", id);
        }
        look(current, player);
        real.pose().solve();
        rig.apply(real.pose());
        publish(rig, player, s.privateView());
        hider.hide(player);
        // The model rides the player: the client moves it with the player's body in the very same tick.
        rig.ride(player);
        current.follower = update -> {
            if (!rig.closed()) rig.redress(update, null);
        };
        figures.follow(uuid, current.follower);

        current.timeout = Sched.entityLater(player, () -> end(uuid, current, EmoteEndReason.TIMEOUT), s.maxSeconds() * 20L);
        current.ticker = Sched.entityTimer(player, () -> tickActive(current), () -> end(uuid, current, EmoteEndReason.QUIT), 1L, 1L);
        return null;
    }

    private static @NotNull EmoteSettings.Settings merge(@NotNull EmoteSettings.Settings s, @NotNull EmoteOptions o) {
        return new EmoteSettings.Settings(
            o.cancelOnSneak() != null ? o.cancelOnSneak() : s.cancelOnSneak(),
            o.cancelOnMove() != null ? o.cancelOnMove() : s.cancelOnMove(),
            o.cancelOnDamage() != null ? o.cancelOnDamage() : s.cancelOnDamage(),
            o.maxSeconds() != null ? o.maxSeconds() : s.maxSeconds(),
            s.rightHand(), s.leftHand(),
            o.drawHead() != null ? o.drawHead() : s.drawHead(),
            o.drawArmor() != null ? o.drawArmor() : s.drawArmor(),
            s.kind(),
            o.view() != null ? o.view() : s.view(),
            o.camera() != null ? o.camera() : s.camera(),
            o.privateView() != null ? o.privateView() : s.privateView(),
            o.loop() != null ? o.loop() : s.loop()
        );
    }

    private void end(@NotNull UUID uuid, @NotNull Active a, @NotNull EmoteEndReason reason) {
        if (!active.remove(uuid, a)) return;
        a.timeout.cancel();
        a.ticker.cancel();
        audience.unregister(a.rig);
        if (a.follower != null && heads != null) heads.unfollow(uuid, a.follower);
        var player = Bukkit.getPlayer(uuid);
        Runnable cleanup = () -> {
            a.rig.close();
            var p = Bukkit.getPlayer(uuid);
            if (p != null) hider.show(p);
        };

        var finalSpot = reason == EmoteEndReason.FINISHED && player != null && player.isOnline() && !player.isDead() ? finalSpot(a, player) : null;
        cleanup.run();
        if (finalSpot != null) moveToEnd(uuid, finalSpot);
        if (player != null) Bukkit.getPluginManager().callEvent(new EmoteEndEvent(player, a.id, reason));
    }

    /** Where the player may end if the emote asks to finish where its body ended; null when any of the three checks fails. */
    private @Nullable Location finalSpot(@NotNull Active a, @NotNull Player player) {
        if (!a.rules.teleportToEnd() || a.guard == null || a.guard.hitWall()) return null;
        var base = a.follow ? player.getLocation() : a.start;
        var spot = base.clone().add(a.guard.allowedX(), 0, a.guard.allowedZ());
        spot.setYaw(player.getLocation().getYaw());
        spot.setPitch(player.getLocation().getPitch());
        if (spot.distanceSquared(base) < 1.0) return null;
        if (!ModelGuard.safeToStand(spot, scaleOf(player))) return null;
        var event = new com.suebern.kinemote.emote.api.EmoteFinalTeleportEvent(player, a.id, base, spot);
        Bukkit.getPluginManager().callEvent(event);
        return event.isCancelled() ? null : spot;
    }

    /** The teleport goes through the normal channel, so protection plugins and anticheats can refuse it; then the player simply stays at the start. */
    private void moveToEnd(@NotNull UUID uuid, @NotNull Location spot) {
        var p = Bukkit.getPlayer(uuid);
        if (p == null || !p.isOnline() || p.isDead()) return;
        Sched.entity(p, () -> p.teleportAsync(spot, PlayerTeleportEvent.TeleportCause.PLUGIN));
    }

    private void tickActive(@NotNull Active a) {
        try {
            var player = Bukkit.getPlayer(a.uuid);
            if (player == null || !player.isOnline()) {
                end(a.uuid, a, EmoteEndReason.QUIT);
                return;
            }
            if (!a.rig.valid()) {
                end(a.uuid, a, EmoteEndReason.STOPPED);
                return;
            }
            var broken = brokenRule(a, player);
            if (broken != null) {
                player.sendMessage(net.kyori.adventure.text.Component.text(broken, EmoteMenu.OFF));
                end(a.uuid, a, EmoteEndReason.STOPPED);
                return;
            }
            if (a.follow) a.rig.keepRiding(player, a.age);
            if (a.follow) a.rig.move(a.guard == null ? player.getLocation() : player.getLocation().add(a.guard.shiftX(), 0, a.guard.shiftZ()), bodyYaw(a, player));
            if (a.age++ % 10 == 0) a.rig.ownerVanished(vanished(player));
            if ((a.realRight || a.realLeft) && a.age % 2 == 0) {
                var right = a.realRight ? held(player, true) : a.shownRight;
                var left = a.realLeft ? held(player, false) : a.shownLeft;
                if (!sameItem(right, a.shownRight) || !sameItem(left, a.shownLeft)) {
                    a.shownRight = right;
                    a.shownLeft = left;
                    a.rig.hands(right, left);
                }
            }
            if (!a.run.sample()) {
                end(a.uuid, a, EmoteEndReason.FINISHED);
                return;
            }
            look(a, player);
            a.run.pose().solve();
            a.rig.apply(a.run.pose());
            guard(a, player);
        } catch (RuntimeException e) {
            plugin.getLogger().log(Level.WARNING, "Failed to draw the emote of " + a.uuid, e);
            end(a.uuid, a, EmoteEndReason.STOPPED);
        }
    }

    /** What the player holds in the hand the model's right or left hand stands for (main hand setting respected); a copy, never the real stack. */
    private static @NotNull ItemStack held(@NotNull Player player, boolean right) {
        boolean main = right == (player.getMainHand() == org.bukkit.inventory.MainHand.RIGHT);
        var item = main ? player.getInventory().getItemInMainHand() : player.getInventory().getItemInOffHand();
        return item.getType().isAir() ? new ItemStack(org.bukkit.Material.AIR) : item.clone();
    }

    private static boolean sameItem(@Nullable ItemStack a, @Nullable ItemStack b) {
        return a == null || b == null ? a == b : a.isSimilar(b);
    }

    /** The access rules that block starting an emote (air, water, riding) also end one that is running. */
    private @Nullable String brokenRule(@NotNull Active a, @NotNull Player player) {
        var r = a.rules;
        if (r == null) return null;
        if (r.blockWater() && (player.isInWater() || player.isSwimming())) return Lang.tr("The emote stopped: you went into the water.");
        if (r.blockAir() && player.getFallDistance() > 2.5F) return Lang.tr("The emote stopped: you are falling.");
        if (r.blockMounted() && player.isInsideVehicle() && !(player.getVehicle() instanceof org.bukkit.entity.Display)) {
            return Lang.tr("The emote stopped: you got on a mount.");
        }
        return null;
    }

    private void guard(@NotNull Active a, @NotNull Player player) {
        if (a.guard == null) return;
        var base = a.follow ? player.getLocation() : a.start;
        var step = a.guard.tick(a.rig, base);
        if (step.cancel()) {
            player.sendMessage(net.kyori.adventure.text.Component.text(Lang.tr("The emote stopped: something is in the way."), EmoteMenu.OFF));
            end(a.uuid, a, EmoteEndReason.STOPPED);
            return;
        }
        if (step.changed()) {
            a.rig.move(base.clone().add(a.guard.shiftX(), 0, a.guard.shiftZ()), a.follow ? bodyYaw(a, player) : a.rig.yaw());
            a.rig.apply(a.run.pose());
        }
    }

    private static boolean vanished(@NotNull Player player) {
        return player.hasMetadata("vanished") && player.getMetadata("vanished").stream().anyMatch(v -> v.asBoolean());
    }

    /**
     * The server's own body turn of a player only moves after the head has turned some 50 degrees, so a figure using it lagged
     * behind the gaze. When the emote follows the look, the body turns toward the gaze every tick (the head covers the rest at
     * once), never staying more than {@link #BODY_LAG} degrees behind.
     */
    private static final float BODY_CATCH_UP = 0.35F, BODY_LAG = 45F;

    private static float bodyYaw(@NotNull Active a, @NotNull Player player) {
        if (!a.look) return player.getBodyYaw();
        float gaze = player.getLocation().getYaw();
        if (Float.isNaN(a.bodyYaw)) a.bodyYaw = a.rig.yaw();
        float diff = wrap(gaze - a.bodyYaw);
        if (Math.abs(diff) > BODY_LAG) a.bodyYaw += diff - Math.copySign(BODY_LAG, diff);
        else a.bodyYaw += diff * BODY_CATCH_UP;
        if (Math.abs(wrap(gaze - a.bodyYaw)) < 0.5F) a.bodyYaw = gaze;
        a.bodyYaw = wrap(a.bodyYaw);
        return a.bodyYaw;
    }

    private void look(@NotNull Active a, @NotNull Player player) {
        if (!a.look) return;
        float bodyYaw = a.rig.yaw();
        float rel = wrap(player.getLocation().getYaw() - bodyYaw);
        rel = Math.max(-75F, Math.min(75F, rel));
        a.run.pose().addRotation(com.suebern.kinemote.rig.Rig.HEAD, player.getLocation().getPitch(), -rel, 0F);
    }

    private static float wrap(float degrees) {
        float d = degrees % 360F;
        if (d >= 180F) d -= 360F;
        if (d < -180F) d += 360F;
        return d;
    }

    private void publish(@NotNull DisplayRig rig, @Nullable Player owner, boolean onlyOwner) {
        rig.privateOnly(onlyOwner);
        if (owner != null) {
            rig.ownerVanished(vanished(owner));
            if (owner.isOnline() && owner.getWorld().getUID().equals(rig.where().world())) rig.show(owner);
        }
        audience.register(rig);
    }

    public @Nullable String playCopy(@NotNull Player player, @NotNull Location location, @NotNull String id, boolean bends, @Nullable Runnable onEnd) {
        return playCopy(player, location, id, EmoteOptions.builder().bends(bends).build(), onEnd);
    }

    public @Nullable String playCopy(@NotNull Player player, @NotNull Location location, @NotNull String id, @NotNull EmoteOptions options, @Nullable Runnable onEnd) {
        var entry = emotes.get(id.toLowerCase(Locale.ROOT));
        if (entry == null) return Lang.tr("That emote does not exist: {0}", id);
        var world = location.getWorld();
        if (world == null) return Lang.tr("The place has no world.");
        var base = options.standalone() ? EmoteSettings.builtIn() : settings.of(entry.data().id);
        var loop = options.loop() != null ? options.loop() : EmoteSettings.Loop.ONCE;
        var source = heads;
        if (source == null) return notReady();
        var set = source.acquire(player, (options.drawArmor() != null ? options.drawArmor() : base.drawArmor()) ? ArmorLook.of(player) : ArmorLook.NONE);
        var run = new EmoteRun(entry.data(), loop, options.bends() == null || options.bends(), set.slim());
        if (!run.hasMovement()) return Lang.tr("The emote {0} has no movement.", id);
        float scale = scaleOf(player);
        int limit = Math.clamp(options.maxSeconds() != null ? options.maxSeconds() : base.maxSeconds(), 1, EmoteSettings.MAX_SECONDS);
        var where = location.clone();
        Sched.regionNow(where, () -> spawnCopy(where, scale, set, run, limit, onEnd));
        return null;
    }

    private void spawnCopy(@NotNull Location where, float scale, @NotNull RigSet set,
                           @NotNull EmoteRun run, int limit, @Nullable Runnable onEnd) {
        var rig = new DisplayRig(plugin, where, where.getYaw(), scale, set.slim(), null);
        rig.redress(set, null);
        var copy = new Copy(rig, run, onEnd);
        copies.add(copy);
        if (!run.sample()) {
            finish(copy);
            return;
        }
        run.pose().solve();
        rig.apply(run.pose());
        publish(rig, null, false);
        copy.timeout = Sched.regionLater(where, () -> finish(copy), limit * 20L);
        copy.ticker = Sched.regionTimer(where, () -> tickCopy(copy), 1L, 1L);
    }

    private void tickCopy(@NotNull Copy c) {
        if (c.done) return;
        try {
            if (!c.rig.valid() || !c.run.sample()) {
                finish(c);
                return;
            }
            c.run.pose().solve();
            c.rig.apply(c.run.pose());
        } catch (RuntimeException e) {
            plugin.getLogger().log(Level.WARNING, "Failed to draw an emote copy", e);
            finish(c);
        }
    }

    private void finish(@NotNull Copy c) {
        if (c.done) return;
        c.done = true;
        c.timeout.cancel();
        c.ticker.cancel();
        audience.unregister(c.rig);
        copies.remove(c);
        c.rig.close();
        if (c.onEnd != null) c.onEnd.run();
    }

    public boolean stop(@NotNull Player player) {
        return stop(player, EmoteEndReason.STOPPED);
    }

    public boolean stop(@NotNull Player player, @NotNull EmoteEndReason reason) {
        var a = active.get(player.getUniqueId());
        if (a == null) return false;
        end(player.getUniqueId(), a, reason);
        return true;
    }

    public boolean returning(@NotNull Player player) {
        return false;
    }

    public boolean isPlaying(@NotNull Player player) {
        return active.containsKey(player.getUniqueId());
    }

    public @NotNull Optional<String> current(@NotNull Player player) {
        var a = active.get(player.getUniqueId());
        return a == null ? Optional.empty() : Optional.of(a.id);
    }

    public static void shutdown() {
        if (instance == null) return;
        instance.stopAll();
        if (instance.heads != null) instance.heads.shutdown();
        if (instance.delivery != null) instance.delivery.close();
        instance.hider.stop();
        instance.audience.stop();
        if (instance.players != null) instance.players.stopStore();
        instance = null;
    }

    public void stopAll() {
        if (Sched.folia() && !plugin.isEnabled()) {
            active.values().forEach(a -> {
                a.ticker.cancel();
                a.timeout.cancel();
            });
            copies.forEach(c -> {
                c.ticker.cancel();
                c.timeout.cancel();
            });
            active.clear();
            copies.clear();
            return;
        }
        for (var e : new ArrayList<>(active.entrySet())) end(e.getKey(), e.getValue(), EmoteEndReason.RELOAD);
        for (var c : new ArrayList<>(copies)) finish(c);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        var a = active.get(event.getPlayer().getUniqueId());
        if (a == null || !a.settings.cancelOnMove()) return;
        var to = event.getTo();
        var start = a.start;
        if (to.getWorld() != start.getWorld()) {
            stop(event.getPlayer(), EmoteEndReason.TELEPORT);
            return;
        }
        double dx = to.getX() - start.getX(), dz = to.getZ() - start.getZ(), dy = to.getY() - start.getY();
        if (dx * dx + dz * dz > 0.15 * 0.15 || dy > 0.3 || dy < -0.6) stop(event.getPlayer(), EmoteEndReason.MOVE);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSneak(PlayerToggleSneakEvent event) {
        if (!event.isSneaking()) return;
        var player = event.getPlayer();
        var a = active.get(player.getUniqueId());
        if (a == null || !a.settings.cancelOnSneak()) return;
        stop(player, EmoteEndReason.SNEAK);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        var a = active.get(player.getUniqueId());
        if (a != null && a.settings.cancelOnDamage()) stop(player, EmoteEndReason.DAMAGE);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        stop(event.getPlayer(), EmoteEndReason.TELEPORT);
    }

    @EventHandler
    public void onWorld(PlayerChangedWorldEvent event) {
        stop(event.getPlayer(), EmoteEndReason.TELEPORT);
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        stop(event.getEntity(), EmoteEndReason.DEATH);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onQuit(PlayerQuitEvent event) {
        stop(event.getPlayer(), EmoteEndReason.QUIT);
    }
}
