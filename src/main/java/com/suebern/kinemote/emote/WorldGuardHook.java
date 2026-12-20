package com.suebern.kinemote.emote;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.jetbrains.annotations.NotNull;

import java.lang.reflect.Method;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/** Reads the WorldGuard regions at a place, when WorldGuard is installed. No compile-time dependency. */
final class WorldGuardHook {
    private WorldGuardHook() {
    }

    static boolean available() {
        return Bukkit.getPluginManager().getPlugin("WorldGuard") != null;
    }

    /** Lower-case ids of the regions that contain the location; empty when WorldGuard is missing or fails. */
    static @NotNull Set<String> regionsAt(@NotNull Location location) {
        var ids = new HashSet<String>();
        if (!available()) return ids;
        try {
            var guard = Class.forName("com.sk89q.worldguard.WorldGuard");
            var instance = guard.getMethod("getInstance").invoke(null);
            var platform = guard.getMethod("getPlatform").invoke(instance);
            var container = Class.forName("com.sk89q.worldguard.internal.platform.WorldGuardPlatform").getMethod("getRegionContainer").invoke(platform);
            var query = Class.forName("com.sk89q.worldguard.protection.regions.RegionContainer").getMethod("createQuery").invoke(container);
            var adapter = Class.forName("com.sk89q.worldedit.bukkit.BukkitAdapter");
            var adapted = adapter.getMethod("adapt", Location.class).invoke(null, location);
            Method find = null;
            for (var m : Class.forName("com.sk89q.worldguard.protection.regions.RegionQuery").getMethods()) {
                if (m.getName().equals("getApplicableRegions") && m.getParameterCount() == 1) find = m;
            }
            if (find == null) return ids;
            var set = find.invoke(query, adapted);
            var regions = (Iterable<?>) Class.forName("com.sk89q.worldguard.protection.ApplicableRegionSet").getMethod("getRegions").invoke(set);
            var getId = Class.forName("com.sk89q.worldguard.protection.regions.ProtectedRegion").getMethod("getId");
            for (var region : regions) ids.add(((String) getId.invoke(region)).toLowerCase(Locale.ROOT));
        } catch (Throwable ignored) {
        }
        return ids;
    }
}
