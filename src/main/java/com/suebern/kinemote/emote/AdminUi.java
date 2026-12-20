package com.suebern.kinemote.emote;

import com.suebern.kinemote.emote.api.EmoteOptions;
import com.suebern.kinemote.lang.Lang;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.UnaryOperator;

import static com.suebern.kinemote.emote.Gui.*;

/** The admin screens: home, groups, the emote catalog and the settings hub. The five setting menus live in {@link AdminPillars}. */
final class AdminUi {
    static final EmoteSettings.Pillar[] PILLARS = EmoteSettings.Pillar.values();

    private final Plugin plugin;
    private final EmoteRegistry registry;
    final Gui gui;
    private final AdminPillars pillars;
    private final MomentsUi moments;

    AdminUi(@NotNull Plugin plugin, @NotNull EmoteRegistry registry, @NotNull Gui gui, @NotNull Moments model) {
        this.plugin = plugin;
        this.registry = registry;
        this.gui = gui;
        this.moments = new MomentsUi(registry, gui, model, this);
        this.pillars = new AdminPillars(registry, gui, this);
    }

    @NotNull MomentsUi moments() {
        return moments;
    }

    // ───────────────────────────── shared pieces ─────────────────────────────

    @NotNull Extra resetButton(@NotNull String key, @NotNull String what, @NotNull Runnable reset, @NotNull Runnable reopen) {
        return new Extra(btn(Material.BARRIER, "Reset", d(what), danger("Goes back to what it inherits"), a("Double-click: reset")), c -> {
            if (!gui.confirmed(c.player(), key)) return;
            reset.run();
            registry.players().refresh();
            reopen.run();
        });
    }

    @NotNull String nameOf(@NotNull EmoteSettings.Target t) {
        return switch (t.scope()) {
            case GLOBAL -> Lang.tr("Global");
            case CATEGORY -> {
                var c = registry.categories().get(t.id());
                yield c == null ? t.id() : c.name();
            }
            case EMOTE -> EmoteMenu.pretty(t.id());
        };
    }

    @NotNull ItemStack groupIcon(@Nullable Category cat) {
        var icon = cat == null ? null : EmoteSettings.item(cat.icon());
        return icon == null ? new ItemStack(Material.CHEST) : icon;
    }

    private @NotNull Component badgeOf(@NotNull String id) {
        var t = EmoteSettings.Target.emote(id);
        boolean custom = false, group = false;
        for (var p : PILLARS) {
            var o = registry.settings().origin(t, p);
            custom |= o == EmoteSettings.Origin.CUSTOM;
            group |= o == EmoteSettings.Origin.CATEGORY;
        }
        return badge(custom ? EmoteSettings.Origin.CUSTOM : group ? EmoteSettings.Origin.CATEGORY : EmoteSettings.Origin.GLOBAL);
    }

    @NotNull ItemStack emoteItem(@NotNull String id, @Nullable Component... extra) {
        var known = registry.emotes().containsKey(id);
        var settings = registry.settings().of(id);
        var lore = new ArrayList<Component>();
        if (!known) lore.add(danger("This emote no longer exists"));
        else {
            lore.add(v("Type", EmoteMenu.kindName(settings.kind())));
            lore.add(v("Access", EmoteMenu.accessName(registry.settings().access(id))));
            lore.add(badgeOf(id));
        }
        if (extra != null) for (var line : extra) if (line != null) lore.add(line);
        return raw(new ItemStack(known ? EmoteMenu.kindIcon(settings.kind()) : Material.BARRIER), EmoteMenu.pretty(id), lore.toArray(Component[]::new));
    }

    void updateSettings(@NotNull EmoteSettings.Target t, @NotNull UnaryOperator<EmoteSettings.Settings> change) {
        registry.settings().set(t, change.apply(registry.settings().of(t)));
        registry.players().refresh();
    }

    void updateRules(@NotNull EmoteSettings.Target t, @NotNull UnaryOperator<EmoteRules> change) {
        registry.settings().setRules(t, change.apply(registry.settings().rules(t)));
        registry.players().refresh();
    }

    void preview(@NotNull Player player, @NotNull String id) {
        player.closeInventory();
        var error = registry.play(player, id, EmoteOptions.builder().build(), "menu");
        if (error != null) player.sendMessage(Component.text(error, EmoteMenu.OFF));
    }

    // ───────────────────────────── 4.1 home ─────────────────────────────

