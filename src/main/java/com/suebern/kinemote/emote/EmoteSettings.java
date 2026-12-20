package com.suebern.kinemote.emote;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.File;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import java.util.logging.Level;

public final class EmoteSettings {
    public enum HandMode {
        NORMAL("normal"),

        FIXED("fixed"),

        RANDOM("random"),

        HIDE("hide");

        private final String key;

        HandMode(String key) {
            this.key = key;
        }

        public @NotNull String key() {
            return key;
        }

        public @NotNull HandMode next() {
            return values()[(ordinal() + 1) % values().length];
        }

        static @NotNull HandMode of(@Nullable String key) {
            for (var m : values()) if (m.key.equalsIgnoreCase(key)) return m;
            return NORMAL;
        }
    }

    public enum Access {
        FREE("free"),

        REDEEM("redeem"),

        PERMISSION("permission"),

        REDEEM_OR_PERMISSION("redeem-or-permission"),

        ADMIN("admin");

        private final String key;

        Access(String key) {
            this.key = key;
        }

        public @NotNull String key() {
            return key;
        }

        public @NotNull Access next() {
            return values()[(ordinal() + 1) % values().length];
        }

        public boolean usesRedeem() {
            return this == REDEEM || this == REDEEM_OR_PERMISSION;
        }

        public boolean usesPermission() {
            return this == PERMISSION || this == REDEEM_OR_PERMISSION;
        }

        static @NotNull Access of(@Nullable String key) {
            for (var v : values()) if (v.key.equalsIgnoreCase(key)) return v;
            return FREE;
        }
    }

    public enum Loop {
        ORIGINAL("original"),

        LOOP("loop"),

        ONCE("once");

        private final String key;

        Loop(String key) {
            this.key = key;
        }

        public @NotNull String key() {
            return key;
        }

        public @NotNull Loop next() {
            return values()[(ordinal() + 1) % values().length];
        }

        static @NotNull Loop of(@Nullable String key) {
            for (var v : values()) if (v.key.equalsIgnoreCase(key)) return v;
            return ORIGINAL;
        }
    }

    public enum View {
        FREE("free"),

        THIRD("third"),

        CINEMATIC("cinematic"),

        BEHIND("behind");

        private final String key;

        View(String key) {
            this.key = key;
        }

        public @NotNull String key() {
            return key;
        }

        public @NotNull View next() {
            return values()[(ordinal() + 1) % values().length];
        }

        static @NotNull View of(@Nullable String key) {
            for (var v : values()) if (v.key.equalsIgnoreCase(key)) return v;
            return FREE;
        }
    }

    public enum Kind {
        COSMETIC("cosmetic"), FUNCTIONAL("functional"), ROLEPLAY("roleplay");

        private final String key;

        Kind(String key) {
            this.key = key;
        }

        public @NotNull String key() {
            return key;
        }

        public @NotNull Kind next() {
            return values()[(ordinal() + 1) % values().length];
        }

        static @NotNull Kind of(@Nullable String key) {
            for (var k : values()) if (k.key.equalsIgnoreCase(key)) return k;
            return COSMETIC;
        }
    }

    public record Hand(@NotNull HandMode mode, @NotNull List<String> items) {
        public Hand {
            items = List.copyOf(items);
        }

        public @Nullable ItemStack pick() {
            return switch (mode) {
                case NORMAL -> null;
                case HIDE -> new ItemStack(Material.AIR);
                case FIXED -> items.isEmpty() ? null : item(items.getFirst());
                case RANDOM -> items.isEmpty() ? null : item(items.get(ThreadLocalRandom.current().nextInt(items.size())));
            };
        }
    }

    public record Spot(double x, double y, double z, float yaw, float pitch) {
        public static @NotNull Spot of(@NotNull org.bukkit.Location body, @NotNull org.bukkit.Location eye, double scale) {
            var local = eye.toVector().subtract(body.toVector()).rotateAroundY(Math.toRadians(body.getYaw())).multiply(1 / scale);
            return new Spot(local.getX(), local.getY(), local.getZ(), wrap(eye.getYaw() - body.getYaw()), eye.getPitch());
        }

