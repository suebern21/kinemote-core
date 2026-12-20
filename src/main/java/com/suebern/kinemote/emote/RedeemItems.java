package com.suebern.kinemote.emote;

import com.suebern.kinemote.lang.Lang;
import com.suebern.kinemote.sched.Sched;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

/**
 * The items that teach an emote, a whole pack or a random emote of a pack. Every item is sealed with two hidden tags, its
 * type and its target, so the same stone can teach fifty different emotes and an ordinary stone teaches nothing.
 */
public final class RedeemItems implements Listener {
    public enum Type {
        EMOTE, CATEGORY, MYSTERY;

        static @Nullable Type of(@Nullable String key) {
            if (key == null) return null;
            for (var t : values()) if (t.name().equalsIgnoreCase(key)) return t;
            return null;
        }
    }

    private static final Material[] LOOKS = {
        Material.AMETHYST_SHARD, Material.ECHO_SHARD, Material.PRISMARINE_SHARD, Material.NAUTILUS_SHELL,
        Material.GLOW_INK_SAC, Material.FEATHER, Material.RABBIT_FOOT, Material.HONEYCOMB
    };

    private final Plugin plugin;
    private final EmoteRegistry registry;
    private final EmotePlayers players;
    private final NamespacedKey typeKey, targetKey, legacyKey;
    private final Set<UUID> busy = ConcurrentHashMap.newKeySet();

    RedeemItems(@NotNull Plugin plugin, @NotNull EmoteRegistry registry, @NotNull EmotePlayers players) {
        this.plugin = plugin;
        this.registry = registry;
        this.players = players;
        this.typeKey = new NamespacedKey(plugin, "redeem_type");
        this.targetKey = new NamespacedKey(plugin, "target_id");
        this.legacyKey = new NamespacedKey(plugin, "redeem_emote");
    }

    void start() {
        Bukkit.getPluginManager().registerEvents(this, plugin);
    }

    public @NotNull RedeemLook look(@NotNull Type type, @NotNull String target) {
        var categories = registry.categories();
        return switch (type) {
            case EMOTE -> registry.settings().redeem(target);
            case CATEGORY -> {
                var c = categories.get(target);
                yield c == null ? RedeemLook.DEFAULT : c.redeem();
            }
            case MYSTERY -> {
                var c = categories.get(target);
                yield c == null ? RedeemLook.DEFAULT : c.mystery();
            }
        };
    }

    public @NotNull String title(@NotNull Type type, @NotNull String target) {
        return switch (type) {
            case EMOTE -> EmoteMenu.pretty(target);
            case CATEGORY, MYSTERY -> {
                var c = registry.categories().get(target);
                yield c == null ? target : c.name();
            }
        };
    }

    public @NotNull ItemStack create(@NotNull Type type, @NotNull String target, int amount) {
        var look = look(type, target);
        ItemStack item = look.item() != null ? ItemBridge.build(look.item()) : null;
        if (item == null) {
            item = new ItemStack(switch (type) {
                case EMOTE -> LOOKS[Math.floorMod(target.hashCode(), LOOKS.length)];
                case CATEGORY -> Material.AMETHYST_CLUSTER;
                case MYSTERY -> Material.ENDER_EYE;
            });
        }
        item.setAmount(Math.clamp(amount, 1, 64));
        var title = title(type, target);
        item.editMeta(meta -> {
            Component name = look.name() != null ? Lang.parse(look.name()) : Component.text(switch (type) {
                case EMOTE -> Lang.tr("Emote: {0}", title);
                case CATEGORY -> Lang.tr("Bundle: {0}", title);
                case MYSTERY -> Lang.tr("Random Emote: {0}", title);
            }, EmoteMenu.NAME);
            meta.displayName(name.decoration(TextDecoration.ITALIC, false));
            var lore = new ArrayList<Component>();
            if (!look.lore().isEmpty()) {
                for (var line : look.lore()) lore.add(Lang.parse(line).decoration(TextDecoration.ITALIC, false));
            } else {
                switch (type) {
                    case EMOTE -> {
                        lore.add(EmoteMenu.lore("Unlocks a new emote"));
                        lore.add(EmoteMenu.lore("when used"));
                    }
                    case CATEGORY -> {
                        lore.add(EmoteMenu.lore("Unlocks every emote of a bundle"));
                        lore.add(EmoteMenu.lore("when used"));
                    }
                    case MYSTERY -> {
                        lore.add(EmoteMenu.lore("Unlocks one random emote"));
                        lore.add(EmoteMenu.lore("that you do not have yet"));
                    }
                }
            }
            meta.lore(lore);
            meta.setEnchantmentGlintOverride(look.glint());
            meta.addItemFlags(ItemFlag.values());
            var data = meta.getPersistentDataContainer();
            data.set(typeKey, PersistentDataType.STRING, type.name().toLowerCase(Locale.ROOT));
            data.set(targetKey, PersistentDataType.STRING, target);
        });
        return item;
    }

