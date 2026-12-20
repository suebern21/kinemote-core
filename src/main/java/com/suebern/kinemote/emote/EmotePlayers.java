package com.suebern.kinemote.emote;

import com.suebern.kinemote.emote.api.EmoteEndReason;
import com.suebern.kinemote.lang.Lang;
import com.suebern.kinemote.emote.api.EmoteOptions;
import net.kyori.adventure.text.Component;
import com.suebern.kinemote.sched.Sched;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class EmotePlayers implements Listener {
    private static final long COMBAT_MILLIS = 10_000L;

    private final Plugin plugin;
    private final EmoteRegistry registry;
    private final EmoteStore store;
    private final PlayerEmoteMenu menu;
    private final RedeemItems redeem;
    private final EmoteCommands commands;
    private final Map<UUID, Map<String, Long>> cooldowns = new ConcurrentHashMap<>();
    private final Map<UUID, Long> combat = new ConcurrentHashMap<>();
    private volatile Map<String, String> triggers = Map.of();
    private volatile java.util.Set<String> triggered = java.util.Set.of();
    private org.bukkit.NamespacedKey triggerKey;
    private long folderStamp;

    EmotePlayers(@NotNull Plugin plugin, @NotNull EmoteRegistry registry) {
        this.plugin = plugin;
        this.registry = registry;
        this.store = new EmoteStore(plugin);
        this.menu = new PlayerEmoteMenu(plugin, registry, this);
        this.redeem = new RedeemItems(plugin, registry, this);
        this.commands = new EmoteCommands(plugin, registry, this);
    }

    public @NotNull EmoteStore store() {
        return store;
    }

    public @NotNull PlayerEmoteMenu menu() {
        return menu;
    }

    public @NotNull RedeemItems redeem() {
        return redeem;
    }

    void start() {
        Bukkit.getPluginManager().registerEvents(this, plugin);
        store.start();
        menu.start();
        redeem.start();
        commands.refresh();
        refreshTriggers();
        folderStamp = stamp();

        Sched.asyncTimer(() -> {
            long now = stamp();
            if (now != folderStamp) {
                folderStamp = now;
                Sched.global(() -> {
                    registry.reloadEmotes();
                    refresh();
                });
            }
        }, 100L, 100L);
    }

    /** Called after emotes, settings or categories change: command names and trigger items depend on them. */
    /** Makes the clients ask again for what they may type; the /emotes config switch changes it. */
    public void refreshCommands() {
        for (var player : org.bukkit.Bukkit.getOnlinePlayers()) com.suebern.kinemote.sched.Sched.entity(player, player::updateCommands);
    }

    public void refresh() {
        commands.refresh();
        refreshTriggers();
    }

    void stopStore() {
        commands.clear();
        store.stop();
    }

    private long stamp() {
        try (var stream = Files.walk(plugin.getDataFolder().toPath())) {
            var internal = plugin.getDataFolder().toPath().resolve("internal");
            return stream.filter(p -> p.toString().toLowerCase(Locale.ROOT).endsWith(".json") && !p.startsWith(internal)
                    && !p.toString().contains(File.separator + "pack" + File.separator))
                .mapToLong(p -> {
                    try {
                        return Files.size(p) * 31 + Files.getLastModifiedTime(p).toMillis();
                    } catch (Exception e) {
                        return 0;
                    }
                }).sum();
        } catch (Exception e) {
            return folderStamp;
        }
    }

    private void refreshTriggers() {
        var map = new HashMap<String, String>();
        var any = new java.util.HashSet<String>();
        for (var id : registry.emotes().keySet()) {
            var trigger = registry.settings().rules(id).trigger();
            if (trigger.items().isEmpty()) continue;
            any.add(id);
            if (!trigger.exact()) for (var item : trigger.items()) map.putIfAbsent(item.toLowerCase(Locale.ROOT), id);
        }
        triggers = Map.copyOf(map);
        triggered = java.util.Set.copyOf(any);
    }

    private @NotNull org.bukkit.NamespacedKey triggerKey() {
        if (triggerKey == null) triggerKey = new org.bukkit.NamespacedKey(plugin, "trigger_emote");
        return triggerKey;
    }

    /** The copies of an emote's trigger items, marked so that "exact" triggers recognise them, with the chosen name. */
    public @NotNull List<ItemStack> triggerItems(@NotNull String emote) {
        var trigger = registry.settings().rules(emote).trigger();
        var out = new ArrayList<ItemStack>();
        for (var id : trigger.items()) {
            var item = EmoteSettings.item(id);
            if (item == null) continue;
            item.setAmount(1);
            item.editMeta(meta -> {
                meta.getPersistentDataContainer().set(triggerKey(), org.bukkit.persistence.PersistentDataType.STRING, emote);
                if (trigger.name() != null) meta.displayName(Lang.parse(trigger.name()).decorationIfAbsent(net.kyori.adventure.text.format.TextDecoration.ITALIC,
                    net.kyori.adventure.text.format.TextDecoration.State.FALSE));
            });
            out.add(item);
        }
        return out;
    }

    /**
     * Whether the player owns the emote by any path: it is free, it was redeemed, they hold its permission, or they own or hold the
     * permission of a pack that contains it.
     */
    public boolean hasAccess(@NotNull Player player, @NotNull String id) {
        var rules = registry.settings().rules(id);
        var access = rules.access();
        switch (access) {
            case FREE -> {
                return true;
            }
            case ADMIN -> {
                return player.isOp() || player.hasPermission("kinemote.admin");
            }
            default -> {
            }
        }
        if (access.usesRedeem() && store.owns(player, id)) return true;
        if (access.usesPermission() && player.hasPermission(rules.node(id))) return true;
        for (var category : registry.categories().of(id)) {
            if (store.ownsCategory(player, category.id()) || player.hasPermission(category.node())) return true;
        }
        return false;
    }

    public boolean canUse(@NotNull Player player, @NotNull String id) {
        return hasAccess(player, id);
    }

    public @NotNull List<String> available(@NotNull Player player) {
        var list = new ArrayList<String>();
        for (var id : registry.emotes().keySet()) if (hasAccess(player, id)) list.add(id);
        return list;
    }

    /** Why the emote cannot start where and how the player is now, or null when it can. */
    public @Nullable String context(@NotNull Player player, @NotNull String id) {
        var rules = registry.settings().rules(id);
        if (!rules.worlds().isEmpty() && rules.worlds().stream().noneMatch(w -> w.equalsIgnoreCase(player.getWorld().getName()))) {
            return Lang.tr("That emote cannot be done in this world.");
        }
        if (rules.regionMode() != EmoteRules.ZoneMode.ANYWHERE && !rules.regions().isEmpty()) {
            var here = WorldGuardHook.regionsAt(player.getLocation());
            boolean listed = rules.regions().stream().anyMatch(r -> here.contains(r.toLowerCase(Locale.ROOT)));
            if (rules.regionMode() == EmoteRules.ZoneMode.WHITELIST && !listed) return Lang.tr("That emote cannot be done in this place.");
            if (rules.regionMode() == EmoteRules.ZoneMode.BLACKLIST && listed) return Lang.tr("That emote cannot be done in this place.");
        }
        if (rules.blockCombat() && System.currentTimeMillis() - combat.getOrDefault(player.getUniqueId(), 0L) < COMBAT_MILLIS) {
            return Lang.tr("You cannot do that emote in the middle of a fight.");
        }
        if (rules.blockAir() && !((org.bukkit.entity.Entity) player).isOnGround() && !player.isInWater()) return Lang.tr("You cannot do that emote in the air.");
        if (rules.blockWater() && (player.isInWater() || player.isSwimming())) return Lang.tr("You cannot do that emote in the water.");
        if (rules.blockMounted() && player.isInsideVehicle()) return Lang.tr("You cannot do that emote while mounted.");
        if (rules.cooldown() > 0 && !player.hasPermission("kinemote.bypass.cooldown")) {
            long until = cooldowns.getOrDefault(player.getUniqueId(), Map.of()).getOrDefault(id, 0L);
            long left = until - System.currentTimeMillis();
            if (left > 0) return Lang.tr("Wait {0} seconds to do that emote again.", (left + 999) / 1000);
        }
        return null;
    }

    public @Nullable String play(@NotNull Player player, @NotNull String id) {
        if (!registry.emotes().containsKey(id)) return Lang.tr("That emote does not exist.");
        if (!hasAccess(player, id)) {
            boolean needsStore = registry.settings().access(id).usesRedeem() || !registry.categories().of(id).isEmpty();
            return needsStore && !store.loaded(player.getUniqueId()) ? Lang.tr("Learned emotes cannot be used right now.")
                : Lang.tr("You do not know that emote yet.");
        }
        var blocked = context(player, id);
        if (blocked != null) return blocked;
        var pref = store.pref(player.getUniqueId(), id);
        var options = EmoteOptions.builder();
        if (pref.view() != null) options.view(pref.view());
        if (pref.loop() != null) options.loop(pref.loop());
        if (pref.cancelOnMove() != null) options.cancelOnMove(pref.cancelOnMove());
        var error = registry.play(player, id, options.build(), "player");
        if (error != null) return Lang.tr("That emote cannot be done right now.");
        int cooldown = registry.settings().rules(id).cooldown();
        if (cooldown > 0) cooldowns.computeIfAbsent(player.getUniqueId(), k -> new ConcurrentHashMap<>()).put(id, System.currentTimeMillis() + cooldown * 1000L);
        return null;
    }

    public @NotNull ItemStack redeemItem(@NotNull String id, int amount) {
        return redeem.create(RedeemItems.Type.EMOTE, id, amount);
    }

    /** Adds or removes a permission node through LuckPerms' own command, only when the item asked for it and LuckPerms is present. */
    void permission(@NotNull UUID uuid, @NotNull String node, boolean grant, boolean enabled) {
        if (!enabled || Bukkit.getPluginManager().getPlugin("LuckPerms") == null) return;
        if (!node.matches("[A-Za-z0-9_.*-]+")) return;
        Sched.global(() -> Bukkit.dispatchCommand(Bukkit.getConsoleSender(),
            "lp user " + uuid + " permission " + (grant ? "set " + node + " true" : "unset " + node)));
    }

    /** Mirrors a grant or revoke into LuckPerms when the item of that emote asked for it. */
    public void syncPermission(@NotNull UUID uuid, @NotNull String emote, boolean grant) {
        permission(uuid, registry.settings().rules(emote).node(emote), grant, registry.settings().redeem(emote).syncPermission());
    }

    public void syncCategoryPermission(@NotNull UUID uuid, @NotNull String category, boolean grant) {
        var found = registry.categories().get(category);
        if (found != null) permission(uuid, found.node(), grant, found.redeem().syncPermission());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onCombat(EntityDamageByEntityEvent event) {
        long now = System.currentTimeMillis();
        var damager = event.getDamager() instanceof org.bukkit.entity.Projectile shot && shot.getShooter() instanceof org.bukkit.entity.Entity shooter
            ? shooter : event.getDamager();
        if (event.getEntity() instanceof Player victim) {
            combat.put(victim.getUniqueId(), now);
            stopForCombat(victim);
        }
        if (damager instanceof Player attacker) {
            combat.put(attacker.getUniqueId(), now);
            stopForCombat(attacker);
        }
    }

    /** An emote that may not be done in combat also ends when combat starts during it. */
    private void stopForCombat(@NotNull Player player) {
        var current = registry.current(player).orElse(null);
        if (current == null || !registry.settings().rules(current).blockCombat()) return;
        registry.stop(player, com.suebern.kinemote.emote.api.EmoteEndReason.DAMAGE);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        combat.remove(event.getPlayer().getUniqueId());
        cooldowns.remove(event.getPlayer().getUniqueId());
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onTrigger(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        if (event.getHand() != EquipmentSlot.HAND) return;
        var item = event.getItem();
        if (item == null || item.getType().isAir() || triggered.isEmpty() || redeem.isRedeemItem(item)) return;
        var marked = item.getItemMeta() == null ? null
            : item.getItemMeta().getPersistentDataContainer().get(triggerKey(), org.bukkit.persistence.PersistentDataType.STRING);
        var emote = marked != null && triggered.contains(marked) ? marked : triggers.get(ItemBridge.id(item).toLowerCase(Locale.ROOT));
        if (emote == null) return;
        event.setCancelled(true);
        var error = play(event.getPlayer(), emote);
        if (error != null) event.getPlayer().sendMessage(Component.text(error, EmoteMenu.OFF));
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onSwap(PlayerSwapHandItemsEvent event) {
        if (!event.getPlayer().isSneaking()) return;
        event.setCancelled(true);
        menu.openWheel(event.getPlayer());
    }

    /** The command that opens the player's menu, under its configured name and aliases. */
    static final class PlayerMenuCommand extends Command {
        private final EmotePlayers owner;
        private final EmoteRegistry registry;

        PlayerMenuCommand(@NotNull EmotePlayers owner, @NotNull EmoteRegistry registry, @NotNull List<String> aliases) {
            super("emotes", Lang.tr("Emotes"), "/emotes [category]", withShort(aliases));
            this.owner = owner;
            this.registry = registry;
        }

        private static @NotNull List<String> withShort(@NotNull List<String> aliases) {
            var all = new ArrayList<>(aliases);
            if (!all.contains("e")) all.add("e");
            return all;
        }

        private boolean mayConfigure(@NotNull CommandSender sender) {
            return registry.moments().configurable() || sender.hasPermission("kinemote.admin");
        }

        @Override
        public boolean execute(@NotNull CommandSender sender, @NotNull String label, @NotNull String[] args) {
            if (!(sender instanceof Player player)) return true;
            if (args.length > 0 && args[0].equalsIgnoreCase("config")) {
                if (!mayConfigure(sender)) {
                    player.sendMessage(net.kyori.adventure.text.Component.text(Lang.tr("This option is not available."), EmoteMenu.OFF));
                    return true;
                }
                registry.menu().config().open(player, false);
                return true;
            }
            if (args.length > 0 && args[0].equalsIgnoreCase("stop")) {
                registry.stop(player, EmoteEndReason.STOPPED);
                return true;
            }
            if (args.length > 0) {
                var category = registry.categories().byCommand(args[0]);
                if (category == null) category = registry.categories().get(args[0]);
                if (category != null) {
                    owner.menu.openCategory(player, category, 0);
                    return true;
                }
            }
            owner.menu.openList(player, 0, null);
            return true;
        }

        @Override
        public @NotNull List<String> tabComplete(@NotNull CommandSender sender, @NotNull String alias, @NotNull String[] args) {
            if (args.length != 1) return List.of();
            var prefix = args[0].toLowerCase(Locale.ROOT);
            var list = new ArrayList<String>();
            if ("stop".startsWith(prefix)) list.add("stop");
            if ("config".startsWith(prefix) && mayConfigure(sender)) list.add("config");
            for (var c : registry.categories().all()) if (c.id().startsWith(prefix)) list.add(c.id());
            return list;
        }
    }
}