        public @NotNull org.bukkit.Location place(@NotNull org.bukkit.Location body, double scale) {
            var world = new org.bukkit.util.Vector(x, y, z).multiply(scale).rotateAroundY(-Math.toRadians(body.getYaw()));
            var place = body.clone().add(world);
            place.setYaw(body.getYaw() + yaw);
            place.setPitch(pitch);
            return place;
        }

        private static float wrap(float degrees) {
            degrees %= 360F;
            if (degrees >= 180F) degrees -= 360F;
            if (degrees < -180F) degrees += 360F;
            return degrees;
        }
    }

    public record Settings(
        boolean cancelOnSneak,
        boolean cancelOnMove,
        boolean cancelOnDamage,
        int maxSeconds,
        @NotNull Hand rightHand,
        @NotNull Hand leftHand,
        boolean drawHead,
        boolean drawArmor,
        @NotNull Kind kind,
        @NotNull View view,
        @NotNull Camera camera,
        boolean privateView,
        @NotNull Loop loop
    ) {
        public Settings {
            maxSeconds = Math.clamp(maxSeconds, 1, MAX_SECONDS);
        }

        public @NotNull Settings withCancelOnSneak(boolean v) { return new Settings(v, cancelOnMove, cancelOnDamage, maxSeconds, rightHand, leftHand, drawHead, drawArmor, kind, view, camera, privateView, loop); }
        public @NotNull Settings withCancelOnMove(boolean v) { return new Settings(cancelOnSneak, v, cancelOnDamage, maxSeconds, rightHand, leftHand, drawHead, drawArmor, kind, view, camera, privateView, loop); }
        public @NotNull Settings withCancelOnDamage(boolean v) { return new Settings(cancelOnSneak, cancelOnMove, v, maxSeconds, rightHand, leftHand, drawHead, drawArmor, kind, view, camera, privateView, loop); }
        public @NotNull Settings withMaxSeconds(int v) { return new Settings(cancelOnSneak, cancelOnMove, cancelOnDamage, v, rightHand, leftHand, drawHead, drawArmor, kind, view, camera, privateView, loop); }
        public @NotNull Settings withRightHand(@NotNull Hand v) { return new Settings(cancelOnSneak, cancelOnMove, cancelOnDamage, maxSeconds, v, leftHand, drawHead, drawArmor, kind, view, camera, privateView, loop); }
        public @NotNull Settings withLeftHand(@NotNull Hand v) { return new Settings(cancelOnSneak, cancelOnMove, cancelOnDamage, maxSeconds, rightHand, v, drawHead, drawArmor, kind, view, camera, privateView, loop); }
        public @NotNull Settings withDrawHead(boolean v) { return new Settings(cancelOnSneak, cancelOnMove, cancelOnDamage, maxSeconds, rightHand, leftHand, v, drawArmor, kind, view, camera, privateView, loop); }
        public @NotNull Settings withDrawArmor(boolean v) { return new Settings(cancelOnSneak, cancelOnMove, cancelOnDamage, maxSeconds, rightHand, leftHand, drawHead, v, kind, view, camera, privateView, loop); }
        public @NotNull Settings withKind(@NotNull Kind v) { return new Settings(cancelOnSneak, cancelOnMove, cancelOnDamage, maxSeconds, rightHand, leftHand, drawHead, drawArmor, v, view, camera, privateView, loop); }
        public @NotNull Settings withView(@NotNull View v) { return new Settings(cancelOnSneak, cancelOnMove, cancelOnDamage, maxSeconds, rightHand, leftHand, drawHead, drawArmor, kind, v, camera, privateView, loop); }
        public @NotNull Settings withPrivateView(boolean v) { return new Settings(cancelOnSneak, cancelOnMove, cancelOnDamage, maxSeconds, rightHand, leftHand, drawHead, drawArmor, kind, view, camera, v, loop); }
        public @NotNull Settings withLoop(@NotNull Loop v) { return new Settings(cancelOnSneak, cancelOnMove, cancelOnDamage, maxSeconds, rightHand, leftHand, drawHead, drawArmor, kind, view, camera, privateView, v); }
        public @NotNull Settings withCamera(@NotNull Camera v) { return new Settings(cancelOnSneak, cancelOnMove, cancelOnDamage, maxSeconds, rightHand, leftHand, drawHead, drawArmor, kind, view, v, privateView, loop); }
    }

