package com.suebern.kinemote.command;

import com.suebern.kinemote.Kinemote;
import com.suebern.kinemote.emote.EmoteRegistry;
import com.suebern.kinemote.emote.RedeemItems;
import com.suebern.kinemote.emote.api.EmoteEndReason;
import com.suebern.kinemote.emote.api.EmoteOptions;
import com.suebern.kinemote.lang.Lang;
import com.suebern.kinemote.sched.Sched;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * {@code /kinemote} with the aliases {@code /kine}, {@code /k} and {@code /emote} (more can be added in {@code config.yml}).
 * Staff run the sub-commands; any player can type {@code /emote <name>} to do an emote they know.
 */
public final class KinemoteCommand extends Command {
    private static final String PERMISSION = "kinemote.admin";
    private static final List<String> SUBCOMMANDS = List.of("menu", "give", "revoke", "inspect", "play", "stop", "reload", "status", "pack");
    private static final String USAGE = "/kinemote <menu|give|revoke|inspect|play|stop|reload|status>";

    private KinemoteCommand(@NotNull List<String> aliases) {
        super("kinemote", Lang.tr("Emotes."), USAGE, aliases);
    }

    public static void register(@NotNull Plugin plugin) {
        var aliases = new LinkedHashSet<>(List.of("kine", "k", "emote"));
        for (var extra : plugin.getConfig().getStringList("command-aliases")) {
            var name = extra.trim().toLowerCase(Locale.ROOT);
            if (name.matches("[a-z0-9_-]{1,32}")) aliases.add(name);
        }
        Bukkit.getCommandMap().register("kinemote", new KinemoteCommand(List.copyOf(aliases)));
    }

    private static boolean admin(@NotNull CommandSender sender) {
        return sender.isOp() || sender.hasPermission(PERMISSION);
    }

    private static @NotNull Component bad(@NotNull String english, Object... args) {
        return Component.text(Lang.tr(english, args), net.kyori.adventure.text.format.TextColor.color(0xE06C75));
    }

    @Override
    public boolean execute(@NotNull CommandSender sender, @NotNull String label, @NotNull String[] args) {
        var registry = EmoteRegistry.get();
        var sub = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
        if (!SUBCOMMANDS.contains(sub)) {
            if (args.length > 0 && sender instanceof Player player) {
                playerPlay(player, registry, args);
            } else if (admin(sender)) usage(sender);
            else sender.sendMessage(bad("You do not have permission."));
            return true;
        }
        if (sub.equals("stop") && args.length == 1 && sender instanceof Player player) {
            registry.stop(player, EmoteEndReason.STOPPED);
            return true;
        }
        if (!admin(sender)) {
            sender.sendMessage(bad("You do not have permission."));
            return true;
        }
        switch (sub) {
            case "menu" -> {
                if (sender instanceof Player p) Sched.entity(p, () -> registry.menu().openHome(p));
                else sender.sendMessage(Lang.tr("Only a player can open the menu."));
            }
            case "give" -> give(sender, args);
            case "revoke" -> revoke(sender, args);
            case "inspect" -> inspect(sender, args);
            case "play" -> play(sender, args);
            case "stop" -> stop(sender, args);
            case "status" -> {
                var source = registry.heads();
                if (source != null) source.status().forEach(sender::sendMessage);
                var delivery = registry.delivery();
                if (delivery != null) sender.sendMessage(Lang.tr("Resource pack delivery: {0}", delivery.describe()));
            }
            case "pack" -> {
                var delivery = registry.delivery();
                if (delivery == null) sender.sendMessage(bad("Resource pack mode is not on."));
                else {
                    Sched.global(registry::rebuildPack);
                    sender.sendMessage(Lang.tr("The resource pack is being built and delivered again."));
                }
            }
            case "reload" -> {
                var plugin = JavaPlugin.getPlugin(Kinemote.class);
                plugin.reloadConfig();
                Lang.load(plugin.getConfig().getString("language", "en"), plugin.getDataFolder(), plugin.getLogger());
                registry.stopAll();
                registry.reload();
                sender.sendMessage(registry.broken().isEmpty()
                    ? Lang.tr("Done. Emotes: {0}.", registry.emotes().size())
                    : Lang.tr("Done. Emotes: {0}, with errors: {1}.", registry.emotes().size(), registry.broken().size()));
            }
            default -> usage(sender);
        }
        return true;
    }

