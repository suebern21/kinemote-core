package com.suebern.kinemote.emote;

import com.suebern.kinemote.emote.api.EmoteEndReason;
import com.suebern.kinemote.lang.Lang;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import static com.suebern.kinemote.emote.Gui.*;

/** The player's menus: groups, emote lists, per-emote preferences, the favorites wheel and the quick wheel. */
public final class PlayerEmoteMenu {
    /** Favorites in ring order: top, top-right, right, bottom-right, bottom, bottom-left, left, top-left. */
    private static final int[] FAVORITES = {13, 14, 23, 32, 31, 30, 21, 12};
    /** The quick wheel (27 slots) in the same ring order. */
    private static final int[] QUICK = {4, 6, 16, 24, 22, 20, 10, 2};
    private static final int QUICK_CENTRE = 13;

    private final Plugin plugin;
    private final EmoteRegistry registry;
    private final EmotePlayers players;
    private Gui gui;

    PlayerEmoteMenu(@NotNull Plugin plugin, @NotNull EmoteRegistry registry, @NotNull EmotePlayers players) {
        this.plugin = plugin;
        this.registry = registry;
        this.players = players;
    }

    void start() {
        gui = Gui.shared(plugin);
    }

    private @NotNull List<Category> visibleGroups() {
        var list = new ArrayList<Category>();
        for (var c : registry.categories().all()) if (c.visible()) list.add(c);
        return list;
    }

    private int total(@NotNull Category c) {
        int n = 0;
        for (var id : c.members()) if (registry.emotes().containsKey(id)) n++;
        return n;
    }

    private int owned(@NotNull Player player, @NotNull Category c) {
        int n = 0;
        for (var id : c.members()) if (registry.emotes().containsKey(id) && players.hasAccess(player, id)) n++;
        return n;
    }

    private @NotNull ItemStack emote(@NotNull String id, @Nullable Component... lore) {
        return raw(new ItemStack(EmoteMenu.kindIcon(registry.settings().of(id).kind())), EmoteMenu.pretty(id), lore);
    }

    private boolean momentsOpen(@NotNull Player player) {
        return registry.moments().configurable() || player.hasPermission("kinemote.admin");
    }

    private void use(@NotNull Player player, @NotNull String id) {
        player.closeInventory();
        var error = players.play(player, id);
        if (error != null) player.sendMessage(Component.text(error, EmoteMenu.OFF));
    }

    // ───────────────────────────── 5.1 groups ─────────────────────────────

    /** What /emotes opens: the groups, or the whole list when the server has no visible group. */
    public void openList(@NotNull Player player, int page, @Nullable String search) {
        if (search == null && !visibleGroups().isEmpty()) openHome(player, page);
        else openAll(player, page, search);
    }

    public void openHome(@NotNull Player player, int page) {
        var groups = visibleGroups();
        int known = players.available(player).size();
        var box = new Box();
        box.title = Lang.tr("Emotes");
        box.ids = groups.stream().map(Category::id).toList();
        box.label = id -> {
            var c = registry.categories().get(id);
            return c == null ? id : c.name();
        };
        box.page = page;
        box.header = btn(Material.NETHER_STAR, "Emotes", v("Unlocked", String.valueOf(known)));
        box.render = id -> {
            var c = registry.categories().get(id);
            if (c == null) return new ItemStack(Material.BARRIER);
            var icon = EmoteSettings.item(c.icon());
            return raw(icon == null ? new ItemStack(Material.CHEST) : icon, c.name(), v("Available", owned(player, c) + " / " + total(c)), a("Left-click: open"));
        };
        box.pick = (c, id) -> {
            var cat = registry.categories().get(id);
            if (cat != null) openCategory(c.player(), cat, 0);
        };
        if (known == 0) box.empty = new Extra(btn(Material.GRAY_DYE, "You have no emotes yet", d("Get emotes by playing or on the server")), null);
        box.tools.put(48, new Extra(btn(Material.AMETHYST_SHARD, "All", d("Every emote you have, without groups"), a("Left-click: open")), c -> openAll(c.player(), 0, null)));
        box.tools.put(49, new Extra(btn(Material.SUNFLOWER, "Favorites", d("Your wheel of 8 quick emotes"), a("Left-click: open")), c -> openFavorites(c.player())));
        if (momentsOpen(player)) box.tools.put(50, new Extra(btn(Material.BELL, "My moments", d("Choose what plays by itself"), a("Left-click: open")),
            c -> registry.menu().config().open(c.player(), true)));
        box.reopen = (p, s) -> openHome(player, p);
        gui.show(player, box);
    }