    public enum Side {
        BEHIND("behind", 0F),
        FRONT("front", 180F),
        LEFT("left", 90F),
        RIGHT("right", -90F);

        private final String key;
        private final float yaw;

        Side(String key, float yaw) {
            this.key = key;
            this.yaw = yaw;
        }

        public @NotNull String key() {
            return key;
        }

        public float yaw() {
            return yaw;
        }

        public @NotNull Side next() {
            var all = values();
            return all[(ordinal() + 1) % all.length];
        }

        static @NotNull Side of(@Nullable String key) {
            for (var side : values()) if (side.key.equalsIgnoreCase(key)) return side;
            return BEHIND;
        }
    }

    public record Camera(double distance, double minDistance, double maxDistance, double aimHeight, @NotNull Side side,
                         boolean trackModel, boolean followHeight) {
        public Camera {
            minDistance = Math.clamp(minDistance, 0.5, 30);
            maxDistance = Math.clamp(maxDistance, minDistance, 30);
            distance = Math.clamp(distance, minDistance, maxDistance);
            aimHeight = Math.clamp(aimHeight, -0.5, 1.5);
        }

        public @NotNull Camera withDistance(double v) { return new Camera(v, minDistance, maxDistance, aimHeight, side, trackModel, followHeight); }
        public @NotNull Camera withMinDistance(double v) { return new Camera(distance, v, Math.max(v, maxDistance), aimHeight, side, trackModel, followHeight); }
        public @NotNull Camera withMaxDistance(double v) { return new Camera(distance, Math.min(minDistance, v), v, aimHeight, side, trackModel, followHeight); }
        public @NotNull Camera withAimHeight(double v) { return new Camera(distance, minDistance, maxDistance, v, side, trackModel, followHeight); }
        public @NotNull Camera withNextSide() { return new Camera(distance, minDistance, maxDistance, aimHeight, side.next(), trackModel, followHeight); }
        public @NotNull Camera withTrackModel(boolean v) { return new Camera(distance, minDistance, maxDistance, aimHeight, side, v, followHeight); }
        public @NotNull Camera withFollowHeight(boolean v) { return new Camera(distance, minDistance, maxDistance, aimHeight, side, trackModel, v); }
    }

    public static final int MAX_SECONDS = 1800;

    private static final Settings BUILT_IN = new Settings(
        true, false, true, 300,
        new Hand(HandMode.NORMAL, List.of()), new Hand(HandMode.NORMAL, List.of()),
        true, true, Kind.COSMETIC, View.FREE,
        new Camera(3.7, 2, 8, 0.25, Side.BEHIND, false, false), false, Loop.ORIGINAL
    );

    public static @NotNull Settings builtIn() {
        return BUILT_IN;
    }

    public enum Scope { GLOBAL, CATEGORY, EMOTE }

    /** Where a setting lives: the global defaults, a category's rules or one emote. */
    public record Target(@NotNull Scope scope, @NotNull String id) {
        public static final Target GLOBAL = new Target(Scope.GLOBAL, "");

        public static @NotNull Target category(@NotNull String id) {
            return new Target(Scope.CATEGORY, id);
        }

        public static @NotNull Target emote(@NotNull String id) {
            return new Target(Scope.EMOTE, id);
        }
    }

    public enum Origin { GLOBAL, CATEGORY, CUSTOM }