    private static void usage(@NotNull CommandSender sender) {
        sender.sendMessage(Lang.tr("Usage: /kinemote menu"));
        sender.sendMessage("  give item <player> emote|category <id> [amount]");
        sender.sendMessage("  give mystery <player> <category> [amount]");
        sender.sendMessage("  give access <player> emote|category <id>");
        sender.sendMessage("  revoke access <player> emote|category <id>");
        sender.sendMessage("  inspect <player>");
        sender.sendMessage("  play <emote> [player] | stop [player]");
        sender.sendMessage("  status | pack | reload");
    }

    private static void playerPlay(@NotNull Player player, @NotNull EmoteRegistry registry, @NotNull String[] args) {
        var id = EmoteRegistry.slug(String.join(" ", args));
        var error = registry.players().play(player, id);
        if (error != null) player.sendMessage(Component.text(error, net.kyori.adventure.text.format.TextColor.color(0x8C8C8C)));
    }

    private static @Nullable String arg(@NotNull String[] args, int i) {
        return i < args.length ? args[i] : null;
    }

    private static @Nullable UUID uuidOf(@NotNull CommandSender sender, @NotNull String name) {
        var online = Bukkit.getPlayerExact(name);
        if (online != null) return online.getUniqueId();
        var offline = Bukkit.getOfflinePlayerIfCached(name);
        if (offline != null) return offline.getUniqueId();
        sender.sendMessage(Lang.tr("No player named {0} is known.", name));
        return null;
    }

    private static boolean knownEmote(@NotNull CommandSender sender, @NotNull String id) {
        if (EmoteRegistry.get().emotes().containsKey(id)) return true;
        sender.sendMessage(Lang.tr("That emote does not exist: {0}", id));
        return false;
    }

    private static boolean knownCategory(@NotNull CommandSender sender, @NotNull String id) {
        if (EmoteRegistry.get().categories().get(id) != null) return true;
        sender.sendMessage(Lang.tr("That category does not exist: {0}", id));
        return false;
    }

    private static int amount(@Nullable String raw) {
        if (raw == null) return 1;
        try {
            return Math.clamp(Integer.parseInt(raw), 1, 64);
        } catch (NumberFormatException e) {
            return 1;
        }
    }

