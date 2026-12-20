package com.suebern.kinemote.emote;

import com.suebern.kinemote.lang.Lang;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;

import static com.suebern.kinemote.emote.Gui.*;

/** What /emotes config opens: each player chooses what plays in each moment. */
final class MomentConfig {
    private final EmoteRegistry registry;
    private final Gui gui;
    private final Moments model;

    MomentConfig(@NotNull EmoteRegistry registry, @NotNull Gui gui, @NotNull Moments model) {
        this.registry = registry;
        this.gui = gui;
        this.model = model;
    }

    private EmoteStore.MomentPref pref(@NotNull Player player, @NotNull Moments.Moment m) {
        var pref = registry.players().store().momentPref(player.getUniqueId(), m.key());
        return pref != null ? pref : new EmoteStore.MomentPref(true, false, List.of());
    }

    private void save(@NotNull Player player, @NotNull Moments.Moment m, @NotNull EmoteStore.MomentPref pref) {
        registry.players().store().setMomentPref(player.getUniqueId(), m.key(), pref);
    }

    // ───────────────────────────── 5.5 my moments ─────────────────────────────

    void open(@NotNull Player player, boolean fromMenu) {
        var page = gui.page(27, Lang.tr("My moments"));
        if (fromMenu) page.set(0, back(), c -> registry.players().menu().openList(c.player(), 0, null));
        page.set(4, btn(Material.BELL, "My moments", d("Choose what plays by itself")));
        var all = Moments.Moment.values();
        for (int i = 0; i < all.length; i++) {
            var m = all[i];
            if (!model.config(m).enabled()) {
                page.set(10 + i, btn(Material.GRAY_DYE, m.title(), danger("Not available on this server")));
                continue;
            }
            var pref = pref(player, m);
            page.set(10 + i, btn(m.icon(), m.title(), yes(pref.enabled()), v("Mode", Lang.tr(pref.random() ? "Several" : "One")),
                v("Available", String.valueOf(model.pool(player, m).size())), a("Left-click: choose emotes"), a("Right-click: turn on or off")), c -> {
                if (c.left()) openMoment(c.player(), m, 0, fromMenu);
                else {
                    save(c.player(), m, new EmoteStore.MomentPref(!pref.enabled(), pref.random(), pref.emotes()));
                    open(c.player(), fromMenu);
                }
            });
        }
        gui.open(player, page);
    }

    private void openMoment(@NotNull Player player, @NotNull Moments.Moment m, int page, boolean fromMenu) {
        var pref = pref(player, m);
        var pool = model.pool(player, m);
        var box = new Box();
        box.title = Lang.tr(m.title());
        box.ids = pool;
        box.page = page;
        box.back = c -> open(c.player(), fromMenu);
        box.header = btn(m.icon(), m.title(), yes(pref.enabled()), pref.emotes().isEmpty() ? d("Uses the server's choice") : v("Chosen", String.valueOf(pref.emotes().size())));
        if (!pref.emotes().isEmpty()) box.reset = new Extra(btn(Material.BARRIER, "Use the server's", d("Clears your selection"), a("Double-click: clear")), c -> {
            if (!gui.confirmed(c.player(), "mine:" + m)) return;
            save(c.player(), m, new EmoteStore.MomentPref(pref.enabled(), pref.random(), List.of()));
            openMoment(c.player(), m, page, fromMenu);
        });
        box.render = id -> {
            boolean on = pref.emotes().contains(id);
            return glow(registry.menu().admin().emoteItem(id, on ? line("✓ Chosen", GREEN) : null, a(on ? "Left-click: remove" : "Left-click: choose")), on);
        };
        box.pick = (c, id) -> {
            var list = new ArrayList<>(pref.emotes());
            if (pref.random()) {
                if (!list.remove(id)) list.add(id);
            } else {
                boolean same = list.size() == 1 && list.getFirst().equals(id);
                list.clear();
                if (!same) list.add(id);
            }
            save(c.player(), m, new EmoteStore.MomentPref(pref.enabled(), pref.random(), list));
            openMoment(c.player(), m, page, fromMenu);
        };
        box.empty = new Extra(btn(Material.GRAY_DYE, "No emotes", d("You have no emotes available"), d("for this moment")), null);
        box.tools.put(48, new Extra(toggle(pref.enabled(), "Active", d("When off, nothing plays in this moment"), a("Left-click: switch")), c -> {
            save(c.player(), m, new EmoteStore.MomentPref(!pref.enabled(), pref.random(), pref.emotes()));
            openMoment(c.player(), m, page, fromMenu);
        }));
        box.tools.put(50, new Extra(dial(Material.SUNFLOWER, "How many", null, pref.random() ? 1 : 0, "One fixed", "Several at random"), c -> {
            boolean several = !pref.random();
            var kept = several ? pref.emotes() : pref.emotes().stream().limit(1).toList();
            save(c.player(), m, new EmoteStore.MomentPref(pref.enabled(), several, kept));
            openMoment(c.player(), m, page, fromMenu);
        }));
        box.reopen = (p, s) -> openMoment(player, m, p, fromMenu);
        gui.show(player, box);
    }
}