    /** Gives the item, dropping what does not fit at the player's feet so nothing is ever lost. */
    public void give(@NotNull Player player, @NotNull ItemStack item) {
        var rest = player.getInventory().addItem(item);
        if (!rest.isEmpty()) {
            rest.values().forEach(left -> player.getWorld().dropItemNaturally(player.getLocation(), left));
            player.sendMessage(Component.text(Lang.tr("Your inventory is full: the item fell at your feet."), EmoteMenu.OFF));
        }
    }

    private record Sealed(@NotNull Type type, @NotNull String target) {
    }

    /** True for an item that unlocks something when used; such items never start an emote as a trigger. */
    public boolean isRedeemItem(@Nullable ItemStack item) {
        return read(item) != null;
    }

    private @Nullable Sealed read(@Nullable ItemStack item) {
        if (item == null || !item.hasItemMeta()) return null;
        var data = item.getItemMeta().getPersistentDataContainer();
        var type = Type.of(data.get(typeKey, PersistentDataType.STRING));
        var target = data.get(targetKey, PersistentDataType.STRING);
        if (type != null && target != null) return new Sealed(type, target);
        var legacy = data.get(legacyKey, PersistentDataType.STRING);
        return legacy == null ? null : new Sealed(Type.EMOTE, legacy);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onUse(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        var sealed = read(event.getItem());
        if (sealed == null) return;
        event.setCancelled(true);
        var player = event.getPlayer();
        var hand = event.getHand() == EquipmentSlot.OFF_HAND ? EquipmentSlot.OFF_HAND : EquipmentSlot.HAND;
        var store = players.store();
        if (!store.available() || !store.loaded(player.getUniqueId())) {
            say(player, "This item cannot be used right now.", EmoteMenu.OFF);
            return;
        }
        if (!busy.add(player.getUniqueId())) return;
        var announced = new com.suebern.kinemote.emote.api.EmoteRedeemEvent(player,
            com.suebern.kinemote.emote.api.EmoteRedeemEvent.Type.valueOf(sealed.type().name()), sealed.target());
        Bukkit.getPluginManager().callEvent(announced);
        if (announced.isCancelled()) {
            busy.remove(player.getUniqueId());
            return;
        }
        try {
            switch (sealed.type()) {
                case EMOTE -> useEmote(player, hand, event.getItem(), sealed.target());
                case CATEGORY -> useCategory(player, hand, event.getItem(), sealed.target());
                case MYSTERY -> useMystery(player, hand, event.getItem(), sealed.target());
            }
        } finally {
            Sched.entityLater(player, () -> busy.remove(player.getUniqueId()), 2L);
        }
    }

    private void say(@NotNull Player player, @NotNull String english, @NotNull net.kyori.adventure.text.format.TextColor color, Object... args) {
        player.sendMessage(Component.text(Lang.tr(english, args), color));
    }

    private void useEmote(@NotNull Player player, @NotNull EquipmentSlot hand, @NotNull ItemStack item, @NotNull String id) {
        if (!registry.emotes().containsKey(id)) {
            say(player, "This item no longer works: its emote was removed.", EmoteMenu.OFF);
            return;
        }
        if (players.store().owns(player, id)) {
            say(player, "You already have that emote.", EmoteMenu.OFF);
            return;
        }
        var look = registry.settings().redeem(id);
        var taken = take(player, hand, item, look.consumable());
        if (taken == null) return;
        var uuid = player.getUniqueId();
        players.store().grant(uuid, id, "redeem").whenComplete((added, error) -> Sched.entity(player, () -> {
            if (error != null || !Boolean.TRUE.equals(added)) {
                refund(player, taken, look.consumable());
                say(player, error != null ? "The item could not be used; it is back in your inventory." : "You already have that emote.", EmoteMenu.OFF);
                return;
            }
            players.permission(uuid, registry.settings().rules(id).node(id), true, look.syncPermission());
            say(player, "You unlocked a new emote: {0}.", EmoteMenu.ON, EmoteMenu.pretty(id));
            registry.play(player, id, showOptions(look), "redeem");
        }));
    }

    private void useCategory(@NotNull Player player, @NotNull EquipmentSlot hand, @NotNull ItemStack item, @NotNull String categoryId) {
        var category = registry.categories().get(categoryId);
        if (category == null) {
            say(player, "This bundle no longer exists.", EmoteMenu.OFF);
            return;
        }
        var store = players.store();
        var missing = new ArrayList<String>();
        for (var emote : category.members()) if (registry.emotes().containsKey(emote) && !players.hasAccess(player, emote)) missing.add(emote);
        if (store.ownsCategory(player, categoryId) || missing.isEmpty()) {
            say(player, "You already have every emote of this bundle.", EmoteMenu.OFF);
            return;
        }
        var look = category.redeem();
        var taken = take(player, hand, item, look.consumable());
        if (taken == null) return;
        var uuid = player.getUniqueId();
        store.grantCategory(uuid, categoryId, "redeem").whenComplete((added, error) -> Sched.entity(player, () -> {
            if (error != null || !Boolean.TRUE.equals(added)) {
                refund(player, taken, look.consumable());
                say(player, error != null ? "The item could not be used; it is back in your inventory." : "You already have every emote of this bundle.", EmoteMenu.OFF);
                return;
            }
            players.permission(uuid, category.node(), true, look.syncPermission());
            say(player, "You unlocked {0} emotes from {1}:", EmoteMenu.ON, missing.size(), category.name());
            for (int i = 0; i < Math.min(8, missing.size()); i++) player.sendMessage(Component.text(" · " + EmoteMenu.pretty(missing.get(i)), EmoteMenu.VALUE));
            if (missing.size() > 8) player.sendMessage(Component.text(Lang.tr("… and {0} more.", missing.size() - 8), EmoteMenu.OFF));
        }));
    }

    private void useMystery(@NotNull Player player, @NotNull EquipmentSlot hand, @NotNull ItemStack item, @NotNull String categoryId) {
        var category = registry.categories().get(categoryId);
        if (category == null) {
            say(player, "This bundle no longer exists.", EmoteMenu.OFF);
            return;
        }
        var pool = new ArrayList<String>();
        for (var emote : category.members()) if (registry.emotes().containsKey(emote) && !players.hasAccess(player, emote)) pool.add(emote);
        if (pool.isEmpty()) {
            say(player, "You already have every emote of this bundle.", EmoteMenu.OFF);
            return;
        }
        var look = category.mystery();
        var taken = take(player, hand, item, look.consumable());
        if (taken == null) return;
        var chosen = pool.get(ThreadLocalRandom.current().nextInt(pool.size()));
        var uuid = player.getUniqueId();
        players.store().grant(uuid, chosen, "mystery").whenComplete((added, error) -> Sched.entity(player, () -> {
            if (error != null || !Boolean.TRUE.equals(added)) {
                refund(player, taken, look.consumable());
                say(player, "The item could not be used; it is back in your inventory.", EmoteMenu.OFF);
                return;
            }
            players.permission(uuid, registry.settings().rules(chosen).node(chosen), true, look.syncPermission());
            say(player, "You unlocked a random emote: {0}.", EmoteMenu.ON, EmoteMenu.pretty(chosen));
            registry.play(player, chosen, showOptions(look), "redeem");
        }));
    }

    /** Spot of the showcase: in front of the player, a little above the head height, looking back at them. */
    private static final EmoteSettings.Spot SHOWCASE = new EmoteSettings.Spot(0, 1.5, 3.4, 180F, 12F);

    /** How the emote is shown right after unlocking it, as the redeem item asks. */
    static @NotNull com.suebern.kinemote.emote.api.EmoteOptions showOptions(@NotNull RedeemLook look) {
        var view = look.view() == null ? "showcase" : look.view();
        var b = com.suebern.kinemote.emote.api.EmoteOptions.builder();
        switch (view) {
            case "emote" -> {
                return com.suebern.kinemote.emote.api.EmoteOptions.NONE;
            }
            case "free" -> b.view(EmoteSettings.View.FREE);
            case "third" -> b.view(EmoteSettings.View.THIRD);
            case "cinematic" -> b.view(EmoteSettings.View.CINEMATIC);
            case "behind" -> b.view(EmoteSettings.View.BEHIND);
            default -> b.view(EmoteSettings.View.THIRD).spot(SHOWCASE);
        }
        return b.build();
    }

    /** Removes one item from the hand before the database is touched, so a double click can never use it twice. */
    private @Nullable ItemStack take(@NotNull Player player, @NotNull EquipmentSlot hand, @NotNull ItemStack item, boolean consume) {
        var one = item.clone();
        one.setAmount(1);
        if (!consume) return one;
        var inHand = player.getInventory().getItem(hand);
        if (!inHand.isSimilar(one)) return null;
        inHand.setAmount(inHand.getAmount() - 1);
        player.getInventory().setItem(hand, inHand.getAmount() <= 0 ? null : inHand);
        return one;
    }

    private void refund(@NotNull Player player, @NotNull ItemStack one, boolean consumed) {
        if (consumed) give(player, one);
    }
}