    void openHome(@NotNull Player player) {
        var page = gui.page(27, Lang.tr("Kinemote"));
        page.set(4, btn(Material.NETHER_STAR, "Kinemote",
            v("Emotes", String.valueOf(registry.emotes().size())),
            v("Groups", String.valueOf(registry.categories().all().size())),
            v("File errors", String.valueOf(registry.broken().size())),
            v("Database", Lang.tr(registry.players().store().available() ? "ready" : "off"))));
        page.set(10, btn(Material.CHEST, "Groups", d("Organize emotes into groups"), d("and share settings between them"), a("Left-click: open")),
            c -> openGroups(c.player(), 0));
        page.set(12, btn(Material.AMETHYST_SHARD, "Emotes", d("The full list, to set up"), d("each emote one by one"), a("Left-click: open")),
            c -> openCatalog(c.player(), new Catalog(null, false, 0, null)));
        page.set(14, btn(Material.BOOKSHELF, "Global", d("Base settings every emote uses"), a("Left-click: open")),
            c -> openHub(c.player(), EmoteSettings.Target.GLOBAL));
        page.set(16, btn(Material.BELL, "Moments", d("Emotes that play by themselves"), d("on join, quit, death or AFK"), a("Left-click: open")),
            c -> moments.openMoments(c.player()));
        page.set(22, btn(Material.CLOCK, "Reload", d("Reads emotes and settings again"), v("File errors", String.valueOf(registry.broken().size())),
            a("Left-click: reload"), a("Right-click: see errors")), c -> {
            if (c.left()) reload(c.player());
            else listBroken(c.player());
        });
        gui.open(player, page);
    }

    private void reload(@NotNull Player player) {
        plugin.reloadConfig();
        Lang.load(plugin.getConfig().getString("language", "en"), plugin.getDataFolder(), plugin.getLogger());
        registry.stopAll();
        registry.reload();
        registry.moments().reload();
        player.sendMessage(Component.text(registry.broken().isEmpty() ? Lang.tr("Done. Emotes: {0}.", registry.emotes().size())
            : Lang.tr("Done. Emotes: {0}, with errors: {1}.", registry.emotes().size(), registry.broken().size()), EmoteMenu.ON));
        openHome(player);
    }

    private void listBroken(@NotNull Player player) {
        var broken = registry.broken();
        if (broken.isEmpty()) {
            player.sendMessage(Component.text(Lang.tr("There are no broken files."), EmoteMenu.ON));
            return;
        }
        player.sendMessage(Component.text(Lang.tr("Broken files: {0}", broken.size()), EmoteMenu.OFF));
        for (int i = 0; i < Math.min(15, broken.size()); i++) player.sendMessage(Component.text(" · " + broken.get(i), EmoteMenu.VALUE));
    }

    // ───────────────────────────── 4.2 groups ─────────────────────────────

    private void createGroup(@NotNull Player player, int page) {
        gui.ask(player, "Group name", text -> {
            if (registry.categories().create(text) == null) player.sendMessage(Component.text(Lang.tr("A group with that name already exists."), EmoteMenu.OFF));
        }, () -> openGroups(player, page));
    }

    void openGroups(@NotNull Player player, int page) {
        var all = registry.categories().all();
        var box = new Box();
        box.title = Lang.tr("Groups");
        box.ids = all.stream().map(Category::id).toList();
        box.label = id -> {
            var c = registry.categories().get(id);
            return c == null ? id : c.name();
        };
        box.page = page;
        box.back = c -> openHome(c.player());
        box.header = btn(Material.CHEST, "Groups", v("Total", String.valueOf(all.size())), d("Group emotes and, if you want,"), d("share settings between them"));
        box.render = id -> {
            var cat = registry.categories().get(id);
            if (cat == null) return new ItemStack(Material.BARRIER);
            return raw(groupIcon(cat), cat.name(), v("Emotes", String.valueOf(cat.members().size())),
                cat.rulesEnabled() ? line("◆ Shares its settings", GROUP) : d("Collection only"),
                cat.visible() ? null : danger("Hidden from players"), a("Left-click: open"), a("Right-click: settings"));
        };
        box.pick = (c, id) -> {
            if (c.left()) openGroup(c.player(), id, 0, null);
            else openGroupSettings(c.player(), id);
        };
        box.empty = new Extra(btn(Material.LIME_WOOL, "Create group", d("There are no groups yet."), d("Create the first one."), a("Left-click: type a name")),
            c -> createGroup(c.player(), 0));
        if (!all.isEmpty()) box.tools.put(49, new Extra(btn(Material.LIME_WOOL, "Create group", d("Add a new group of emotes"), a("Left-click: type a name")),
            c -> createGroup(c.player(), page)));
        box.reopen = (p, s) -> openGroups(player, p);
        gui.show(player, box);
    }

