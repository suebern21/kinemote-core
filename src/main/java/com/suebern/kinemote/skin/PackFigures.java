package com.suebern.kinemote.skin;

import com.suebern.kinemote.pack.PackSkins;
import com.suebern.kinemote.rig.Rig;
import com.suebern.kinemote.sched.Sched;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/**
 * The figure of resource-pack mode. The player's own skin is read once and turned into one item per piece (each carries its pixel
 * colours), in a fraction of a second and without uploading anything. It is painted when the player joins, so it is normally ready
 * before the first emote; until it is, nothing is drawn (this mode never falls back to the heads mode's blocks).
 */
public final class PackFigures implements FigureSource, org.bukkit.event.Listener {
    private static final int CACHE_LIMIT = 400;

    private final Plugin plugin;
    private final boolean hideOwnHead;
    private final ArmorAssets armor;
    private final ExecutorService workers;
    private final Map<String, RigSet> figures = new ConcurrentHashMap<>();
    private final Map<String, BufferedImage> sheets = new ConcurrentHashMap<>();
    private final Map<String, Boolean> building = new ConcurrentHashMap<>();
    private final Map<UUID, Consumer<RigSet>> followers = new ConcurrentHashMap<>();
    private volatile boolean closed;

    public PackFigures(@NotNull Plugin plugin, boolean hideOwnHead) {
        this.plugin = plugin;
        this.hideOwnHead = hideOwnHead;
        this.armor = new ArmorAssets(plugin);
        this.workers = Executors.newFixedThreadPool(2, runnable -> {
            var thread = new Thread(runnable, "Kinemote-Figures");
            thread.setDaemon(true);
            return thread;
        });
        Sched.async(armor::prepare);
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        plugin.getLogger().info("Emote drawing mode: resource pack");
    }

    @Override
    public @NotNull RigSet acquire(@NotNull Player player) {
        return acquire(player, ArmorLook.NONE);
    }

    @Override
    public @NotNull RigSet acquire(@NotNull Player player, @NotNull ArmorLook look) {
        var texture = SkinSheet.textureValue(player);
        if (texture == null || closed) return RigSet.waiting(false);
        var skin = SkinSheet.skinKey(texture);
        if (skin == null) return RigSet.waiting(SkinSheet.isSlim(texture));
        var key = look.isEmpty() ? skin : skin + '#' + look.key();
        var known = figures.get(key);
        if (known != null) return known;
        var uuid = player.getUniqueId();
        if (building.putIfAbsent(key, Boolean.TRUE) == null) workers.submit(() -> build(uuid, texture, skin, key, look));
        return RigSet.waiting(SkinSheet.isSlim(texture));
    }

    private void build(@NotNull UUID uuid, @NotNull String texture, @NotNull String skin, @NotNull String key, @NotNull ArmorLook look) {
        try {
            if (closed) return;
            var image = sheets.get(skin);
            boolean slim = SkinSheet.isSlim(texture);
            if (image == null) {
                var sheet = SkinSheet.download(texture);
                image = sheet.image();
                slim = sheet.slim();
                sheets.put(skin, image);
            }
            var worn = look.isEmpty() ? Map.<org.bukkit.inventory.EquipmentSlot, BufferedImage>of() : armor.sheets(look);
            var painted = ArmorBake.onto(image, worn, slim);
            var names = new ArrayList<String>();
            for (var piece : Rig.pieces(slim)) names.add(piece.name());
            var set = new RigSet(Map.of(), slim, Map.of(), Map.copyOf(PackSkins.pieces(painted, slim, names)));
            if (figures.size() > CACHE_LIMIT) figures.clear();
            if (sheets.size() > CACHE_LIMIT) sheets.clear();
            figures.put(key, set);
            var follower = followers.get(uuid);
            if (follower != null && !closed) Sched.global(() -> follower.accept(set));
        } catch (Exception e) {
            if (e instanceof InterruptedException) Thread.currentThread().interrupt();
            plugin.getLogger().warning("Resource pack figure: " + e);
        } finally {
            building.remove(key);
        }
    }

    @Override
    public void follow(@NotNull UUID uuid, @NotNull Consumer<RigSet> follower) {
        followers.put(uuid, follower);
    }

    @Override
    public void unfollow(@NotNull UUID uuid, @NotNull Consumer<RigSet> follower) {
        followers.remove(uuid, follower);
    }

    @Override
    public boolean hideOwnHead() {
        return hideOwnHead;
    }

    @Override
    public @NotNull List<String> status() {
        return List.of("Drawing mode: resource pack", "Figures ready: " + figures.size() + " · being prepared: " + building.size());
    }

    /** Paints the figure of a joining player in the background, so the first emote already has it. */
    @org.bukkit.event.EventHandler(priority = org.bukkit.event.EventPriority.MONITOR)
    public void onJoin(@NotNull org.bukkit.event.player.PlayerJoinEvent event) {
        var player = event.getPlayer();
        Sched.entityLater(player, () -> {
            if (player.isOnline() && !closed) acquire(player);
        }, 20L);
    }

    @Override
    public void shutdown() {
        org.bukkit.event.HandlerList.unregisterAll(this);
        closed = true;
        workers.shutdownNow();
        figures.clear();
        sheets.clear();
        followers.clear();
    }
}