    /** The groups of settings the menus show together; each knows which keys belong to it. */
    public enum Pillar {
        CAMERA("view", "camera", "free-height", "aim", "follow-head", "acrobatics", "follow-displacement", "wall-protection", "teleport-to-end", "walk", "control"),
        RULES("cancel-on-sneak", "cancel-on-move", "cancel-on-damage", "max-seconds", "loop", "exit"),
        BODY("draw-head", "draw-armor", "right-hand", "left-hand"),
        ACCESS("access", "permission", "command", "region-mode", "regions", "worlds", "block-combat", "block-air", "block-water",
            "block-mounted", "cooldown"),
        VISIBILITY("private-view", "trigger-item", "trigger-items", "trigger-exact", "trigger-name");

        private final List<String> keys;

        Pillar(String... keys) {
            this.keys = List.of(keys);
        }
    }

    private static final List<String> SETTING_KEYS = List.of("cancel-on-sneak", "cancel-on-move", "cancel-on-damage", "max-seconds",
        "right-hand", "left-hand", "draw-head", "draw-armor", "kind", "view", "camera", "private-view", "loop");

    private final Plugin plugin;
    private final File file;
    private volatile YamlConfiguration yaml = new YamlConfiguration();
    private volatile Categories categories;

    EmoteSettings(@NotNull Plugin plugin) {
        this.plugin = plugin;
        this.file = new File(new File(plugin.getDataFolder(), "emotes"), "settings.yml");
    }

    void categories(@NotNull Categories categories) {
        this.categories = categories;
    }

    synchronized void reload() {
        file.getParentFile().mkdirs();
        var y = new YamlConfiguration();
        if (file.exists()) {
            try {
                y.load(file);
            } catch (Exception e) {
                plugin.getLogger().log(Level.WARNING, "emotes/settings.yml has an error; using the built-in values", e);
            }
        }
        if (!y.isConfigurationSection("defaults")) {
            var d = y.createSection("defaults");
            write(d, BUILT_IN, BUILT_IN, true);
            EmoteRules.BUILT_IN.write(d, EmoteRules.BUILT_IN, true);
            yaml = y;
            save();
        }
        if (!y.isConfigurationSection("emotes")) y.createSection("emotes");
        var d = y.getConfigurationSection("defaults");
        if (d != null && !d.getBoolean("mounted-default-applied", false)) {
            // v59: blocking emotes while riding became the default, to avoid camera bugs on mounts.
            d.set("block-mounted", true);
            d.set("mounted-default-applied", true);
            yaml = y;
            save();
        }
        yaml = y;
    }

    synchronized void save() {
        try {
            yaml.save(file);
        } catch (Exception e) {
            plugin.getLogger().log(Level.WARNING, "Could not save emotes/settings.yml", e);
        }
    }

    private @Nullable ConfigurationSection section(@NotNull Target t) {
        return switch (t.scope()) {
            case GLOBAL -> yaml.getConfigurationSection("defaults");
            case CATEGORY -> categories == null ? null : categories.rules(t.id());
            case EMOTE -> yaml.getConfigurationSection("emotes." + t.id());
        };
    }

    private @NotNull ConfigurationSection sectionForWrite(@NotNull Target t) {
        return switch (t.scope()) {
            case GLOBAL -> {
                var s = yaml.getConfigurationSection("defaults");
                yield s != null ? s : yaml.createSection("defaults");
            }
            case CATEGORY -> categories.rulesForWrite(t.id());
            case EMOTE -> {
                var s = yaml.getConfigurationSection("emotes." + t.id());
                yield s != null ? s : yaml.createSection("emotes." + t.id());
            }
        };
    }

    /** The category an emote takes its rules from, or null when it only uses the global defaults. */
    public @Nullable Category ruleCategory(@NotNull String emote) {
        var cats = categories;
        if (cats == null) return null;
        var chosen = cats.get(yaml.getString("emotes." + emote + ".primary-category"));
        if (chosen != null && chosen.members().contains(emote) && chosen.rulesEnabled()) return chosen;
        for (var c : cats.of(emote)) if (c.rulesEnabled() && c.autoApply()) return c;
        return null;
    }

