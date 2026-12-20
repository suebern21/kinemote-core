package com.suebern.kinemote.skin;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;

import java.util.function.BiConsumer;
import java.util.function.Consumer;

final class SkinsRestorerHook {
    private SkinsRestorerHook() {
    }

    static boolean register(@NotNull Plugin plugin, @NotNull BiConsumer<Player, String> onChange) {
        if (!Bukkit.getPluginManager().isPluginEnabled("SkinsRestorer")) return false;
        try {
            var api = Class.forName("net.skinsrestorer.api.SkinsRestorerProvider").getMethod("get").invoke(null);
            var bus = Class.forName("net.skinsrestorer.api.SkinsRestorer").getMethod("getEventBus").invoke(api);
            var eventType = Class.forName("net.skinsrestorer.api.event.SkinApplyEvent");
            var cancelled = eventType.getMethod("isCancelled");
            var player = eventType.getMethod("getPlayer", Class.class);
            var property = eventType.getMethod("getProperty");
            var value = Class.forName("net.skinsrestorer.api.property.SkinProperty").getMethod("getValue");
            Consumer<Object> listener = event -> {
                try {
                    if ((boolean) cancelled.invoke(event)) return;
                    var who = player.invoke(event, Player.class);
                    var skin = property.invoke(event);
                    if (who instanceof Player p && skin != null) onChange.accept(p, (String) value.invoke(skin));
                } catch (ReflectiveOperationException | RuntimeException e) {
                    plugin.getLogger().warning("Heads: could not read a SkinsRestorer event: " + e);
                }
            };
            Class.forName("net.skinsrestorer.api.event.EventBus").getMethod("subscribe", Object.class, Class.class, Consumer.class)
                .invoke(bus, plugin, eventType, listener);
            return true;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            plugin.getLogger().warning("Heads: SkinsRestorer is installed but its API could not be hooked: " + e);
            return false;
        }
    }
}