    // ───────────────────────────── 4.3 inside a group ─────────────────────────────

    void openGroup(@NotNull Player player, @NotNull String id, int page, @Nullable String search) {
        var cat = registry.categories().get(id);
        if (cat == null) {
            openGroups(player, 0);
            return;
        }
        var members = cat.members();
        var box = new Box();
        box.title = cat.name();
        box.ids = members;
        box.page = page;
        box.search = search;
        box.searchable = true;
        box.back = c -> openGroups(c.player(), 0);
        box.header = raw(groupIcon(cat), cat.name(), v("Emotes", String.valueOf(members.size())));
        box.reset = new Extra(btn(Material.BARRIER, "Delete group", d("The emotes are not deleted,"), d("only the group"), danger("It cannot be undone"),
            a("Double-click: delete")), c -> {
            if (!gui.confirmed(c.player(), "delete:" + id)) return;
            registry.categories().delete(id);
            registry.players().refresh();
            openGroups(c.player(), 0);
        });
        box.render = e -> emoteItem(e, a("Left-click: set up"), a("Right-click: try it"));
        box.pick = (c, e) -> {
            if (c.left()) openHub(c.player(), EmoteSettings.Target.emote(e));
            else preview(c.player(), e);
        };
        box.empty = new Extra(btn(Material.LIME_WOOL, "Add emotes", d("This group is empty"), a("Left-click: choose emotes")), c -> openPicker(c.player(), id, 0, null));
        if (!members.isEmpty()) box.tools.put(47, new Extra(btn(Material.LIME_WOOL, "Add or remove", d("Choose which emotes are in the group"),
            a("Left-click: open")), c -> openPicker(c.player(), id, 0, null)));
        box.tools.put(48, new Extra(btn(Material.WRITABLE_BOOK, "Settings", d("Name, icon, order, visibility"), d("and command of the group"), a("Left-click: open")),
            c -> openGroupSettings(c.player(), id)));
        box.tools.put(50, new Extra(btn(Material.SPYGLASS, "Group rules", d("Camera, timing, body and access"), d("that the group shares"),
            badge(cat.rulesEnabled() ? EmoteSettings.Origin.CATEGORY : EmoteSettings.Origin.GLOBAL), a("Left-click: open")),
            c -> openHub(c.player(), EmoteSettings.Target.category(id))));
        box.tools.put(51, new Extra(btn(Material.AMETHYST_SHARD, "Redeemable", d("An item that unlocks this group"), d("or one random emote of it"), a("Left-click: open")),
            c -> pillars.openRedeem(c.player(), EmoteSettings.Target.category(id), "")));
        box.reopen = (p, s) -> openGroup(player, id, p, s);
        gui.show(player, box);
    }

    // ───────────────────────────── 4.4 emote picker of a group ─────────────────────────────

    private void openPicker(@NotNull Player player, @NotNull String id, int page, @Nullable String search) {
        var cat = registry.categories().get(id);
        if (cat == null) {
            openGroups(player, 0);
            return;
        }
        var box = new Box();
        box.title = Lang.tr("Choose emotes");
        var ids = new ArrayList<>(registry.emotes().keySet());
        ids.sort(String.CASE_INSENSITIVE_ORDER);
        box.ids = ids;
        box.page = page;
        box.search = search;
        box.searchable = true;
        box.counter = true;
        box.back = c -> openGroup(c.player(), id, 0, null);
        box.header = btn(Material.LIME_WOOL, "Choose emotes", d("Click each emote to add it"), d("or take it out"), v("In this group", String.valueOf(cat.members().size())));
        box.render = e -> {
            boolean in = cat.members().contains(e);
            return glow(emoteItem(e, in ? line("✓ In this group", GREEN) : null, a(in ? "Left-click: take out" : "Left-click: add")), in);
        };
        box.pick = (c, e) -> {
            if (cat.members().contains(e)) registry.categories().removeMember(cat, e);
            else registry.categories().addMember(cat, e);
            registry.players().refresh();
            openPicker(c.player(), id, page, search);
        };
        box.empty = new Extra(btn(Material.BARRIER, "No emotes", d("There are no emote files loaded")), null);
        box.reopen = (p, s) -> openPicker(player, id, p, s);
        gui.show(player, box);
    }

