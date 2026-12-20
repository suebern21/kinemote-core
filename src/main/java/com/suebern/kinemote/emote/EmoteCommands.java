package com.suebern.kinemote.emote;

import com.suebern.kinemote.emote.api.EmoteOptions;
import com.suebern.kinemote.lang.Lang;
import com.suebern.kinemote.sched.Sched;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Registers the commands that servers choose for their emotes and categories (for example {@code /sit}), plus the player menu
 * command with its configured aliases. Everything registered here is removed again before the next refresh.
 */
final class EmoteCommands {
    private static final java.util.regex.Pattern NAME = java.util.regex.Pattern.compile("[a-z0-9_-]{1,32}");

    private final Plugin plugin;
    private final EmoteRegistry registry;
    private final EmotePlayers players;
    private final List<Command> mine = new ArrayList<>();

    EmoteCommands(@NotNull Plugin plugin, @NotNull EmoteRegistry registry, @NotNull EmotePlayers players) {
        this.plugin = plugin;
        this.registry = registry;
        this.players = players;
    }

    synchronized void refresh() {
        clear();
        var menuAliases = plugin.getConfig().getStringList("menu-aliases").stream().map(a -> a.toLowerCase(Locale.ROOT)).filter(a -> NAME.matcher(a).matches()).toList();
        add(new EmotePlayers.PlayerMenuCommand(players, registry, menuAliases));
        for (var id : registry.emotes().keySet()) {
            var name = clean(registry.settings().rules(id).command());
            if (name != null) add(new EmoteCommand(name, id));
        }
        for (var category : registry.categories().all()) {
            var name = clean(category.command());
            if (name != null) add(new CategoryCommand(name, category.id()));
        }
        for (var player : Bukkit.getOnlinePlayers()) Sched.entity(player, player::updateCommands);
    }

    synchronized void clear() {
        if (mine.isEmpty()) return;
        var map = Bukkit.getCommandMap();
        var known = map.getKnownCommands();
        for (var command : mine) {
            command.unregister(map);
            known.values().removeIf(value -> value == command);
        }
        mine.clear();
    }

    private static String clean(String raw) {
        if (raw == null) return null;
        var name = raw.trim().toLowerCase(Locale.ROOT);
        if (name.startsWith("/")) name = name.substring(1);
        if (!NAME.matcher(name).matches() || name.equals("kinemote") || name.equals("emotes")) return null;
        return name;
    }

    private void add(@NotNull Command command) {
        var map = Bukkit.getCommandMap();
        var existing = map.getCommand(command.getName());
        if (existing != null && !(existing instanceof EmoteCommand) && !(existing instanceof CategoryCommand)
            && !(existing instanceof EmotePlayers.PlayerMenuCommand)) {
            plugin.getLogger().warning("The command /" + command.getName() + " already belongs to another plugin; Kinemote will not take it over.");
            return;
        }
        map.register("kinemote", command);
        mine.add(command);
    }

    private final class EmoteCommand extends Command {
        private final String emote;

        EmoteCommand(@NotNull String name, @NotNull String emote) {
            super(name, Lang.tr("Does the emote {0}.", EmoteMenu.pretty(emote)), "/" + name + " [player]", List.of());
            this.emote = emote;
        }

        @Override
        public boolean execute(@NotNull CommandSender sender, @NotNull String label, @NotNull String[] args) {
            if (args.length > 0) {
                if (sender instanceof Player && !sender.hasPermission("kinemote.admin")) {
                    sender.sendMessage(Component.text(Lang.tr("You do not have permission."), EmoteMenu.OFF));
                    return true;
                }
                var target = Bukkit.getPlayerExact(args[0]);
                if (target == null) {
                    sender.sendMessage(Lang.tr("No player named {0} is known.", args[0]));
                    return true;
                }
                Sched.entity(target, () -> {
                    var error = registry.play(target, emote, EmoteOptions.NONE, "command");
                    if (error != null) sender.sendMessage(error);
                });
                return true;
            }
            if (!(sender instanceof Player player)) {
                sender.sendMessage(Lang.tr("Who? /{0} <player>", getName()));
                return true;
            }
            var error = players.play(player, emote);
            if (error != null) player.sendMessage(Component.text(error, EmoteMenu.OFF));
            return true;
        }

        @Override
        public @NotNull List<String> tabComplete(@NotNull CommandSender sender, @NotNull String alias, @NotNull String[] args) {
            if (args.length != 1 || !sender.hasPermission("kinemote.admin")) return List.of();
            var prefix = args[0].toLowerCase(Locale.ROOT);
            return Bukkit.getOnlinePlayers().stream().map(Player::getName).filter(n -> n.toLowerCase(Locale.ROOT).startsWith(prefix)).toList();
        }
    }

    private final class CategoryCommand extends Command {
        private final String category;

        CategoryCommand(@NotNull String name, @NotNull String category) {
            super(name, Lang.tr("Opens a category of emotes."), "/" + name, List.of());
            this.category = category;
        }

        @Override
        public boolean execute(@NotNull CommandSender sender, @NotNull String label, @NotNull String[] args) {
            if (!(sender instanceof Player player)) return true;
            var found = registry.categories().get(category);
            if (found != null) players.menu().openCategory(player, found, 0);
            return true;
        }
    }
}
