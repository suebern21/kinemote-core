package com.suebern.kinemote.emote;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.File;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.logging.Level;

/**
 * The categories and packs of {@code categories.yml}. An emote may belong to many of them. The file is the single source of
 * truth: every change is written straight away, and {@link #reload()} reads it again.
 */
public final class Categories {
    private final Plugin plugin;
    private final File file;
    private final Map<String, Category> map = new LinkedHashMap<>();
    private YamlConfiguration yaml = new YamlConfiguration();

    Categories(@NotNull Plugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "categories.yml");
    }

    synchronized void reload() {
        map.clear();
        var y = new YamlConfiguration();
        if (file.exists()) {
            try {
                y.load(file);
            } catch (Exception e) {
                plugin.getLogger().log(Level.WARNING, "categories.yml has an error; no categories were loaded", e);
            }
        }
        yaml = y;
        var root = y.getConfigurationSection("categories");
        if (root != null) {
            for (var id : root.getKeys(false)) {
                var s = root.getConfigurationSection(id);
                if (s == null) continue;
                var c = new Category(id, s.getString("name", id));
                c.icon = s.getString("icon", c.icon);
                c.order = s.getInt("order", 0);
                c.permission = blank(s.getString("permission"));
                c.command = blank(s.getString("command"));
                c.showLocked = s.getBoolean("show-locked-emotes", false);
                c.visible = s.getBoolean("visible-in-main-menu", true);
                c.rulesEnabled = s.getBoolean("rules-enabled", false);
                c.autoApply = s.getBoolean("auto-apply-on-add", true);
                c.members.addAll(s.getStringList("members"));
                c.redeem = RedeemLook.read(s.getConfigurationSection("redeem-item"));
                c.mystery = RedeemLook.read(s.getConfigurationSection("mystery-item"));
                map.put(id, c);
            }
        }
        if (!file.exists()) save();
    }

    synchronized void save() {
        var root = yaml.getConfigurationSection("categories");
        if (root == null) root = yaml.createSection("categories");
        for (var key : new ArrayList<>(root.getKeys(false))) if (!map.containsKey(key)) root.set(key, null);
        for (var c : map.values()) {
            var s = root.getConfigurationSection(c.id());
            if (s == null) s = root.createSection(c.id());
            s.set("name", c.name);
            s.set("icon", c.icon);
            s.set("order", c.order);
            s.set("permission", c.permission);
            s.set("command", c.command);
            s.set("show-locked-emotes", c.showLocked);
            s.set("visible-in-main-menu", c.visible);
            s.set("rules-enabled", c.rulesEnabled);
            s.set("auto-apply-on-add", c.autoApply);
            s.set("members", List.copyOf(c.members));
            s.set("redeem-item", null);
            c.redeem.write(s.createSection("redeem-item"));
            s.set("mystery-item", null);
            c.mystery.write(s.createSection("mystery-item"));
        }
        try {
            file.getParentFile().mkdirs();
            yaml.save(file);
        } catch (Exception e) {
            plugin.getLogger().log(Level.WARNING, "Could not save categories.yml", e);
        }
    }

    public synchronized @NotNull List<Category> all() {
        var list = new ArrayList<>(map.values());
        list.sort(Comparator.comparingInt(Category::order).thenComparing(Category::id));
        return list;
    }

    public synchronized @Nullable Category get(@Nullable String id) {
        return id == null ? null : map.get(id.toLowerCase(Locale.ROOT));
    }

    public synchronized @Nullable Category byCommand(@NotNull String command) {
        for (var c : map.values()) if (c.command != null && c.command.equalsIgnoreCase(command)) return c;
        return null;
    }

    public synchronized @NotNull List<Category> of(@NotNull String emote) {
        var list = new ArrayList<Category>();
        for (var c : all()) if (c.members.contains(emote)) list.add(c);
        return list;
    }

    synchronized @Nullable ConfigurationSection rules(@NotNull String id) {
        return yaml.getConfigurationSection("categories." + id + ".rules");
    }

    synchronized @NotNull ConfigurationSection rulesForWrite(@NotNull String id) {
        var s = yaml.getConfigurationSection("categories." + id + ".rules");
        return s != null ? s : yaml.createSection("categories." + id + ".rules");
    }

    public synchronized @Nullable Category create(@NotNull String rawName) {
        var id = EmoteRegistry.slug(rawName);
        if (map.containsKey(id)) return null;
        var c = new Category(id, rawName.trim());
        c.order = map.size();
        map.put(id, c);
        save();
        return c;
    }

    public synchronized boolean delete(@NotNull String id) {
        if (map.remove(id) == null) return false;
        save();
        return true;
    }

    public synchronized void update(@NotNull Category category, @NotNull java.util.function.Consumer<Category> change) {
        change.accept(category);
        save();
    }

    public synchronized boolean addMember(@NotNull Category category, @NotNull String emote) {
        if (category.members.contains(emote)) return false;
        category.members.add(emote);
        save();
        return true;
    }

    public synchronized boolean removeMember(@NotNull Category category, @NotNull String emote) {
        boolean removed = category.members.remove(emote);
        if (removed) save();
        return removed;
    }

    public synchronized void move(@NotNull Category category, int direction) {
        var sorted = all();
        int from = sorted.indexOf(category), to = from + direction;
        if (from < 0 || to < 0 || to >= sorted.size()) return;
        sorted.remove(from);
        sorted.add(to, category);
        for (int i = 0; i < sorted.size(); i++) sorted.get(i).order = i;
        save();
    }

    private static @Nullable String blank(@Nullable String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