    public @Nullable String primaryCategory(@NotNull String emote) {
        var c = ruleCategory(emote);
        return c == null ? null : c.id();
    }

    public synchronized void setPrimaryCategory(@NotNull String emote, @Nullable String category) {
        yaml.set("emotes." + emote + ".primary-category", category);
        cleanup(emote);
        save();
    }

    private @Nullable ConfigurationSection categorySection(@NotNull String emote) {
        var c = ruleCategory(emote);
        return c == null || categories == null ? null : categories.rules(c.id());
    }

    private @NotNull Settings settingsBase(@NotNull Target t) {
        var defaults = read(yaml.getConfigurationSection("defaults"), BUILT_IN);
        return switch (t.scope()) {
            case GLOBAL -> BUILT_IN;
            case CATEGORY -> defaults;
            case EMOTE -> read(categorySection(t.id()), defaults);
        };
    }

    private @NotNull EmoteRules rulesBase(@NotNull Target t) {
        var defaults = EmoteRules.read(yaml.getConfigurationSection("defaults"), EmoteRules.BUILT_IN);
        return switch (t.scope()) {
            case GLOBAL -> EmoteRules.BUILT_IN;
            case CATEGORY -> defaults;
            case EMOTE -> EmoteRules.read(categorySection(t.id()), defaults);
        };
    }

    public @NotNull Settings of(@NotNull String id) {
        return of(Target.emote(id));
    }

    public @NotNull Settings of(@NotNull Target t) {
        return read(section(t), settingsBase(t));
    }

    public @NotNull EmoteRules rules(@NotNull String id) {
        return rules(Target.emote(id));
    }

    public @NotNull EmoteRules rules(@NotNull Target t) {
        return EmoteRules.read(section(t), rulesBase(t));
    }

    public @NotNull Settings defaults() {
        return of(Target.GLOBAL);
    }

    public synchronized void set(@NotNull String id, @NotNull Settings settings) {
        set(Target.emote(id), settings);
    }

    public synchronized void set(@NotNull Target t, @NotNull Settings settings) {
        var base = settingsBase(t);
        var s = sectionForWrite(t);
        for (var key : SETTING_KEYS) s.set(key, null);
        write(s, settings, base, t.scope() == Scope.GLOBAL);
        finish(t);
    }

    public synchronized void setRules(@NotNull Target t, @NotNull EmoteRules rules) {
        var base = rulesBase(t);
        var s = sectionForWrite(t);
        for (var key : EmoteRules.KEYS) s.set(key, null);
        rules.write(s, base, t.scope() == Scope.GLOBAL);
        finish(t);
    }

    private void finish(@NotNull Target t) {
        if (t.scope() == Scope.EMOTE) cleanup(t.id());
        if (t.scope() == Scope.CATEGORY && categories != null) categories.save();
        else save();
    }

    private void cleanup(@NotNull String emote) {
        var s = yaml.getConfigurationSection("emotes." + emote);
        if (s != null && s.getKeys(false).isEmpty()) yaml.set("emotes." + emote, null);
    }

    /** Drops what an emote or category changed so it uses the level above again. The marked camera spot is kept. */
    public synchronized void reset(@NotNull Target t) {
        if (t.scope() == Scope.GLOBAL) return;
        var s = section(t);
        if (s == null) return;
        for (var key : SETTING_KEYS) s.set(key, null);
        for (var key : EmoteRules.KEYS) s.set(key, null);
        finish(t);
    }

    /** Drops only what one group of settings changed, so that group follows the level above again. */
    public synchronized void resetPillar(@NotNull Target t, @NotNull Pillar pillar) {
        if (t.scope() == Scope.GLOBAL) return;
        var s = section(t);
        if (s == null) return;
        for (var key : pillar.keys) s.set(key, null);
        finish(t);
    }