    // ───────────────────────────── 4.5 group settings ─────────────────────────────

    void openGroupSettings(@NotNull Player player, @NotNull String id) {
        var cat = registry.categories().get(id);
        if (cat == null) {
            openGroups(player, 0);
            return;
        }
        var categories = registry.categories();
        var out = gui.page(36, Lang.tr("Settings"));
        out.set(0, back(), c -> openGroup(c.player(), id, 0, null));
        out.set(4, raw(groupIcon(cat), cat.name(), v("Emotes", String.valueOf(cat.members().size()))));
        out.set(8, btn(Material.BARRIER, "Delete group", d("The emotes are not deleted"), danger("It cannot be undone"), a("Double-click: delete")), c -> {
            if (!gui.confirmed(c.player(), "delete:" + id)) return;
            categories.delete(id);
            registry.players().refresh();
            openGroups(c.player(), 0);
        });
        Runnable again = () -> openGroupSettings(player, id);
        out.set(10, btn(Material.NAME_TAG, "Name", v("Now", cat.name()), d("The name players see"), a("Left-click: change")), c ->
            gui.ask(c.player(), "Name", text -> categories.update(cat, x -> x.name = text), again));
        out.set(11, btn(Material.ITEM_FRAME, "Icon", v("Now", cat.icon()), a("Left-click with an item in hand: use it"), a("Right-click: default")), c -> {
            var held = c.left() ? c.held() : null;
            if (c.left() && held == null) c.player().sendMessage(Component.text(Lang.tr("Hold the item first."), EmoteMenu.OFF));
            else categories.update(cat, x -> x.icon = c.left() ? EmoteSettings.id(held) : "minecraft:chest");
            again.run();
        });
        out.set(12, btn(Material.FEATHER, "Position", v("Now", String.valueOf(cat.order() + 1)), d("Order in the players' menu"), a("Left-click: move up"), a("Right-click: move down")), c -> {
            categories.move(cat, c.left() ? -1 : 1);
            again.run();
        });
        out.set(14, toggle(cat.visible(), "Visible in /emotes", d("Hide it while you prepare it,"), d("or if it only opens by command"), a("Left-click: switch")), c -> {
            categories.update(cat, x -> x.visible = !x.visible);
            registry.players().refresh();
            again.run();
        });
        out.set(15, toggle(cat.showLocked(), "Show locked", d("Players also see the emotes"), d("they do not have yet"), a("Left-click: switch")), c -> {
            categories.update(cat, x -> x.showLocked = !x.showLocked);
            registry.players().refresh();
            again.run();
        });
        out.set(16, btn(Material.OAK_SIGN, "Direct command", v("Now", cat.command() == null ? Lang.tr("none") : "/" + cat.command()), d("Opens this group directly"),
            a("Left-click: set"), a("Right-click: remove")), c -> {
            if (c.left()) {
                gui.ask(c.player(), "Command", text -> {
                    categories.update(cat, x -> x.command = EmoteRegistry.slug(text));
                    registry.players().refresh();
                }, again);
                return;
            }
            categories.update(cat, x -> x.command = null);
            registry.players().refresh();
            again.run();
        });
        out.set(20, toggle(cat.rulesEnabled(), "Share settings", d("On: its emotes use the group's settings"), d("before the global ones."), d("Off: it only groups them."),
            a("Left-click: switch")), c -> {
            categories.update(cat, x -> x.rulesEnabled = !x.rulesEnabled);
            registry.players().refresh();
            again.run();
        });
        out.set(22, toggle(cat.autoApply(), "Apply to new ones", d("Emotes added later also follow"), d("the group's settings"), a("Left-click: switch")), c -> {
            categories.update(cat, x -> x.autoApply = !x.autoApply);
            again.run();
        });
        out.set(24, btn(Material.WATER_BUCKET, "Make all equal", d("Removes the manual changes of every"), d("member so they match the group"),
            danger("Members lose their own settings"), a("Double-click: apply")), c -> {
            if (!gui.confirmed(c.player(), "sync:" + id)) return;
            registry.settings().syncMembers(cat);
            registry.players().refresh();
            again.run();
        });
        gui.open(player, out);
    }

