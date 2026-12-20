package com.suebern.kinemote.sched;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.concurrent.TimeUnit;

public final class Sched {
    private static final boolean FOLIA = probe();
    private static volatile Plugin plugin;

    private Sched() {
        throw new AssertionError();
    }

    public interface Handle {
        Handle NONE = () -> {
        };

        void cancel();
    }

    private static boolean probe() {
        try {
            Class.forName("io.papermc.paper.threadedregions.RegionizedServer");
            return true;
        } catch (ClassNotFoundException e) {
            return false;
        }
    }

    public static void init(@NotNull Plugin owner) {
        plugin = owner;
    }

    public static boolean folia() {
        return FOLIA;
    }

    public static boolean owns(@NotNull Entity entity) {
        return Bukkit.isOwnedByCurrentRegion(entity);
    }

    public static boolean owns(@NotNull Location location) {
        return Bukkit.isOwnedByCurrentRegion(location);
    }

    private static @NotNull Handle wrap(@Nullable ScheduledTask task) {
        return task == null ? Handle.NONE : task::cancel;
    }

    private static long ticks(long value) {
        return Math.max(1L, value);
    }

    public static void entity(@NotNull Entity entity, @NotNull Runnable task) {
        entity.getScheduler().run(plugin, scheduled -> task.run(), null);
    }

    public static void entityNow(@NotNull Entity entity, @NotNull Runnable task) {
        if (owns(entity)) task.run();
        else entity(entity, task);
    }

    public static @NotNull Handle entityLater(@NotNull Entity entity, @NotNull Runnable task, long delay) {
        return wrap(entity.getScheduler().runDelayed(plugin, scheduled -> task.run(), null, ticks(delay)));
    }

    public static @NotNull Handle entityTimer(@NotNull Entity entity, @NotNull Runnable task, @Nullable Runnable retired, long delay, long period) {
        return wrap(entity.getScheduler().runAtFixedRate(plugin, scheduled -> task.run(), retired, ticks(delay), ticks(period)));
    }

    public static void region(@NotNull Location location, @NotNull Runnable task) {
        Bukkit.getRegionScheduler().run(plugin, location, scheduled -> task.run());
    }

    public static void regionNow(@NotNull Location location, @NotNull Runnable task) {
        if (owns(location)) task.run();
        else region(location, task);
    }

    public static @NotNull Handle regionLater(@NotNull Location location, @NotNull Runnable task, long delay) {
        return wrap(Bukkit.getRegionScheduler().runDelayed(plugin, location, scheduled -> task.run(), ticks(delay)));
    }

    public static @NotNull Handle regionTimer(@NotNull Location location, @NotNull Runnable task, long delay, long period) {
        return wrap(Bukkit.getRegionScheduler().runAtFixedRate(plugin, location, scheduled -> task.run(), ticks(delay), ticks(period)));
    }

    public static void global(@NotNull Runnable task) {
        Bukkit.getGlobalRegionScheduler().run(plugin, scheduled -> task.run());
    }

    public static @NotNull Handle globalLater(@NotNull Runnable task, long delay) {
        return wrap(Bukkit.getGlobalRegionScheduler().runDelayed(plugin, scheduled -> task.run(), ticks(delay)));
    }

    public static @NotNull Handle globalTimer(@NotNull Runnable task, long delay, long period) {
        return wrap(Bukkit.getGlobalRegionScheduler().runAtFixedRate(plugin, scheduled -> task.run(), ticks(delay), ticks(period)));
    }

    public static void async(@NotNull Runnable task) {
        Bukkit.getAsyncScheduler().runNow(plugin, scheduled -> task.run());
    }

    public static @NotNull Handle asyncTimer(@NotNull Runnable task, long delayTicks, long periodTicks) {
        return wrap(Bukkit.getAsyncScheduler().runAtFixedRate(plugin, scheduled -> task.run(), ticks(delayTicks) * 50L, ticks(periodTicks) * 50L, TimeUnit.MILLISECONDS));
    }
}