    /** Clears every override of the emotes that use this category as their base, so they follow it exactly. */
    public synchronized void syncMembers(@NotNull Category category) {
        for (var emote : category.members()) {
            if (!category.id().equals(primaryCategory(emote))) continue;
            var s = yaml.getConfigurationSection("emotes." + emote);
            if (s == null) continue;
            for (var key : SETTING_KEYS) s.set(key, null);
            for (var key : EmoteRules.KEYS) s.set(key, null);
            cleanup(emote);
        }
        save();
    }

    /** Which level a pillar's values come from: the global defaults, the emote's category or the emote itself. */
    public @NotNull Origin origin(@NotNull Target t, @NotNull Pillar pillar) {
        if (t.scope() == Scope.GLOBAL) return Origin.GLOBAL;
        var own = section(t);
        if (own != null && pillar.keys.stream().anyMatch(own::contains)) return t.scope() == Scope.EMOTE ? Origin.CUSTOM : Origin.CATEGORY;
        if (t.scope() == Scope.EMOTE) {
            var cat = categorySection(t.id());
            if (cat != null && pillar.keys.stream().anyMatch(cat::contains)) return Origin.CATEGORY;
        }
        return Origin.GLOBAL;
    }

    public @NotNull Access access(@NotNull String id) {
        return rules(id).access();
    }

    public synchronized void setAccess(@NotNull String id, @NotNull Access access) {
        setRules(Target.emote(id), rules(id).withAccess(access));
    }

    public @NotNull RedeemLook redeem(@NotNull String id) {
        var s = yaml.getConfigurationSection("emotes." + id + ".redeem-item");
        if (s != null) return RedeemLook.read(s);
        var legacy = yaml.getString("emotes." + id + ".redeem-item");
        return legacy == null ? RedeemLook.DEFAULT : RedeemLook.DEFAULT.withItem(legacy);
    }

    public synchronized void setRedeem(@NotNull String id, @NotNull RedeemLook look) {
        yaml.set("emotes." + id + ".redeem-item", null);
        look.write(yaml.createSection("emotes." + id + ".redeem-item"));
        save();
    }

    public boolean flag(@NotNull String key) {
        return yaml.getBoolean("flags." + key, false);
    }

    public synchronized void setFlag(@NotNull String key) {
        yaml.set("flags." + key, true);
        save();
    }

    public synchronized void setDefaults(@NotNull Settings settings) {
        set(Target.GLOBAL, settings);
    }

    public @Nullable Spot spot(@NotNull String id) {
        var s = yaml.getConfigurationSection("emotes." + id + ".third-person-spot");
        if (s == null) return null;
        return new Spot(s.getDouble("x"), s.getDouble("y"), s.getDouble("z"), (float) s.getDouble("yaw"), (float) s.getDouble("pitch"));
    }

    public synchronized void setSpot(@NotNull String id, @Nullable Spot spot) {
        if (spot == null) {
            yaml.set("emotes." + id + ".third-person-spot", null);
            var s = yaml.getConfigurationSection("emotes." + id);
            if (s != null && s.getKeys(false).isEmpty()) yaml.set("emotes." + id, null);
        } else {
            var s = yaml.getConfigurationSection("emotes." + id);
            writeSpot(s != null ? s : yaml.createSection("emotes." + id), spot);
        }
        save();
    }

    private static void writeSpot(@NotNull ConfigurationSection parent, @NotNull Spot spot) {
        var s = parent.createSection("third-person-spot");
        s.set("x", round(spot.x()));
        s.set("y", round(spot.y()));
        s.set("z", round(spot.z()));
        s.set("yaw", round(spot.yaw()));
        s.set("pitch", round(spot.pitch()));
    }

    private static double round(double value) {
        return Math.round(value * 1000D) / 1000D;
    }