    // ───────────────────────────── 4.6 catalog ─────────────────────────────

    record Catalog(@Nullable EmoteSettings.Kind kind, boolean customOnly, int page, @Nullable String search) {
    }

    private boolean isCustom(@NotNull String id) {
        for (var p : PILLARS) if (registry.settings().origin(EmoteSettings.Target.emote(id), p) == EmoteSettings.Origin.CUSTOM) return true;
        return false;
    }

    void openCatalog(@NotNull Player player, @NotNull Catalog f) {
        var ids = new ArrayList<String>();
        for (var id : registry.emotes().keySet()) {
            if (f.kind() != null && registry.settings().of(id).kind() != f.kind()) continue;
            if (f.customOnly() && !isCustom(id)) continue;
            ids.add(id);
        }
        ids.sort(String.CASE_INSENSITIVE_ORDER);
        var box = new Box();
        box.title = Lang.tr("Emotes");
        box.ids = ids;
        box.page = f.page();
        box.search = f.search();
        box.searchable = true;
        box.counter = true;
        box.back = c -> openHome(c.player());
        box.header = btn(Material.AMETHYST_SHARD, "Emotes", v("Showing", ids.size() + " / " + registry.emotes().size()));
        int kindNow = f.kind() == null ? 0 : f.kind().ordinal() + 1;
        box.tools.put(5, new Extra(dial(Material.BOOK, "Filter by type", null, kindNow, "All", "Visual", "Utility", "Social"), c -> {
            int next = Math.floorMod(kindNow + (c.left() ? 1 : -1), 4);
            openCatalog(c.player(), new Catalog(next == 0 ? null : EmoteSettings.Kind.values()[next - 1], f.customOnly(), 0, f.search()));
        }));
        box.tools.put(6, new Extra(toggle(f.customOnly(), "Only edited", d("Only emotes with their own settings"), a("Left-click: switch")),
            c -> openCatalog(c.player(), new Catalog(f.kind(), !f.customOnly(), 0, f.search()))));
        box.render = e -> emoteItem(e, a("Left-click: set up"), a("Right-click: try it"));
        box.pick = (c, e) -> {
            if (c.left()) openHub(c.player(), EmoteSettings.Target.emote(e));
            else preview(c.player(), e);
        };
        box.empty = new Extra(btn(Material.BARRIER, "No emotes", d(registry.emotes().isEmpty() ? "There are no emote files loaded" : "No emote matches the filters")), null);
        box.reopen = (p, s) -> openCatalog(player, new Catalog(f.kind(), f.customOnly(), p, s));
        gui.show(player, box);
    }

    // ───────────────────────────── 4.7 hub ─────────────────────────────

    void openHub(@NotNull Player player, @NotNull EmoteSettings.Target t) {
        boolean global = t.scope() == EmoteSettings.Scope.GLOBAL;
        var out = gui.page(global ? 27 : 36, nameOf(t));
        out.set(0, back(), c -> {
            switch (t.scope()) {
                case GLOBAL -> openHome(c.player());
                case CATEGORY -> openGroup(c.player(), t.id(), 0, null);
                case EMOTE -> openCatalog(c.player(), new Catalog(null, false, 0, null));
            }
        });
        out.set(4, headerFor(t));
        if (!global) out.set(8, resetButton("reset:" + t, "Removes every setting of this level", () -> registry.settings().reset(t), () -> openHub(player, t)));
        var icons = new Material[]{Material.CLOCK, Material.ARMOR_STAND, Material.IRON_DOOR, Material.ENDER_EYE};
        var names = new String[]{"Rules", "Body", "Access", "Visibility"};
        var notes = new String[]{"What stops it and how long it lasts", "Head, armor and hands",
            "Permissions, command and zones", "Who sees it, type and trigger"};
        var corePillars = new EmoteSettings.Pillar[]{EmoteSettings.Pillar.RULES, EmoteSettings.Pillar.BODY, EmoteSettings.Pillar.ACCESS, EmoteSettings.Pillar.VISIBILITY};
        for (int i = 0; i < corePillars.length; i++) {
            var pillar = corePillars[i];
            out.set(11 + i, btn(icons[i], names[i], d(notes[i]), badge(registry.settings().origin(t, pillar)), a("Left-click: open")),
                c -> pillars.open(c.player(), t, pillar));
        }
        if (t.scope() == EmoteSettings.Scope.CATEGORY) {
            out.set(22, btn(Material.AMETHYST_SHARD, "Redeemable", d("The item that unlocks this group"), a("Left-click: open")), c -> pillars.openRedeem(c.player(), t, ""));
        }
        if (t.scope() == EmoteSettings.Scope.EMOTE) {
            out.set(20, btn(Material.AMETHYST_SHARD, "Redeemable", d("The item that unlocks this emote"), a("Left-click: open")), c -> pillars.openRedeem(c.player(), t, ""));
            out.set(22, btn(Material.EMERALD, "Try it", d("Closes the menu and plays it on you"), a("Left-click: play")), c -> preview(c.player(), t.id()));
            var groups = registry.categories().of(t.id());
            var primary = registry.settings().primaryCategory(t.id());
            var primaryCat = primary == null ? null : registry.categories().get(primary);
            out.set(24, info(Material.CHEST, "Groups", "The groups this emote is in, and which one lends it its settings.",
                groups.isEmpty() ? line("It is in no group", GREY) : v("In", groups.stream().map(Category::name).reduce((x, y) -> x + ", " + y).orElse("")),
                v("Settings from", primaryCat == null ? Lang.tr("none") : primaryCat.name()), a("Left-click: open")), c -> openEmoteGroups(c.player(), t.id(), 0));
        }
        gui.open(player, out);
    }