    private static void give(@NotNull CommandSender sender, @NotNull String[] args) {
        var kind = arg(args, 1) == null ? "" : args[1].toLowerCase(Locale.ROOT);
        var name = arg(args, 2);
        if (name == null) {
            usage(sender);
            return;
        }
        var registry = EmoteRegistry.get();
        switch (kind) {
            case "item", "mystery" -> {
                boolean mystery = kind.equals("mystery");
                var type = mystery ? RedeemItems.Type.MYSTERY : "category".equalsIgnoreCase(arg(args, 3)) ? RedeemItems.Type.CATEGORY : RedeemItems.Type.EMOTE;
                var target = (mystery ? arg(args, 3) : arg(args, 4)) == null ? null : (mystery ? args[3] : args[4]).toLowerCase(Locale.ROOT);
                if (target == null || (!mystery && !"emote".equalsIgnoreCase(arg(args, 3)) && type == RedeemItems.Type.EMOTE)) {
                    usage(sender);
                    return;
                }
                if (type == RedeemItems.Type.EMOTE ? !knownEmote(sender, target) : !knownCategory(sender, target)) return;
                int count = amount(mystery ? arg(args, 4) : arg(args, 5));
                var player = Bukkit.getPlayerExact(name);
                if (player == null) {
                    sender.sendMessage(Lang.tr("No player named {0} is known.", name));
                    return;
                }
                Sched.entity(player, () -> {
                    registry.players().redeem().give(player, registry.players().redeem().create(type, target, count));
                    reply(sender, () -> sender.sendMessage(Lang.tr("Item of {0} ×{1} for {2}.", target, count, player.getName())));
                });
            }
            case "access" -> {
                var type = arg(args, 3) == null ? "" : args[3].toLowerCase(Locale.ROOT);
                var target = arg(args, 4) == null ? null : args[4].toLowerCase(Locale.ROOT);
                if (target == null || !(type.equals("emote") || type.equals("category"))) {
                    usage(sender);
                    return;
                }
                var uuid = uuidOf(sender, name);
                if (uuid == null) return;
                var players = registry.players();
                if (type.equals("emote")) {
                    if (!knownEmote(sender, target)) return;
                    players.store().grant(uuid, target, "staff").whenComplete((changed, error) -> {
                        if (error == null) players.syncPermission(uuid, target, true);
                        reply(sender, () -> sender.sendMessage(error != null ? Lang.tr("Could not save to the database (see the console).")
                            : changed ? Lang.tr("{0} now has {1}.", name, target) : Lang.tr("{0} already had {1}.", name, target)));
                    });
                } else {
                    if (!knownCategory(sender, target)) return;
                    players.store().grantCategory(uuid, target, "staff").whenComplete((changed, error) -> {
                        if (error == null) players.syncCategoryPermission(uuid, target, true);
                        reply(sender, () -> sender.sendMessage(error != null ? Lang.tr("Could not save to the database (see the console).")
                            : changed ? Lang.tr("{0} now has {1}.", name, target) : Lang.tr("{0} already had {1}.", name, target)));
                    });
                }
            }
            default -> usage(sender);
        }
    }

    private static void revoke(@NotNull CommandSender sender, @NotNull String[] args) {
        var name = arg(args, 2);
        var type = arg(args, 3) == null ? "" : args[3].toLowerCase(Locale.ROOT);
        var target = arg(args, 4) == null ? null : args[4].toLowerCase(Locale.ROOT);
        if (!"access".equalsIgnoreCase(arg(args, 1)) || name == null || target == null || !(type.equals("emote") || type.equals("category"))) {
            usage(sender);
            return;
        }
        var uuid = uuidOf(sender, name);
        if (uuid == null) return;
        var players = EmoteRegistry.get().players();
        boolean emote = type.equals("emote");
        if (emote ? !knownEmote(sender, target) : !knownCategory(sender, target)) return;
        var future = emote ? players.store().revoke(uuid, target) : players.store().revokeCategory(uuid, target);
        future.whenComplete((changed, error) -> {
            if (error == null) {
                if (emote) players.syncPermission(uuid, target, false);
                else players.syncCategoryPermission(uuid, target, false);
            }
            reply(sender, () -> sender.sendMessage(error != null ? Lang.tr("Could not save to the database (see the console).")
                : changed ? Lang.tr("{0} no longer has {1}.", name, target) : Lang.tr("{0} did not have {1}.", name, target)));
        });
    }

    private static void inspect(@NotNull CommandSender sender, @NotNull String[] args) {
        var name = arg(args, 1);
        if (name == null) {
            usage(sender);
            return;
        }
        var player = Bukkit.getPlayerExact(name);
        if (player == null) {
            sender.sendMessage(Lang.tr("{0} must be online to be inspected.", name));
            return;
        }
        var store = EmoteRegistry.get().players().store();
        if (!store.loaded(player.getUniqueId())) {
            sender.sendMessage(Lang.tr("The emotes of {0} are not loaded.", name));
            return;
        }
        var emotes = new ArrayList<>(store.owned(player.getUniqueId()));
        var categories = new ArrayList<>(store.ownedCategories(player.getUniqueId()));
        emotes.sort(String::compareTo);
        categories.sort(String::compareTo);
        sender.sendMessage(Lang.tr("{0} · emotes: {1}", player.getName(), emotes.isEmpty() ? "-" : String.join(", ", emotes)));
        sender.sendMessage(Lang.tr("{0} · packs: {1}", player.getName(), categories.isEmpty() ? "-" : String.join(", ", categories)));
    }