    private static @NotNull Settings read(@Nullable ConfigurationSection s, @NotNull Settings base) {
        if (s == null) return base;
        return new Settings(
            s.getBoolean("cancel-on-sneak", base.cancelOnSneak()),
            s.getBoolean("cancel-on-move", base.cancelOnMove()),
            s.getBoolean("cancel-on-damage", base.cancelOnDamage()),
            s.getInt("max-seconds", base.maxSeconds()),
            readHand(s.getConfigurationSection("right-hand"), base.rightHand()),
            readHand(s.getConfigurationSection("left-hand"), base.leftHand()),
            s.getBoolean("draw-head", base.drawHead()),
            s.getBoolean("draw-armor", base.drawArmor()),
            s.contains("kind") ? Kind.of(s.getString("kind")) : base.kind(),
            s.contains("view") ? View.of(s.getString("view")) : base.view(),
            readCamera(s.getConfigurationSection("camera"), base.camera()),
            s.getBoolean("private-view", base.privateView()),
            s.contains("loop") ? Loop.of(s.getString("loop")) : base.loop()
        );
    }

    private static @NotNull Camera readCamera(@Nullable ConfigurationSection s, @NotNull Camera base) {
        if (s == null) return base;
        return new Camera(
            s.getDouble("distance", base.distance()),
            s.getDouble("min-distance", base.minDistance()),
            s.getDouble("max-distance", base.maxDistance()),
            s.getDouble("aim-height", base.aimHeight()),
            Side.of(s.getString("side", base.side().key())),
            s.contains("track-target") ? "model".equalsIgnoreCase(s.getString("track-target")) : base.trackModel(),
            s.getBoolean("follow-height", base.followHeight())
        );
    }

    private static void writeCamera(@NotNull ConfigurationSection s, @NotNull Camera c) {
        s.set("distance", round(c.distance()));
        s.set("min-distance", round(c.minDistance()));
        s.set("max-distance", round(c.maxDistance()));
        s.set("aim-height", round(c.aimHeight()));
        s.set("side", c.side().key());
        s.set("track-target", c.trackModel() ? "model" : "entity");
        s.set("follow-height", c.followHeight());
    }

    private static @NotNull Hand readHand(@Nullable ConfigurationSection s, @NotNull Hand base) {
        if (s == null) return base;
        return new Hand(
            s.contains("mode") ? HandMode.of(s.getString("mode")) : base.mode(),
            s.contains("items") ? s.getStringList("items") : base.items()
        );
    }

    private static void write(@NotNull ConfigurationSection s, @NotNull Settings v, @NotNull Settings base, boolean everything) {
        if (everything || v.cancelOnSneak() != base.cancelOnSneak()) s.set("cancel-on-sneak", v.cancelOnSneak());
        if (everything || v.cancelOnMove() != base.cancelOnMove()) s.set("cancel-on-move", v.cancelOnMove());
        if (everything || v.cancelOnDamage() != base.cancelOnDamage()) s.set("cancel-on-damage", v.cancelOnDamage());
        if (everything || v.maxSeconds() != base.maxSeconds()) s.set("max-seconds", v.maxSeconds());
        if (everything || !v.rightHand().equals(base.rightHand())) writeHand(s.createSection("right-hand"), v.rightHand());
        if (everything || !v.leftHand().equals(base.leftHand())) writeHand(s.createSection("left-hand"), v.leftHand());
        if (everything || v.drawHead() != base.drawHead()) s.set("draw-head", v.drawHead());
        if (everything || v.drawArmor() != base.drawArmor()) s.set("draw-armor", v.drawArmor());
        if (everything || v.kind() != base.kind()) s.set("kind", v.kind().key());
        if (everything || v.view() != base.view()) s.set("view", v.view().key());
        if (everything || !v.camera().equals(base.camera())) writeCamera(s.createSection("camera"), v.camera());
        if (everything || v.privateView() != base.privateView()) s.set("private-view", v.privateView());
        if (everything || v.loop() != base.loop()) s.set("loop", v.loop().key());
    }

    private static void writeHand(@NotNull ConfigurationSection s, @NotNull Hand hand) {
        s.set("mode", hand.mode().key());
        s.set("items", new ArrayList<>(hand.items()));
    }

    public static @Nullable ItemStack item(@NotNull String id) {
        return ItemBridge.build(id);
    }

    public static @NotNull String id(@NotNull ItemStack item) {
        return ItemBridge.id(item);
    }
}