    // ───────────────────────────── 5.2 emote lists ─────────────────────────────

    private void openAll(@NotNull Player player, int page, @Nullable String search) {
        list(player, null, page, search, -1);
    }

    public void openCategory(@NotNull Player player, @NotNull Category category, int page) {
        list(player, category, page, null, -1);
    }

    /** A list of emotes: all of the player's, one group's, or (with {@code wheelSlot} ≥ 0) the choice of a favorite. */
    private void list(@NotNull Player player, @Nullable Category group, int page, @Nullable String search, int wheelSlot) {
        boolean pick = wheelSlot >= 0;
        var ids = new ArrayList<String>();
        if (group == null) ids.addAll(players.available(player));
        else for (var id : group.members()) {
            if (registry.emotes().containsKey(id) && (players.hasAccess(player, id) || group.showLocked())) ids.add(id);
        }
        ids.sort(String.CASE_INSENSITIVE_ORDER);
        var box = new Box();
        box.title = pick ? Lang.tr("Choose a favorite") : group == null ? Lang.tr("Emotes") : group.name();
        box.ids = ids;
        box.page = page;
        box.search = search;
        box.searchable = true;
        if (pick) box.back = c -> openFavorites(c.player());
        else if (!visibleGroups().isEmpty()) box.back = c -> openHome(c.player(), 0);
        var icon = group == null ? null : EmoteSettings.item(group.icon());
        box.header = group == null ? btn(pick ? Material.SUNFLOWER : Material.AMETHYST_SHARD, pick ? "Choose a favorite" : "All",
                v("Available", String.valueOf(ids.size())), pick ? d("Slot {0}", wheelSlot + 1) : null)
            : raw(icon == null ? new ItemStack(Material.CHEST) : icon, group.name(), v("Available", owned(player, group) + " / " + total(group)));
        box.render = id -> {
            if (!players.hasAccess(player, id)) return raw(new ItemStack(Material.GRAY_DYE), EmoteMenu.pretty(id), line("Locked", GREY), d("You do not have this emote yet"));
            if (pick) return emote(id, a("Left-click: put it here"));
            return emote(id, a("Left-click: use now"), a("Right-click: preferences"));
        };
        box.pick = (c, id) -> {
            if (!players.hasAccess(c.player(), id)) return;
            if (pick) {
                if (!players.store().available()) {
                    c.player().sendMessage(Component.text(Lang.tr("Your favorites cannot be saved right now."), EmoteMenu.OFF));
                    return;
                }
                players.store().setWheel(c.player().getUniqueId(), wheelSlot, id);
                openFavorites(c.player());
            } else if (c.left()) use(c.player(), id);
            else prefs(c.player(), id, p -> list(p, group, page, search, -1));
        };
        box.empty = new Extra(btn(Material.GRAY_DYE, "No emotes yet", d("You have no emotes in this list yet")), null);
        if (!pick) box.tools.put(49, new Extra(btn(Material.SUNFLOWER, "Favorites", d("Your wheel of 8 quick emotes"), a("Left-click: open")), c -> openFavorites(c.player())));
        box.reopen = (p, s) -> list(player, group, p, s, wheelSlot);
        gui.show(player, box);
    }

    // ───────────────────────────── 5.3 preferences ─────────────────────────────

    private static final EmoteSettings.View[] VIEWS = {null, EmoteSettings.View.FREE, EmoteSettings.View.THIRD, EmoteSettings.View.CINEMATIC, EmoteSettings.View.BEHIND};
    private static final EmoteSettings.Loop[] LOOPS = {null, EmoteSettings.Loop.LOOP, EmoteSettings.Loop.ONCE};
    private static final Boolean[] MOVES = {null, Boolean.TRUE, Boolean.FALSE};

    private static <T> T step(@NotNull T[] values, @Nullable T now, boolean forward) {
        int at = 0;
        for (int i = 0; i < values.length; i++) if (java.util.Objects.equals(values[i], now)) at = i;
        return values[Math.floorMod(at + (forward ? 1 : -1), values.length)];
    }

    private static <T> int index(@NotNull T[] values, @Nullable T now) {
        for (int i = 0; i < values.length; i++) if (java.util.Objects.equals(values[i], now)) return i;
        return 0;
    }

