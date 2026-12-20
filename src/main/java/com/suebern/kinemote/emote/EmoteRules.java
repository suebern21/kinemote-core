package com.suebern.kinemote.emote;

import org.bukkit.configuration.ConfigurationSection;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Locale;

/**
 * Everything about an emote that is not its look: who may use it, where, how it ends and how its camera behaves.
 * Read with the same three-level inheritance as {@link EmoteSettings.Settings}: global defaults, then the emote's
 * primary rule category, then the emote itself.
 */
public record EmoteRules(
    @NotNull EmoteSettings.Access access,
    @Nullable String permission,
    @Nullable String command,
    int cooldown,
    @NotNull ZoneMode regionMode,
    @NotNull List<String> regions,
    @NotNull List<String> worlds,
    boolean blockCombat,
    boolean blockAir,
    boolean blockWater,
    boolean blockMounted,
    @NotNull Exit exit,
    @NotNull Wall wall,
    boolean followDisplacement,
    boolean teleportToEnd,
    boolean followHead,
    @NotNull Acrobatics acrobatics,
    @NotNull Aim aim,
    boolean freeHeight,
    @NotNull Trigger trigger,
    @NotNull Control control
) {
    /**
     * What the player keeps in first person: FREE looks around and walks, LOOK only looks around (the keys do nothing), WALK only
     * walks (the view stays in the model's eyes and the mouse does not turn it), LOCKED neither (the player just lives the emote,
     * e.g. one played when opening an anvil).
     */
    public enum Control {
        FREE, LOOK, WALK, LOCKED;

        public boolean look() {
            return this == FREE || this == LOOK;
        }

        public boolean walk() {
            return this == FREE || this == WALK;
        }

        public @NotNull Control next() {
            return values()[(ordinal() + 1) % values().length];
        }

        static @NotNull Control of(@Nullable String key) {
            return parse(Control.class, key, FREE);
        }
    }

    public enum ZoneMode {
        ANYWHERE, WHITELIST, BLACKLIST;

        public @NotNull ZoneMode next() {
            return values()[(ordinal() + 1) % values().length];
        }

        static @NotNull ZoneMode of(@Nullable String key) {
            return parse(ZoneMode.class, key, ANYWHERE);
        }
    }

    public enum Exit {
        INSTANT, GLIDE;

        public @NotNull Exit next() {
            return values()[(ordinal() + 1) % values().length];
        }

        static @NotNull Exit of(@Nullable String key) {
            return parse(Exit.class, key, INSTANT);
        }
    }

    /** What happens when the animated body meets a wall: slide along it, end the emote, or nothing at all (it goes through). */
    public enum Wall {
        SLIDE, CANCEL, IGNORE;

        public @NotNull Wall next() {
            return values()[(ordinal() + 1) % values().length];
        }

        static @NotNull Wall of(@Nullable String key) {
            return parse(Wall.class, key, SLIDE);
        }
    }

    /** First person when the model flips: STEADY keeps the horizon level, FULL follows every turn of the head. */
    public enum Acrobatics {
        STEADY, FULL;

        public @NotNull Acrobatics next() {
            return values()[(ordinal() + 1) % values().length];
        }

        static @NotNull Acrobatics of(@Nullable String key) {
            if (key != null && (key.equalsIgnoreCase("detach") || key.equalsIgnoreCase("zenith"))) return STEADY;
            return parse(Acrobatics.class, key, STEADY);
        }
    }

    public enum Aim {
        STATIC, TRIPOD;

        public @NotNull Aim next() {
            return values()[(ordinal() + 1) % values().length];
        }

        static @NotNull Aim of(@Nullable String key) {
            return parse(Aim.class, key, STATIC);
        }
    }

    public EmoteRules {
        cooldown = Math.clamp(cooldown, 0, 86_400);
        regions = List.copyOf(regions);
        worlds = List.copyOf(worlds);
    }

    public static final EmoteRules BUILT_IN = new EmoteRules(EmoteSettings.Access.FREE, null, null, 0, ZoneMode.ANYWHERE, List.of(), List.of(),
        false, false, false, true, Exit.INSTANT, Wall.SLIDE, false, false, false, Acrobatics.STEADY, Aim.STATIC, true, Trigger.NONE, Control.FREE);

    /** The permission node that grants this emote when the access level includes permissions. */
    public @NotNull String node(@NotNull String id) {
        return permission != null && !permission.isBlank() ? permission : "kinemote.use." + id;
    }

    public @NotNull EmoteRules withAccess(@NotNull EmoteSettings.Access v) { return new EmoteRules(v, permission, command, cooldown, regionMode, regions, worlds, blockCombat, blockAir, blockWater, blockMounted, exit, wall, followDisplacement, teleportToEnd, followHead, acrobatics, aim, freeHeight, trigger, control); }
    public @NotNull EmoteRules withPermission(@Nullable String v) { return new EmoteRules(access, v, command, cooldown, regionMode, regions, worlds, blockCombat, blockAir, blockWater, blockMounted, exit, wall, followDisplacement, teleportToEnd, followHead, acrobatics, aim, freeHeight, trigger, control); }
    public @NotNull EmoteRules withCommand(@Nullable String v) { return new EmoteRules(access, permission, v, cooldown, regionMode, regions, worlds, blockCombat, blockAir, blockWater, blockMounted, exit, wall, followDisplacement, teleportToEnd, followHead, acrobatics, aim, freeHeight, trigger, control); }
    public @NotNull EmoteRules withCooldown(int v) { return new EmoteRules(access, permission, command, v, regionMode, regions, worlds, blockCombat, blockAir, blockWater, blockMounted, exit, wall, followDisplacement, teleportToEnd, followHead, acrobatics, aim, freeHeight, trigger, control); }
    public @NotNull EmoteRules withRegionMode(@NotNull ZoneMode v) { return new EmoteRules(access, permission, command, cooldown, v, regions, worlds, blockCombat, blockAir, blockWater, blockMounted, exit, wall, followDisplacement, teleportToEnd, followHead, acrobatics, aim, freeHeight, trigger, control); }
    public @NotNull EmoteRules withRegions(@NotNull List<String> v) { return new EmoteRules(access, permission, command, cooldown, regionMode, v, worlds, blockCombat, blockAir, blockWater, blockMounted, exit, wall, followDisplacement, teleportToEnd, followHead, acrobatics, aim, freeHeight, trigger, control); }
    public @NotNull EmoteRules withWorlds(@NotNull List<String> v) { return new EmoteRules(access, permission, command, cooldown, regionMode, regions, v, blockCombat, blockAir, blockWater, blockMounted, exit, wall, followDisplacement, teleportToEnd, followHead, acrobatics, aim, freeHeight, trigger, control); }
    public @NotNull EmoteRules withBlocks(boolean combat, boolean air, boolean water, boolean mounted) { return new EmoteRules(access, permission, command, cooldown, regionMode, regions, worlds, combat, air, water, mounted, exit, wall, followDisplacement, teleportToEnd, followHead, acrobatics, aim, freeHeight, trigger, control); }
    public @NotNull EmoteRules withExit(@NotNull Exit v) { return new EmoteRules(access, permission, command, cooldown, regionMode, regions, worlds, blockCombat, blockAir, blockWater, blockMounted, v, wall, followDisplacement, teleportToEnd, followHead, acrobatics, aim, freeHeight, trigger, control); }
    public @NotNull EmoteRules withWall(@NotNull Wall v) { return new EmoteRules(access, permission, command, cooldown, regionMode, regions, worlds, blockCombat, blockAir, blockWater, blockMounted, exit, v, followDisplacement, teleportToEnd, followHead, acrobatics, aim, freeHeight, trigger, control); }
    public @NotNull EmoteRules withFollowDisplacement(boolean v) { return new EmoteRules(access, permission, command, cooldown, regionMode, regions, worlds, blockCombat, blockAir, blockWater, blockMounted, exit, wall, v, teleportToEnd, followHead, acrobatics, aim, freeHeight, trigger, control); }
    public @NotNull EmoteRules withTeleportToEnd(boolean v) { return new EmoteRules(access, permission, command, cooldown, regionMode, regions, worlds, blockCombat, blockAir, blockWater, blockMounted, exit, wall, followDisplacement, v, followHead, acrobatics, aim, freeHeight, trigger, control); }
    public @NotNull EmoteRules withFollowHead(boolean v) { return new EmoteRules(access, permission, command, cooldown, regionMode, regions, worlds, blockCombat, blockAir, blockWater, blockMounted, exit, wall, followDisplacement, teleportToEnd, v, acrobatics, aim, freeHeight, trigger, control); }
    public @NotNull EmoteRules withAcrobatics(@NotNull Acrobatics v) { return new EmoteRules(access, permission, command, cooldown, regionMode, regions, worlds, blockCombat, blockAir, blockWater, blockMounted, exit, wall, followDisplacement, teleportToEnd, followHead, v, aim, freeHeight, trigger, control); }
    public @NotNull EmoteRules withAim(@NotNull Aim v) { return new EmoteRules(access, permission, command, cooldown, regionMode, regions, worlds, blockCombat, blockAir, blockWater, blockMounted, exit, wall, followDisplacement, teleportToEnd, followHead, acrobatics, v, freeHeight, trigger, control); }
    public @NotNull EmoteRules withFreeHeight(boolean v) { return new EmoteRules(access, permission, command, cooldown, regionMode, regions, worlds, blockCombat, blockAir, blockWater, blockMounted, exit, wall, followDisplacement, teleportToEnd, followHead, acrobatics, aim, v, trigger, control); }
    public @NotNull EmoteRules withControl(@NotNull Control v) { return new EmoteRules(access, permission, command, cooldown, regionMode, regions, worlds, blockCombat, blockAir, blockWater, blockMounted, exit, wall, followDisplacement, teleportToEnd, followHead, acrobatics, aim, freeHeight, trigger, v); }
    public @NotNull EmoteRules withTrigger(@NotNull Trigger v) { return new EmoteRules(access, permission, command, cooldown, regionMode, regions, worlds, blockCombat, blockAir, blockWater, blockMounted, exit, wall, followDisplacement, teleportToEnd, followHead, acrobatics, aim, freeHeight, v, control); }

    /**
     * The items that start the emote when used. With {@code exact} only the copies Kinemote hands out (they carry a hidden mark)
     * count; otherwise any item of that material, or with that custom id, does.
     */
    public record Trigger(@NotNull List<String> items, boolean exact, @Nullable String name) {
        public static final Trigger NONE = new Trigger(List.of(), true, null);

        public Trigger {
            items = List.copyOf(items);
        }

        public @NotNull Trigger withItems(@NotNull List<String> v) { return new Trigger(v, exact, name); }
        public @NotNull Trigger withExact(boolean v) { return new Trigger(items, v, name); }
        public @NotNull Trigger withName(@Nullable String v) { return new Trigger(items, exact, v); }
    }

    static @NotNull EmoteRules read(@Nullable ConfigurationSection s, @NotNull EmoteRules base) {
        if (s == null) return base;
        return new EmoteRules(
            s.contains("access") ? EmoteSettings.Access.of(s.getString("access")) : base.access,
            s.contains("permission") ? blankToNull(s.getString("permission")) : base.permission,
            s.contains("command") ? blankToNull(s.getString("command")) : base.command,
            s.getInt("cooldown", base.cooldown),
            s.contains("region-mode") ? ZoneMode.of(s.getString("region-mode")) : base.regionMode,
            s.contains("regions") ? s.getStringList("regions") : base.regions,
            s.contains("worlds") ? s.getStringList("worlds") : base.worlds,
            s.getBoolean("block-combat", base.blockCombat),
            s.getBoolean("block-air", base.blockAir),
            s.getBoolean("block-water", base.blockWater),
            s.getBoolean("block-mounted", base.blockMounted),
            s.contains("exit") ? Exit.of(s.getString("exit")) : base.exit,
            s.contains("wall-protection") ? Wall.of(s.getString("wall-protection")) : base.wall,
            s.getBoolean("follow-displacement", base.followDisplacement),
            s.getBoolean("teleport-to-end", base.teleportToEnd),
            s.getBoolean("follow-head", base.followHead),
            s.contains("acrobatics") ? Acrobatics.of(s.getString("acrobatics")) : base.acrobatics,
            s.contains("aim") ? Aim.of(s.getString("aim")) : base.aim,
            s.getBoolean("free-height", base.freeHeight),
            readTrigger(s, base.trigger),
            s.contains("control") ? Control.of(s.getString("control"))
                : s.contains("walk") ? (s.getBoolean("walk") ? Control.FREE : Control.LOOK) : base.control
        );
    }

    private static @NotNull Trigger readTrigger(@NotNull ConfigurationSection s, @NotNull Trigger base) {
        if (s.contains("trigger-items") || s.contains("trigger-exact") || s.contains("trigger-name")) {
            return new Trigger(s.contains("trigger-items") ? s.getStringList("trigger-items") : base.items(),
                s.getBoolean("trigger-exact", base.exact()), s.contains("trigger-name") ? blankToNull(s.getString("trigger-name")) : base.name());
        }
        if (s.contains("trigger-item")) {
            var old = blankToNull(s.getString("trigger-item"));
            return old == null ? Trigger.NONE : new Trigger(List.of(old), false, null);
        }
        return base;
    }

    /** Writes only what differs from {@code base}; with {@code base} equal to {@link #BUILT_IN} this writes the whole default set. */
    void write(@NotNull ConfigurationSection s, @NotNull EmoteRules base, boolean everything) {
        if (everything || access != base.access) s.set("access", access.key());
        if (everything || !java.util.Objects.equals(permission, base.permission)) s.set("permission", permission);
        if (everything || !java.util.Objects.equals(command, base.command)) s.set("command", command);
        if (everything || cooldown != base.cooldown) s.set("cooldown", cooldown);
        if (everything || regionMode != base.regionMode) s.set("region-mode", key(regionMode));
        if (everything || !regions.equals(base.regions)) s.set("regions", List.copyOf(regions));
        if (everything || !worlds.equals(base.worlds)) s.set("worlds", List.copyOf(worlds));
        if (everything || blockCombat != base.blockCombat) s.set("block-combat", blockCombat);
        if (everything || blockAir != base.blockAir) s.set("block-air", blockAir);
        if (everything || blockWater != base.blockWater) s.set("block-water", blockWater);
        if (everything || blockMounted != base.blockMounted) s.set("block-mounted", blockMounted);
        if (everything || exit != base.exit) s.set("exit", key(exit));
        if (everything || wall != base.wall) s.set("wall-protection", key(wall));
        if (everything || followDisplacement != base.followDisplacement) s.set("follow-displacement", followDisplacement);
        if (everything || teleportToEnd != base.teleportToEnd) s.set("teleport-to-end", teleportToEnd);
        if (everything || followHead != base.followHead) s.set("follow-head", followHead);
        if (everything || acrobatics != base.acrobatics) s.set("acrobatics", key(acrobatics));
        if (everything || aim != base.aim) s.set("aim", key(aim));
        if (everything || freeHeight != base.freeHeight) s.set("free-height", freeHeight);
        if (everything || control != base.control) {
            s.set("walk", null);
            s.set("control", key(control));
        }
        if (everything || !trigger.equals(base.trigger)) {
            s.set("trigger-item", null);
            s.set("trigger-items", List.copyOf(trigger.items()));
            s.set("trigger-exact", trigger.exact());
            s.set("trigger-name", trigger.name());
        }
    }

    /** Keys of the section that hold rule values, used to tell whether a value is set at a given level. */
    static final List<String> KEYS = List.of("access", "permission", "command", "cooldown", "region-mode", "regions", "worlds", "block-combat",
        "block-air", "block-water", "block-mounted", "exit", "wall-protection", "follow-displacement", "teleport-to-end", "follow-head",
        "acrobatics", "aim", "free-height", "trigger-item", "trigger-items", "trigger-exact", "trigger-name", "walk", "control");

    private static @Nullable String blankToNull(@Nullable String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static @NotNull String key(@NotNull Enum<?> value) {
        return value.name().toLowerCase(Locale.ROOT);
    }

    private static <E extends Enum<E>> @NotNull E parse(@NotNull Class<E> type, @Nullable String key, @NotNull E fallback) {
        if (key == null) return fallback;
        for (var constant : type.getEnumConstants()) if (constant.name().equalsIgnoreCase(key.trim())) return constant;
        return fallback;
    }
}