    private static void play(@NotNull CommandSender sender, @NotNull String[] args) {
        var id = arg(args, 1) == null ? null : args[1].toLowerCase(Locale.ROOT);
        if (id == null) {
            usage(sender);
            return;
        }
        if (!knownEmote(sender, id)) return;
        Player target = arg(args, 2) != null ? Bukkit.getPlayerExact(args[2]) : sender instanceof Player p ? p : null;
        if (target == null) {
            sender.sendMessage(Lang.tr("Who? /kinemote play {0} <player>", id));
            return;
        }
        Sched.entity(target, () -> {
            var error = EmoteRegistry.get().play(target, id, EmoteOptions.NONE, "staff");
            reply(sender, () -> sender.sendMessage(error != null ? error : Lang.tr("{0} does {1}.", target.getName(), id)));
        });
    }

    private static void stop(@NotNull CommandSender sender, @NotNull String[] args) {
        Player target = arg(args, 1) != null ? Bukkit.getPlayerExact(args[1]) : sender instanceof Player p ? p : null;
        if (target == null) {
            sender.sendMessage(Lang.tr("Who? /kinemote stop <player>"));
            return;
        }
        Sched.entity(target, () -> EmoteRegistry.get().stop(target, EmoteEndReason.STOPPED));
    }

    @Override
    public @NotNull List<String> tabComplete(@NotNull CommandSender sender, @NotNull String alias, @NotNull String[] args) {
        var prefix = args.length == 0 ? "" : args[args.length - 1].toLowerCase(Locale.ROOT);
        var registry = EmoteRegistry.get();
        if (!admin(sender)) {
            if (args.length != 1 || !(sender instanceof Player player)) return List.of();
            var own = new ArrayList<>(registry.players().available(player));
            own.add("stop");
            return own.stream().filter(o -> o.startsWith(prefix)).limit(100).toList();
        }
        var emotes = List.copyOf(registry.emotes().keySet());
        var categories = registry.categories().all().stream().map(c -> c.id()).toList();
        var players = Bukkit.getOnlinePlayers().stream().map(Player::getName).toList();
        var sub = args.length > 0 ? args[0].toLowerCase(Locale.ROOT) : "";
        var second = args.length > 1 ? args[1].toLowerCase(Locale.ROOT) : "";
        var kind = args.length > 3 ? args[3].toLowerCase(Locale.ROOT) : "";
        List<String> options = switch (args.length) {
            case 0, 1 -> SUBCOMMANDS;
            case 2 -> switch (sub) {
                case "mode" -> List.of("heads", "pack");
                case "give" -> List.of("item", "mystery", "access");
                case "revoke" -> List.of("access");
                case "inspect", "stop" -> players;
                case "play" -> emotes;
                default -> List.of();
            };
            case 3 -> switch (sub) {
                case "give", "revoke" -> players;
                case "play" -> players;
                default -> List.of();
            };
            case 4 -> sub.equals("give") && second.equals("mystery") ? categories
                : (sub.equals("give") || sub.equals("revoke")) && !second.equals("mystery") ? List.of("emote", "category") : List.of();
            case 5 -> sub.equals("give") && second.equals("mystery") ? List.of("1", "5", "10")
                : (sub.equals("give") || sub.equals("revoke")) && !second.equals("mystery") ? (kind.equals("category") ? categories : emotes) : List.of();
            case 6 -> sub.equals("give") && second.equals("item") ? List.of("1", "5", "10") : List.of();
            default -> List.of();
        };
        return options.stream().filter(option -> option.toLowerCase(Locale.ROOT).startsWith(prefix)).limit(100).toList();
    }

    private static void reply(@NotNull CommandSender sender, @NotNull Runnable task) {
        if (sender instanceof org.bukkit.entity.Entity entity) Sched.entity(entity, task);
        else Sched.global(task);
    }
}
