package com.suebern.kinemote.emote;

import com.suebern.kinemote.storage.Database;
import com.suebern.kinemote.storage.StorageConfig;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;

public final class EmoteStore implements Listener {
    public record Pref(@Nullable EmoteSettings.View view, @Nullable EmoteSettings.Loop loop, @Nullable Boolean cancelOnMove) {
        public static final Pref NONE = new Pref(null, null, null);

        public boolean empty() {
            return view == null && loop == null && cancelOnMove == null;
        }
    }

    /** What a player chose for one moment: on or off, one fixed emote or several to draw from, and which. */
    public record MomentPref(boolean enabled, boolean random, @NotNull List<String> emotes) {
        public MomentPref {
            emotes = List.copyOf(emotes);
        }
    }

    public static final int WHEEL = 8;

    private static final class Data {
        final Set<String> owned = ConcurrentHashMap.newKeySet();
        final Set<String> categories = ConcurrentHashMap.newKeySet();
        final Map<String, Pref> prefs = new ConcurrentHashMap<>();
        final String[] wheel = new String[WHEEL];
        final Map<String, MomentPref> moments = new ConcurrentHashMap<>();
        volatile double zoom;
    }

    private final Plugin plugin;
    private final Map<UUID, Data> cache = new ConcurrentHashMap<>();
    private final ExecutorService io = Executors.newSingleThreadExecutor(r -> {
        var thread = new Thread(r, "Kinemote-Database");
        thread.setDaemon(true);
        return thread;
    });
    private volatile Database database;

    EmoteStore(@NotNull Plugin plugin) {
        this.plugin = plugin;
    }

    public boolean available() {
        return database != null;
    }

    void start() {
        Bukkit.getPluginManager().registerEvents(this, plugin);
        io.execute(() -> {
            try {
                var config = StorageConfig.load(plugin.getDataFolder().toPath());
                if (config.type().remote() && config.password().isEmpty()) {
                    plugin.getLogger().warning(StorageConfig.FILE_NAME + " has no password for " + config.type().name().toLowerCase(Locale.ROOT)
                        + ": redeemable emotes and preferences are disabled.");
                    return;
                }
                database = Database.open(config, plugin.getDataFolder().toPath());
                plugin.getLogger().info("Database ready (" + config.type().name().toLowerCase(Locale.ROOT) + ").");
                for (var player : Bukkit.getOnlinePlayers()) load(player.getUniqueId());
            } catch (Throwable e) {
                plugin.getLogger().log(Level.WARNING, "Could not open the database: redeemable emotes and preferences are disabled.", e);
            }
        });
    }