    private void prefs(@NotNull Player player, @NotNull String id, @NotNull Consumer<Player> back) {
        var uuid = player.getUniqueId();
        var p = players.store().pref(uuid, id);
        var page = gui.page(27, Lang.tr("Preferences"));
        page.set(0, back(), c -> back.accept(c.player()));
        page.set(4, emote(id, a("Left-click: use now")), c -> use(c.player(), id));
        Consumer<EmoteStore.Pref> save = next -> {
            if (!players.store().available()) {
                player.sendMessage(Component.text(Lang.tr("Your preferences cannot be saved right now."), EmoteMenu.OFF));
                return;
            }
            players.store().setPref(uuid, id, next);
            prefs(player, id, back);
        };
        if (!p.empty()) page.set(8, btn(Material.BARRIER, "Default", d("Forgets your preferences for this emote"), a("Double-click: reset")), c -> {
            if (gui.confirmed(c.player(), "prefs:" + id)) save.accept(EmoteStore.Pref.NONE);
        });
        page.set(12, dial(Material.SUNFLOWER, "Repeat", null, index(LOOPS, p.loop()), "Default", "Loop", "Only once"),
            c -> save.accept(new EmoteStore.Pref(p.view(), step(LOOPS, p.loop(), c.left()), p.cancelOnMove())));
        page.set(14, dial(Material.LEATHER_BOOTS, "Stop when walking", null, index(MOVES, p.cancelOnMove()), "Default", "Yes", "No"),
            c -> save.accept(new EmoteStore.Pref(p.view(), p.loop(), step(MOVES, p.cancelOnMove(), c.left()))));
        gui.open(player, page);
    }

    // ───────────────────────────── 5.4 favorites ─────────────────────────────

    private @Nullable String favorite(@NotNull Player player, int slot) {
        var id = players.store().wheel(player.getUniqueId(), slot);
        return id != null && registry.emotes().containsKey(id) && players.canUse(player, id) ? id : null;
    }

    private void openFavorites(@NotNull Player player) {
        var page = gui.page(45, Lang.tr("Favorites"));
        page.set(0, back(), c -> openList(c.player(), 0, null));
        int used = 0;
        for (int i = 0; i < FAVORITES.length; i++) {
            int slot = i;
            var id = favorite(player, i);
            if (id == null) {
                page.set(FAVORITES[i], null, c -> list(c.player(), null, 0, null, slot));
                continue;
            }
            used++;
            page.set(FAVORITES[i], emote(id, d("Slot {0}", i + 1), a("Left-click: change emote"), a("Right-click: remove")), c -> {
                if (c.left()) list(c.player(), null, 0, null, slot);
                else {
                    players.store().setWheel(c.player().getUniqueId(), slot, null);
                    openFavorites(c.player());
                }
            });
        }
        page.set(4, btn(Material.SUNFLOWER, "Favorites", d("Press F while sneaking to open the quick wheel")));
        if (used == 0) page.set(22, btn(Material.LIME_WOOL, "Your wheel", d("Click any empty slot around"), d("to add a favorite")));
        else {
            page.set(22, btn(Material.NETHER_STAR, "Your wheel", v("Used", used + " / 8")));
            page.set(8, btn(Material.BARRIER, "Empty the wheel", danger("Removes all 8 favorites"), a("Double-click: empty")), c -> {
                if (!gui.confirmed(c.player(), "wheel")) return;
                for (int i = 0; i < FAVORITES.length; i++) players.store().setWheel(c.player().getUniqueId(), i, null);
                openFavorites(c.player());
            });
        }
        gui.open(player, page);
    }

    // ───────────────────────────── quick wheel ─────────────────────────────

    /** The wheel that opens with sneak + swap hands: one click plays a favorite, the centre stops the emote. */
    public void openWheel(@NotNull Player player) {
        var page = gui.page(27, Lang.tr("Favorites"));
        for (int i = 0; i < QUICK.length; i++) {
            var id = favorite(player, i);
            if (id == null) page.set(QUICK[i], null, c -> openFavorites(c.player()));
            else page.set(QUICK[i], emote(id, a("Left-click: use now")), c -> use(c.player(), id));
        }
        page.set(QUICK_CENTRE, btn(Material.BARRIER, "Stop the emote", a("Left-click: stop")), c -> {
            c.player().closeInventory();
            registry.stop(c.player(), EmoteEndReason.STOPPED);
        });
        gui.open(player, page);
    }
}
