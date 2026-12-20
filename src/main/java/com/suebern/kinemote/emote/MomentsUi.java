package com.suebern.kinemote.emote;

import com.suebern.kinemote.lang.Lang;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

import static com.suebern.kinemote.emote.Gui.*;

/** The admin menu of moments: which emotes play by themselves on join, quit, AFK, death, respawn, defeat and teleport. */
final class MomentsUi {
    private final EmoteRegistry registry;
    private final Gui gui;
    private final Moments model;
    private final AdminUi ui;

    MomentsUi(@NotNull EmoteRegistry registry, @NotNull Gui gui, @NotNull Moments model, @NotNull AdminUi ui) {
        this.registry = registry;
        this.gui = gui;
        this.model = model;
        this.ui = ui;
    }

    @NotNull Moments model() {
        return model;
    }

    // ───────────────────────────── 4.14 moments ─────────────────────────────

    void openMoments(@NotNull Player player) {
        var page = gui.page(27, Lang.tr("Moments"));
        page.set(0, back(), c -> ui.openHome(c.player()));
        page.set(4, btn(Material.BELL, "Moments", d("Automatic emotes on player events")));
        boolean all = model.configurable();
        page.set(2, toggle(all, "Allow /e config", d("On: any player picks their own emotes."), d("Off: only admins."), a("Left-click: switch")), c -> {
            model.setConfigurable(!all);
            openMoments(c.player());
        });
        var moments = Moments.Moment.values();
        for (int i = 0; i < moments.length; i++) {
            var m = moments[i];
            var cfg = model.config(m);
            page.set(10 + i, btn(m.icon(), m.title(), yes(cfg.enabled()), v("Selection", Lang.tr(cfg.random() ? "Random" : "Fixed")),
                v("Global", String.valueOf(cfg.global().size())), v("Unlockable", String.valueOf(cfg.unlockable().size())),
                a("Left-click: set up"), a("Right-click: turn on or off")), c -> {
                if (c.left()) openMoment(c.player(), m, 0);
                else {
                    model.setConfig(m, cfg.withEnabled(!cfg.enabled()));
                    openMoments(c.player());
                }
            });
        }
        gui.open(player, page);
    }

    // ───────────────────────────── 4.15 one moment ─────────────────────────────

    void openMoment(@NotNull Player player, @NotNull Moments.Moment m, int page) {
        var cfg = model.config(m);
        var ids = new ArrayList<>(cfg.global());
        for (var id : cfg.unlockable()) if (!ids.contains(id)) ids.add(id);
        var box = new Box();
        box.title = Lang.tr(m.title());
        box.ids = ids;
        box.page = page;
        box.back = c -> openMoments(c.player());
        box.header = btn(m.icon(), m.title(), yes(cfg.enabled()), v("Emotes", String.valueOf(ids.size())));
        if (!ids.isEmpty()) box.reset = new Extra(btn(Material.BARRIER, "Empty", d("Removes every emote of this moment"), a("Double-click: empty")), c -> {
            if (!gui.confirmed(c.player(), "moment:" + m)) return;
            model.setConfig(m, cfg.withGlobal(List.of()).withUnlockable(List.of()));
            openMoment(c.player(), m, 0);
        });
        box.render = id -> {
            boolean global = cfg.global().contains(id);
            return ui.emoteItem(id, global ? line("Global (for everyone)", GREEN) : line("Unlockable (if they have it)", GROUP),
                ids.indexOf(id) == 0 && !cfg.random() ? d("Plays first") : null, a("Left-click: change type"), a("Right-click: remove"));
        };
        box.pick = (c, id) -> {
            var global = new ArrayList<>(cfg.global());
            var unlock = new ArrayList<>(cfg.unlockable());
            if (c.left()) {
                if (global.remove(id)) unlock.add(id);
                else {
                    unlock.remove(id);
                    global.add(id);
                }
            } else {
                global.remove(id);
                unlock.remove(id);
            }
            model.setConfig(m, cfg.withGlobal(global).withUnlockable(unlock));
            openMoment(c.player(), m, page);
        };
        box.empty = new Extra(btn(Material.LIME_WOOL, "Add emotes", d("This moment has no emotes yet"), a("Left-click: choose emotes")), c -> openPicker(c.player(), m, 0, null));
        if (!ids.isEmpty()) box.tools.put(49, new Extra(btn(Material.LIME_WOOL, "Add emotes", d("Left-click an emote: global"), d("Right-click an emote: unlockable"),
            a("Left-click: open")), c -> openPicker(c.player(), m, 0, null)));
        box.tools.put(48, new Extra(toggle(cfg.enabled(), "Active", d("Turns this moment on or off"), a("Left-click: switch")), c -> {
            model.setConfig(m, cfg.withEnabled(!cfg.enabled()));
            openMoment(c.player(), m, page);
        }));
        box.tools.put(50, new Extra(dial(Material.SUNFLOWER, "Selection", null, cfg.random() ? 1 : 0, "The first of the list", "One at random"), c -> {
            model.setConfig(m, cfg.withRandom(!cfg.random()));
            openMoment(c.player(), m, page);
        }));
        box.reopen = (p, s) -> openMoment(player, m, p);
        gui.show(player, box);
    }

    private void openPicker(@NotNull Player player, @NotNull Moments.Moment m, int page, @Nullable String search) {
        var ids = new ArrayList<>(registry.emotes().keySet());
        ids.sort(String.CASE_INSENSITIVE_ORDER);
        var box = new Box();
        box.title = Lang.tr("Choose emotes");
        box.ids = ids;
        box.page = page;
        box.search = search;
        box.searchable = true;
        box.counter = true;
        box.back = c -> openMoment(c.player(), m, 0);
        box.header = btn(Material.LIME_WOOL, "Choose emotes", d("Global: everyone can get it"), d("Unlockable: only who has it"));
        box.render = id -> {
            var cfg = model.config(m);
            boolean global = cfg.global().contains(id), unlock = cfg.unlockable().contains(id);
            return glow(ui.emoteItem(id, global ? line("✓ Global", GREEN) : unlock ? line("✓ Unlockable", GROUP) : null,
                a("Left-click: global"), a("Right-click: unlockable")), global || unlock);
        };
        box.pick = (c, id) -> {
            var cfg = model.config(m);
            var global = new ArrayList<>(cfg.global());
            var unlock = new ArrayList<>(cfg.unlockable());
            boolean wasGlobal = global.remove(id), wasUnlock = unlock.remove(id);
            if (c.left() && !wasGlobal) global.add(id);
            if (!c.left() && !wasUnlock) unlock.add(id);
            model.setConfig(m, cfg.withGlobal(global).withUnlockable(unlock));
            openPicker(c.player(), m, page, search);
        };
        box.reopen = (p, s) -> openPicker(player, m, p, s);
        gui.show(player, box);
    }
}