    void stop() {
        io.shutdown();
        try {
            io.awaitTermination(5, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        var open = database;
        database = null;
        if (open != null) open.close();
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onLogin(AsyncPlayerPreLoginEvent event) {
        if (event.getLoginResult() == AsyncPlayerPreLoginEvent.Result.ALLOWED && database != null) load(event.getUniqueId());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        cache.remove(event.getPlayer().getUniqueId());
    }

    private void load(@NotNull UUID uuid) {
        var db = database;
        if (db == null) return;
        var data = new Data();
        var id = uuid.toString();
        try (var c = db.connection()) {
            try (var s = c.prepareStatement("SELECT emote FROM player_emotes WHERE uuid = ?")) {
                s.setString(1, id);
                try (var r = s.executeQuery()) {
                    while (r.next()) data.owned.add(r.getString(1));
                }
            }
            try (var s = c.prepareStatement("SELECT category FROM player_categories WHERE uuid = ?")) {
                s.setString(1, id);
                try (var r = s.executeQuery()) {
                    while (r.next()) data.categories.add(r.getString(1));
                }
            }
            try (var s = c.prepareStatement("SELECT emote, view_mode, loop_mode, cancel_on_move FROM emote_preferences WHERE uuid = ?")) {
                s.setString(1, id);
                try (var r = s.executeQuery()) {
                    while (r.next()) {
                        var view = r.getString(2);
                        var loop = r.getString(3);
                        int cut = r.getInt(4);
                        var move = r.wasNull() ? null : cut != 0;
                        data.prefs.put(r.getString(1), new Pref(view == null ? null : EmoteSettings.View.of(view),
                            loop == null ? null : EmoteSettings.Loop.of(loop), move));
                    }
                }
            }
            try (var s = c.prepareStatement("SELECT zoom FROM camera_preferences WHERE uuid = ?")) {
                s.setString(1, id);
                try (var r = s.executeQuery()) {
                    if (r.next()) data.zoom = r.getDouble(1);
                }
            }
            try (var s = c.prepareStatement("SELECT slot, emote FROM emote_wheel WHERE uuid = ?")) {
                s.setString(1, id);
                try (var r = s.executeQuery()) {
                    while (r.next()) {
                        int slot = r.getInt(1);
                        if (slot >= 0 && slot < WHEEL) data.wheel[slot] = r.getString(2);
                    }
                }
            }
            try (var s = c.prepareStatement("SELECT moment, enabled, random_mode, emotes FROM player_moments WHERE uuid = ?")) {
                s.setString(1, id);
                try (var r = s.executeQuery()) {
                    while (r.next()) {
                        var text = r.getString(4);
                        var list = text == null || text.isBlank() ? List.<String>of() : List.of(text.split(","));
                        data.moments.put(r.getString(1), new MomentPref(r.getInt(2) != 0, r.getInt(3) != 0, list));
                    }
                }
            }
            cache.put(uuid, data);
        } catch (Exception e) {
            plugin.getLogger().log(Level.WARNING, "Could not read the emotes of " + uuid, e);
        }
    }

    private @Nullable Data data(@NotNull UUID uuid) {
        return cache.get(uuid);
    }

    public boolean owns(@NotNull Player player, @NotNull String emote) {
        var d = data(player.getUniqueId());
        return d != null && d.owned.contains(emote);
    }

    public boolean ownsCategory(@NotNull Player player, @NotNull String category) {
        var d = data(player.getUniqueId());
        return d != null && d.categories.contains(category);
    }

    public @NotNull Set<String> ownedCategories(@NotNull UUID uuid) {
        var d = data(uuid);
        return d == null ? Set.of() : Set.copyOf(d.categories);
    }

    public @NotNull Set<String> owned(@NotNull UUID uuid) {
        var d = data(uuid);
        return d == null ? Set.of() : Set.copyOf(d.owned);
    }

    public @NotNull Pref pref(@NotNull UUID uuid, @NotNull String emote) {
        var d = data(uuid);
        return d == null ? Pref.NONE : d.prefs.getOrDefault(emote, Pref.NONE);
    }

    public @Nullable String wheel(@NotNull UUID uuid, int slot) {
        var d = data(uuid);
        return d == null || slot < 0 || slot >= WHEEL ? null : d.wheel[slot];
    }

    public boolean loaded(@NotNull UUID uuid) {
        return cache.containsKey(uuid);
    }

    public @NotNull CompletableFuture<Boolean> grant(@NotNull UUID uuid, @NotNull String emote, @NotNull String origin) {
        var result = new CompletableFuture<Boolean>();
        var db = database;
        if (db == null) {
            result.completeExceptionally(new IllegalStateException("no database"));
            return result;
        }
        io.execute(() -> {
            try (var c = db.connection(); var s = c.prepareStatement(
                db.insertIgnore() + " INTO player_emotes (uuid, emote, source, acquired_at) VALUES (?, ?, ?, ?)")) {
                s.setString(1, uuid.toString());
                s.setString(2, emote);
                s.setString(3, origin.length() > 32 ? origin.substring(0, 32) : origin);
                s.setLong(4, System.currentTimeMillis());
                boolean added = s.executeUpdate() > 0;
                var d = data(uuid);
                if (d != null) d.owned.add(emote);
                result.complete(added);
            } catch (Exception e) {
                plugin.getLogger().log(Level.WARNING, "Could not save the emote " + emote + " of " + uuid, e);
                result.completeExceptionally(e);
            }
        });
        return result;
    }

    public @NotNull CompletableFuture<Boolean> grantCategory(@NotNull UUID uuid, @NotNull String category, @NotNull String origin) {
        return change(uuid, true, "player_categories", "category", category, origin);
    }

    public @NotNull CompletableFuture<Boolean> revokeCategory(@NotNull UUID uuid, @NotNull String category) {
        return change(uuid, false, "player_categories", "category", category, "");
    }

    private @NotNull CompletableFuture<Boolean> change(@NotNull UUID uuid, boolean add, @NotNull String table, @NotNull String column,
                                                      @NotNull String value, @NotNull String origin) {
        var result = new CompletableFuture<Boolean>();
        var db = database;
        if (db == null) {
            result.completeExceptionally(new IllegalStateException("no database"));
            return result;
        }
        io.execute(() -> {
            var sql = add ? db.insertIgnore() + " INTO " + table + " (uuid, " + column + ", source, acquired_at) VALUES (?, ?, ?, ?)"
                : "DELETE FROM " + table + " WHERE uuid = ? AND " + column + " = ?";
            try (var c = db.connection(); var s = c.prepareStatement(sql)) {
                s.setString(1, uuid.toString());
                s.setString(2, value);
                if (add) {
                    s.setString(3, origin.length() > 32 ? origin.substring(0, 32) : origin);
                    s.setLong(4, System.currentTimeMillis());
                }
                boolean changed = s.executeUpdate() > 0;
                var d = data(uuid);
                if (d != null) {
                    var set = table.equals("player_categories") ? d.categories : d.owned;
                    if (add) set.add(value);
                    else set.remove(value);
                }
                result.complete(changed);
            } catch (Exception e) {
                plugin.getLogger().log(Level.WARNING, "Could not save " + column + " " + value + " of " + uuid, e);
                result.completeExceptionally(e);
            }
        });
        return result;
    }

    public @NotNull CompletableFuture<Boolean> revoke(@NotNull UUID uuid, @NotNull String emote) {
        var result = new CompletableFuture<Boolean>();
        var db = database;
        if (db == null) {
            result.completeExceptionally(new IllegalStateException("no database"));
            return result;
        }
        io.execute(() -> {
            try (var c = db.connection(); var s = c.prepareStatement("DELETE FROM player_emotes WHERE uuid = ? AND emote = ?")) {
                s.setString(1, uuid.toString());
                s.setString(2, emote);
                boolean removed = s.executeUpdate() > 0;
                var d = data(uuid);
                if (d != null) d.owned.remove(emote);
                result.complete(removed);
            } catch (Exception e) {
                plugin.getLogger().log(Level.WARNING, "Could not remove the emote " + emote + " of " + uuid, e);
                result.completeExceptionally(e);
            }
        });
        return result;
    }

    public void setPref(@NotNull UUID uuid, @NotNull String emote, @NotNull Pref pref) {
        var d = data(uuid);
        var db = database;
        if (d == null || db == null) return;
        if (pref.empty()) d.prefs.remove(emote);
        else d.prefs.put(emote, pref);
        io.execute(() -> {
            try (var c = db.connection()) {
                if (pref.empty()) {
                    try (var s = c.prepareStatement("DELETE FROM emote_preferences WHERE uuid = ? AND emote = ?")) {
                        s.setString(1, uuid.toString());
                        s.setString(2, emote);
                        s.executeUpdate();
                    }
                } else {
                    try (var s = c.prepareStatement("REPLACE INTO emote_preferences (uuid, emote, view_mode, loop_mode, cancel_on_move) VALUES (?, ?, ?, ?, ?)")) {
                        s.setString(1, uuid.toString());
                        s.setString(2, emote);
                        s.setString(3, pref.view() == null ? null : pref.view().key());
                        s.setString(4, pref.loop() == null ? null : pref.loop().key());
                        if (pref.cancelOnMove() == null) s.setNull(5, java.sql.Types.TINYINT);
                        else s.setInt(5, pref.cancelOnMove() ? 1 : 0);
                        s.executeUpdate();
                    }
                }
            } catch (Exception e) {
                plugin.getLogger().log(Level.WARNING, "Could not save the preferences of " + uuid, e);
            }
        });
    }

    public double zoom(@NotNull UUID uuid) {
        var d = data(uuid);
        return d == null ? 0 : d.zoom;
    }

    public void setZoom(@NotNull UUID uuid, double zoom) {
        var d = data(uuid);
        var db = database;
        if (d == null || db == null || !(zoom > 0)) return;
        d.zoom = zoom;
        io.execute(() -> {
            try (var c = db.connection(); var s = c.prepareStatement("REPLACE INTO camera_preferences (uuid, zoom) VALUES (?, ?)")) {
                s.setString(1, uuid.toString());
                s.setDouble(2, zoom);
                s.executeUpdate();
            } catch (Exception e) {
                plugin.getLogger().log(Level.WARNING, "Could not save the camera of " + uuid, e);
            }
        });
    }

    public void setWheel(@NotNull UUID uuid, int slot, @Nullable String emote) {
        var d = data(uuid);
        var db = database;
        if (d == null || db == null || slot < 0 || slot >= WHEEL) return;
        d.wheel[slot] = emote;
        io.execute(() -> {
            try (var c = db.connection()) {
                if (emote == null) {
                    try (var s = c.prepareStatement("DELETE FROM emote_wheel WHERE uuid = ? AND slot = ?")) {
                        s.setString(1, uuid.toString());
                        s.setInt(2, slot);
                        s.executeUpdate();
                    }
                } else {
                    try (var s = c.prepareStatement("REPLACE INTO emote_wheel (uuid, slot, emote) VALUES (?, ?, ?)")) {
                        s.setString(1, uuid.toString());
                        s.setInt(2, slot);
                        s.setString(3, emote);
                        s.executeUpdate();
                    }
                }
            } catch (Exception e) {
                plugin.getLogger().log(Level.WARNING, "Could not save the wheel of " + uuid, e);
            }
        });
    }

    public @Nullable MomentPref momentPref(@NotNull UUID uuid, @NotNull String moment) {
        var d = data(uuid);
        return d == null ? null : d.moments.get(moment);
    }

    public void setMomentPref(@NotNull UUID uuid, @NotNull String moment, @NotNull MomentPref pref) {
        var d = data(uuid);
        var db = database;
        if (d == null || db == null) return;
        d.moments.put(moment, pref);
        io.execute(() -> {
            try (var c = db.connection(); var s = c.prepareStatement("REPLACE INTO player_moments (uuid, moment, enabled, random_mode, emotes) VALUES (?, ?, ?, ?, ?)")) {
                s.setString(1, uuid.toString());
                s.setString(2, moment);
                s.setInt(3, pref.enabled() ? 1 : 0);
                s.setInt(4, pref.random() ? 1 : 0);
                s.setString(5, String.join(",", pref.emotes()));
                s.executeUpdate();
            } catch (Exception e) {
                plugin.getLogger().log(Level.WARNING, "Could not save the moments of " + uuid, e);
            }
        });
    }
}
