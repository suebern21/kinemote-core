package com.suebern.kinemote.emote;

import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;
import java.util.logging.Level;

/**
 * The moments of a player's life that play an emote by themselves. For each one the admin chooses which emotes can fire: the
 * global ones for everybody, and the unlockable ones only for whoever has them in their collection.
 */
public final class Moments {
    public enum Moment {
        JOIN("join", Material.OAK_DOOR, "Join"),
        QUIT("quit", Material.DARK_OAK_DOOR, "Quit"),
        AFK("afk", Material.CLOCK, "AFK"),
        DEATH("death", Material.SKELETON_SKULL, "Death"),
        RESPAWN("respawn", Material.TOTEM_OF_UNDYING, "Respawn"),
        KILL("kill", Material.IRON_SWORD, "Defeat"),
        TELEPORT("teleport", Material.ENDER_PEARL, "Teleport");

        private final String key;
        private final Material icon;
        private final String title;

        Moment(String key, Material icon, String title) {
            this.key = key;
            this.icon = icon;
            this.title = title;
        }

        public @NotNull String key() {
            return key;
        }

        public @NotNull Material icon() {
            return icon;
        }

        /** English text, translated by the menus. */
        public @NotNull String title() {
            return title;
        }

        static @Nullable Moment of(@Nullable String key) {
            for (var m : values()) if (m.key.equalsIgnoreCase(key)) return m;
            return null;
        }
    }

    /** What the admin allows for one moment. {@code global} needs no ownership; {@code unlockable} needs the emote in the player's collection. */
    public record Config(boolean enabled, boolean random, @NotNull List<String> global, @NotNull List<String> unlockable) {
        public Config {
            global = List.copyOf(global);
            unlockable = List.copyOf(unlockable);
        }

        static final Config OFF = new Config(false, false, List.of(), List.of());

        public @NotNull Config withEnabled(boolean v) { return new Config(v, random, global, unlockable); }
        public @NotNull Config withRandom(boolean v) { return new Config(enabled, v, global, unlockable); }
        public @NotNull Config withGlobal(@NotNull List<String> v) { return new Config(enabled, random, v, unlockable); }
        public @NotNull Config withUnlockable(@NotNull List<String> v) { return new Config(enabled, random, global, v); }
    }

    private final Plugin plugin;
    private final EmoteRegistry registry;
    private final File file;
    private volatile YamlConfiguration yaml = new YamlConfiguration();

    Moments(@NotNull Plugin plugin, @NotNull EmoteRegistry registry) {
        this.plugin = plugin;
        this.registry = registry;
        this.file = new File(new File(plugin.getDataFolder(), "emotes"), "moments.yml");
    }

    public synchronized void reload() {
        file.getParentFile().mkdirs();
        var y = new YamlConfiguration();
        if (file.exists()) {
            try {
                y.load(file);
            } catch (Exception e) {
                plugin.getLogger().log(Level.WARNING, "emotes/moments.yml has an error", e);
            }
            yaml = y;
            return;
        }
        migrate(y);
        yaml = y;
        save();
    }

    /** First run: takes the single emotes that events.yml used to name and turns each into a one-emote moment. */
    private void migrate(@NotNull YamlConfiguration y) {
        y.set("configurable-for-all", false);
        var old = new YamlConfiguration();
        var events = new File(file.getParentFile(), "events.yml");
        if (events.exists()) {
            try {
                old.load(events);
            } catch (Exception ignored) {
            }
        }
        for (var m : Moment.values()) {
            var path = m == Moment.TELEPORT ? "teleport.to" : m.key() + ".emote";
            var id = old.getString(path, "");
            boolean on = id != null && !id.isBlank();
            y.set("moments." + m.key() + ".enabled", on);
            y.set("moments." + m.key() + ".random", false);
            y.set("moments." + m.key() + ".global", on ? List.of(id.trim().toLowerCase(Locale.ROOT)) : List.of());
            y.set("moments." + m.key() + ".unlockable", List.of());
        }
    }

    private synchronized void save() {
        try {
            yaml.save(file);
        } catch (Exception e) {
            plugin.getLogger().log(Level.WARNING, "Could not save emotes/moments.yml", e);
        }
    }

    public boolean configurable() {
        return yaml.getBoolean("configurable-for-all", false);
    }

    public synchronized void setConfigurable(boolean value) {
        yaml.set("configurable-for-all", value);
        save();
        registry.players().refreshCommands();
    }

    public @NotNull Config config(@NotNull Moment m) {
        var s = yaml.getConfigurationSection("moments." + m.key());
        if (s == null) return Config.OFF;
        return new Config(s.getBoolean("enabled", false), s.getBoolean("random", false), s.getStringList("global"), s.getStringList("unlockable"));
    }

    public synchronized void setConfig(@NotNull Moment m, @NotNull Config c) {
        var base = "moments." + m.key();
        yaml.set(base + ".enabled", c.enabled());
        yaml.set(base + ".random", c.random());
        yaml.set(base + ".global", c.global());
        yaml.set(base + ".unlockable", c.unlockable());
        save();
    }

    /** The emotes this player may use for the moment: the global ones, then the unlockable ones they own. Only emotes that exist. */
    public @NotNull List<String> pool(@NotNull Player player, @NotNull Moment m) {
        var cfg = config(m);
        var out = new ArrayList<String>();
        for (var id : cfg.global()) if (registry.emotes().containsKey(id) && !out.contains(id)) out.add(id);
        for (var id : cfg.unlockable()) {
            if (registry.emotes().containsKey(id) && !out.contains(id) && registry.players().hasAccess(player, id)) out.add(id);
        }
        return out;
    }

    /** The emote to play now for this player, or null when the moment is off for them. */
    public @Nullable String pick(@NotNull Player player, @NotNull Moment m) {
        var cfg = config(m);
        if (!cfg.enabled()) return null;
        var pool = pool(player, m);
        if (pool.isEmpty()) return null;
        if (configurable()) {
            var pref = registry.players().store().momentPref(player.getUniqueId(), m.key());
            if (pref != null) {
                if (!pref.enabled()) return null;
                var chosen = pref.emotes().stream().filter(pool::contains).toList();
                if (!chosen.isEmpty()) return pref.random() ? chosen.get(ThreadLocalRandom.current().nextInt(chosen.size())) : chosen.getFirst();
            }
        }
        return cfg.random() ? pool.get(ThreadLocalRandom.current().nextInt(pool.size())) : pool.getFirst();
    }
}