    /** Every group, to put the emote in or take it out, and to choose which of its groups lends it the settings. */
    void openEmoteGroups(@NotNull Player player, @NotNull String id, int page) {
        var all = registry.categories().all();
        var box = new Box();
        box.title = Lang.tr("Groups");
        box.ids = all.stream().map(Category::id).toList();
        box.label = g -> {
            var c = registry.categories().get(g);
            return c == null ? g : c.name();
        };
        box.page = page;
        box.back = c -> openHub(c.player(), EmoteSettings.Target.emote(id));
        box.header = btn(Material.CHEST, "Groups", join(explain("Left-click a group to put the emote in it or take it out."),
            join(explain("Right-click one of its groups to take its settings from it."), line(EmoteMenu.pretty(id), VALUE))));
        var primary = registry.settings().primaryCategory(id);
        box.render = g -> {
            var cat = registry.categories().get(g);
            if (cat == null) return new ItemStack(Material.BARRIER);
            boolean in = cat.members().contains(id), lends = g.equals(primary);
            return glow(raw(groupIcon(cat), cat.name(), in ? line("✓ In this group", GREEN) : line("Not in this group", GREY),
                lends ? line("◆ Lends its settings", GROUP) : null,
                a(in ? "Left-click: take out" : "Left-click: add"), in && !lends ? a("Right-click: take its settings") : null), in);
        };
        box.pick = (c, g) -> {
            var cat = registry.categories().get(g);
            if (cat == null) return;
            boolean in = cat.members().contains(id);
            if (c.left()) {
                if (in) {
                    registry.categories().removeMember(cat, id);
                    if (g.equals(registry.settings().primaryCategory(id))) registry.settings().setPrimaryCategory(id, null);
                } else registry.categories().addMember(cat, id);
            } else if (in) {
                registry.settings().setPrimaryCategory(id, g);
            }
            registry.players().refresh();
            openEmoteGroups(c.player(), id, page);
        };
        box.empty = new Extra(btn(Material.LIME_WOOL, "Create group", d("There are no groups yet."), a("Left-click: open Groups")), c -> openGroups(c.player(), 0));
        box.reopen = (p, s) -> openEmoteGroups(player, id, p);
        gui.show(player, box);
    }

    private @NotNull ItemStack headerFor(@NotNull EmoteSettings.Target t) {
        return switch (t.scope()) {
            case GLOBAL -> btn(Material.BOOKSHELF, "Global", d("Base settings every emote uses"), d("unless a group or the emote changes them"));
            case CATEGORY -> raw(groupIcon(registry.categories().get(t.id())), nameOf(t), d("Settings this group shares"));
            case EMOTE -> emoteItem(t.id());
        };
    }

    static void copy(@NotNull Player player, @NotNull String command) {
        player.sendMessage(Component.text(command, EmoteMenu.VALUE).clickEvent(ClickEvent.copyToClipboard(command)));
        player.sendMessage(Component.text(Lang.tr("Click the line to copy it."), EmoteMenu.LORE));
    }

}
