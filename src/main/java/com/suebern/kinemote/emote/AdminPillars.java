package com.suebern.kinemote.emote;

import com.suebern.kinemote.lang.Lang;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.UnaryOperator;

import static com.suebern.kinemote.emote.Gui.*;

/** The five setting menus (camera, rules, body, access, visibility) and the redeemable item studio. */
final class AdminPillars {
    private final EmoteRegistry registry;
    private final Gui gui;
    private final AdminUi ui;

    AdminPillars(@NotNull EmoteRegistry registry, @NotNull Gui gui, @NotNull AdminUi ui) {
        this.registry = registry;
        this.gui = gui;
        this.ui = ui;
    }

    void open(@NotNull Player player, @NotNull EmoteSettings.Target t, @NotNull EmoteSettings.Pillar pillar) {
        switch (pillar) {
            case CAMERA, RULES -> rules(player, t);
            case BODY -> body(player, t);
            case ACCESS -> access(player, t);
            case VISIBILITY -> visibility(player, t);
        }
    }

    // ───────────────────────────── common frame ─────────────────────────────

    private @NotNull Page frame(@NotNull Player player, int size, @NotNull EmoteSettings.Target t, @NotNull EmoteSettings.Pillar pillar, @NotNull String title,
                                @NotNull Material icon, @NotNull String note) {
        var page = gui.page(size, Lang.tr(title));
        page.set(0, back(), c -> ui.openHub(c.player(), t));
        page.set(4, btn(icon, title, line(ui.nameOf(t), VALUE), d(note), badge(registry.settings().origin(t, pillar))));
        if (t.scope() != EmoteSettings.Scope.GLOBAL) {
            page.set(8, ui.resetButton("pillar:" + t + pillar, "Only this section", () -> registry.settings().resetPillar(t, pillar),
                () -> open(player, t, pillar)));
        }
        return page;
    }

    private void rule(@NotNull Player player, @NotNull EmoteSettings.Target t, @NotNull EmoteSettings.Pillar pillar, @NotNull UnaryOperator<EmoteRules> change) {
        ui.updateRules(t, change);
        open(player, t, pillar);
    }

    private void setting(@NotNull Player player, @NotNull EmoteSettings.Target t, @NotNull EmoteSettings.Pillar pillar,
                         @NotNull UnaryOperator<EmoteSettings.Settings> change) {
        ui.updateSettings(t, change);
        open(player, t, pillar);
    }

    private static @NotNull String blocks(double value) {
        return Lang.tr("{0} blocks", String.format(Locale.ROOT, "%.1f", value));
    }

    static @NotNull String time(int seconds) {
        int m = seconds / 60, s = seconds % 60;
        if (m == 0) return s + " s";
        return s == 0 ? m + " min" : m + " min " + s + " s";
    }

    // ───────────────────────────── 4.8 camera ─────────────────────────────

    private static final EmoteSettings.View[] VIEWS = EmoteSettings.View.values();
    private static final Material[] VIEW_ICONS = {Material.ENDER_EYE, Material.PAINTING, Material.SPYGLASS, Material.LEATHER_BOOTS};
    private static final String[] VIEW_NOTES = {"The player sees through their own eyes, or from the model's head.",
        "A still shot from the point you mark in the Camera Studio.", "The camera turns around the character and the player can zoom with the mouse wheel.",
        "A view from behind that lets the player walk and jump while the emote plays."};

    private void camera(@NotNull Player player, @NotNull EmoteSettings.Target t) {
        var pillar = EmoteSettings.Pillar.CAMERA;
        var s = registry.settings().of(t);
        var r = registry.settings().rules(t);
        var page = frame(player, 36, t, pillar, "Camera", Material.SPYGLASS, "How the player sees the emote.");
        int[] slots = {10, 12, 14, 16};
        for (int i = 0; i < VIEWS.length; i++) {
            var view = VIEWS[i];
            int index = i;
            boolean chosen = s.view() == view;
            page.set(slots[i], glow(info(VIEW_ICONS[i], EmoteMenu.viewName(view), VIEW_NOTES[i], Component.empty(),
                chosen ? line("✓ In use", GREEN) : line("Not in use", GREY), a("Left-click: open its settings")), chosen), c -> viewMenu(c.player(), t, index));
        }
        page.set(29, choose(Material.STONE_BRICKS, "Walls", r.wall().ordinal(), new String[]{"Slide along them", "Stop the emote", "Ignore walls"},
                new String[]{"If the model walks into a wall, it slides along it instead of going through.", "If the model walks into a wall, the emote ends.",
                    "Kinemote does nothing: the model goes through walls as the animation was made."}),
            c -> rule(c.player(), t, pillar, x -> x.withWall(cycle(x.wall(), c.left()))));
        page.set(31, choose(Material.MINECART, "Follow the path", r.followDisplacement() ? 1 : 0, new String[]{"Off", "On"},
                new String[]{"The camera stays where the emote started.", "If the emote travels several blocks on its own, the camera goes with it."}),
            c -> rule(c.player(), t, pillar, x -> x.withFollowDisplacement(!x.followDisplacement())));
        page.set(33, choose(Material.ENDER_PEARL, "Position at the end", r.teleportToEnd() ? 1 : 0, new String[]{"Back to the start", "Stay at the end"},
                new String[]{"When it ends, the player is back where they started. The safest option.",
                    "The player ends where the model ended. It is skipped if the model hit a wall."}),
            c -> rule(c.player(), t, pillar, x -> x.withTeleportToEnd(!x.teleportToEnd())));
        gui.open(player, page);
    }

    /** The settings of one view mode, with the button that makes it the one in use. */
    private void viewMenu(@NotNull Player player, @NotNull EmoteSettings.Target t, int index) {
        var pillar = EmoteSettings.Pillar.CAMERA;
        var view = VIEWS[index];
        var s = registry.settings().of(t);
        var r = registry.settings().rules(t);
        var cam = s.camera();
        boolean chosen = s.view() == view;
        var page = gui.page(27, EmoteMenu.viewName(view));
        Runnable again = () -> viewMenu(player, t, index);
        page.set(0, back(), c -> camera(c.player(), t));
        page.set(4, info(VIEW_ICONS[index], EmoteMenu.viewName(view), VIEW_NOTES[index], line(ui.nameOf(t), VALUE)));
        page.set(22, chosen ? glow(info(Material.LIME_DYE, "In use", "This is the view the emote uses now.", line("✓ " + Lang.tr("Selected"), GREEN)), true)
            : info(Material.LIME_WOOL, "Choose this one", "Makes this the view of the emote. The settings of the other views are kept.",
            a("Left-click: choose")), chosen ? null : c -> {
            ui.updateSettings(t, x -> x.withView(view));
            viewMenu(c.player(), t, index);
        });
        switch (view) {
            case FREE -> {
                page.set(11, choose(Material.PLAYER_HEAD, "Follow the head", r.followHead() ? 1 : 0, new String[]{"Off", "On"},
                        new String[]{"The view stays still while the model moves.",
                            "The view sits in the model's eyes and turns with its face. You can look around with the mouse; after 1.5 s it returns."}),
                    c -> {
                        ui.updateRules(t, x -> x.withFollowHead(!x.followHead()));
                        again.run();
                    });
                if (r.followHead()) {
                    page.set(13, choose(Material.LEATHER_BOOTS, "Player control", r.control().ordinal(),
                            new String[]{"Look and walk", "Only look", "Only walk", "Still"},
                            new String[]{"The player can look around with the mouse and walk, run and jump; the model moves with them and the view stays in its eyes.",
                                "The player can look around with the mouse, but the movement keys do nothing.",
                                "The player can walk, run and jump, but the mouse does not turn the view: it stays where the model looks.",
                                "The player can neither look around nor walk: the view stays in the model's eyes until the emote ends, so it is seen from start to finish."}),
                        c -> {
                            ui.updateRules(t, x -> x.withControl(cycle(x.control(), c.left())));
                            again.run();
                        });
                } else {
                    page.set(13, info(Material.GRAY_DYE, "Player control", "No effect: without Follow the head the player already walks normally."));
                }
                page.set(15, choose(Material.FEATHER, "Acrobatics", r.acrobatics().ordinal(), new String[]{"Steady horizon", "Follow everything"},
                        new String[]{"You stay in the model's eyes, but if it turns upside down the view stays level and does not flip.",
                            "The view follows every turn of the head, even flips. The most immersive, but it can make you dizzy."}),
                    c -> {
                        ui.updateRules(t, x -> x.withAcrobatics(cycle(x.acrobatics(), c.left())));
                        again.run();
                    });
            }
            case THIRD -> {
                page.set(11, choose(Material.TARGET, "Aim", r.aim().ordinal(), new String[]{"Fixed", "Tripod"},
                        new String[]{"The camera always looks at the same place.", "The camera stays put but turns to follow the model if it moves."}),
                    c -> {
                        ui.updateRules(t, x -> x.withAim(cycle(x.aim(), c.left())));
                        again.run();
                    });
                if (t.scope() == EmoteSettings.Scope.EMOTE) {
                    boolean marked = registry.settings().spot(t.id()) != null;
                    page.set(15, info(Material.PAINTING, "Camera Studio", "Watch the emote live and move to the spot where the camera should be, then mark it.",
                        marked ? line("Marked", GREEN) : line("Not marked yet", GREY), a("Left-click: open the studio")), c -> openStudio(c.player(), t));
                } else {
                    page.set(15, info(Material.PAINTING, "Camera Studio", "Each emote needs its own shot. Open an emote to mark it."));
                }
            }
            case CINEMATIC -> {
                page.set(10, info(Material.STICK, "Distance", "How far from the player the camera starts.", v("Now", blocks(cam.distance())),
                    a("Left-click: farther"), a("Right-click: closer")), c -> {
                    ui.updateSettings(t, x -> x.withCamera(cam.withDistance(cam.distance() + (c.left() ? 0.5 : -0.5))));
                    again.run();
                });
                page.set(11, info(Material.SMALL_AMETHYST_BUD, "Min zoom", "The closest the player can zoom in with the mouse wheel.", v("Now", blocks(cam.minDistance())),
                    a("Left-click: more"), a("Right-click: less")), c -> {
                    ui.updateSettings(t, x -> x.withCamera(cam.withMinDistance(cam.minDistance() + (c.left() ? 0.5 : -0.5))));
                    again.run();
                });
                page.set(12, info(Material.LARGE_AMETHYST_BUD, "Max zoom", "The farthest the player can zoom out with the mouse wheel.", v("Now", blocks(cam.maxDistance())),
                    a("Left-click: more"), a("Right-click: less")), c -> {
                    ui.updateSettings(t, x -> x.withCamera(cam.withMaxDistance(cam.maxDistance() + (c.left() ? 0.5 : -0.5))));
                    again.run();
                });
                page.set(13, info(Material.LADDER, "Aim height", "Which part of the body the camera looks at.", v("Now", String.format(Locale.ROOT, "%+.1f", cam.aimHeight())),
                    a("Left-click: higher"), a("Right-click: lower")), c -> {
                    ui.updateSettings(t, x -> x.withCamera(cam.withAimHeight(cam.aimHeight() + (c.left() ? 0.1 : -0.1))));
                    again.run();
                });
                page.set(14, choose(Material.COMPASS, "Starting side", cam.side().ordinal(), new String[]{"Behind", "Front", "Left", "Right"},
                        new String[]{"The camera starts behind the player.", "The camera starts in front, facing the player.",
                            "The camera starts on the player's left.", "The camera starts on the player's right."}),
                    c -> {
                        ui.updateSettings(t, x -> x.withCamera(new EmoteSettings.Camera(cam.distance(), cam.minDistance(), cam.maxDistance(), cam.aimHeight(),
                            cycle(cam.side(), c.left()), cam.trackModel(), cam.followHeight())));
                        again.run();
                    });
                page.set(15, choose(Material.ARMOR_STAND, "Follow the model", cam.trackModel() ? 1 : 0, new String[]{"Off", "On"},
                        new String[]{"The camera follows the player's position.", "The camera follows the animated model."}),
                    c -> {
                        ui.updateSettings(t, x -> x.withCamera(cam.withTrackModel(!cam.trackModel())));
                        again.run();
                    });
                page.set(16, choose(Material.FEATHER, "Follow the height", cam.followHeight() ? 1 : 0, new String[]{"Off", "On"},
                        new String[]{"The camera stays at the same height, even when the model jumps.", "The camera rises and falls with the model."}),
                    c -> {
                        ui.updateSettings(t, x -> x.withCamera(cam.withFollowHeight(!cam.followHeight())));
                        again.run();
                    });
            }
            case BEHIND -> page.set(13, info(Material.LEATHER_BOOTS, "No extra settings", "This view needs no adjustment."));
        }
        gui.open(player, page);
    }

    private void openStudio(@NotNull Player player, @NotNull EmoteSettings.Target t) {
        player.closeInventory();
    }

    // ───────────────────────────── 4.9 rules ─────────────────────────────

    private void rules(@NotNull Player player, @NotNull EmoteSettings.Target t) {
        var pillar = EmoteSettings.Pillar.RULES;
        var s = registry.settings().of(t);
        var r = registry.settings().rules(t);
        var page = frame(player, 27, t, pillar, "Rules", Material.CLOCK, "What stops the emote and how long it lasts.");
        page.set(10, toggle(s.cancelOnSneak(), "Stop when sneaking", d("Pressing Shift stops the emote."), a("Left-click: switch")),
            c -> setting(c.player(), t, pillar, x -> x.withCancelOnSneak(!x.cancelOnSneak())));
        page.set(11, toggle(s.cancelOnMove(), "Stop when walking", d("Moving away stops the emote."), a("Left-click: switch")),
            c -> setting(c.player(), t, pillar, x -> x.withCancelOnMove(!x.cancelOnMove())));
        page.set(12, toggle(s.cancelOnDamage(), "Stop when hurt", d("Taking a hit stops the emote."), a("Left-click: switch")),
            c -> setting(c.player(), t, pillar, x -> x.withCancelOnDamage(!x.cancelOnDamage())));
        page.set(14, info(Material.CLOCK, "Max duration", "Safety limit: the emote ends after this time.", v("Now", time(s.maxSeconds())),
            a("Left-click: more"), a("Right-click: less")), c -> {
            int step = s.maxSeconds() < 60 ? 5 : s.maxSeconds() < 600 ? 30 : 60;
            setting(c.player(), t, pillar, x -> x.withMaxSeconds(x.maxSeconds() + (c.left() ? step : -step)));
        });
        page.set(15, choose(Material.SUNFLOWER, "Repeat", s.loop().ordinal(), new String[]{"As the animation says", "Loop", "Only once"},
                new String[]{"Repeats or not, as the animation file was made.", "Repeats until the player stops it.", "Plays one time and ends."}),
            c -> setting(c.player(), t, pillar, x -> x.withLoop(cycle(x.loop(), c.left()))));
        page.set(16, choose(Material.OAK_DOOR, "When it ends", r.exit().ordinal(), new String[]{"Quick cut", "Smooth return"},
                new String[]{"The view comes back at once.", "The camera glides back to the player's eyes."}),
            c -> rule(c.player(), t, pillar, x -> x.withExit(cycle(x.exit(), c.left()))));
        gui.open(player, page);
    }

    // ───────────────────────────── 4.10 body ─────────────────────────────

    private static final String[] HAND_MODES = {"Real", "Fixed", "Random", "Nothing"};
    private static final String[] HAND_NOTES = {"The model holds whatever the player has in that hand.",
        "The model always holds the first item of the list.", "The model holds one item of the list, chosen at random each time.",
        "The model's hand stays empty."};
    private static final Material[] HAND_ICONS = {Material.PLAYER_HEAD, Material.ITEM_FRAME, Material.BUNDLE, Material.BARRIER};

    private void body(@NotNull Player player, @NotNull EmoteSettings.Target t) {
        var pillar = EmoteSettings.Pillar.BODY;
        var s = registry.settings().of(t);
        var page = frame(player, 27, t, pillar, "Body", Material.ARMOR_STAND, "Head, armor and hands of the model.");
        page.set(10, toggle(s.drawHead(), "Show head", d("Shows or hides the helmet or hat."), a("Left-click: switch")),
            c -> setting(c.player(), t, pillar, x -> x.withDrawHead(!x.drawHead())));
        page.set(11, toggle(s.drawArmor(), "Show armor", d("Shows or hides the worn armor."), a("Left-click: switch")),
            c -> setting(c.player(), t, pillar, x -> x.withDrawArmor(!x.drawArmor())));
        page.set(14, handButton("Right hand", s.rightHand()), c -> hand(c.player(), t, true));
        page.set(16, handButton("Left hand", s.leftHand()), c -> hand(c.player(), t, false));
        gui.open(player, page);
    }

    private @NotNull ItemStack handButton(@NotNull String title, @NotNull EmoteSettings.Hand hand) {
        var shown = hand.mode() != EmoteSettings.HandMode.HIDE && !hand.items().isEmpty() ? EmoteSettings.item(hand.items().getFirst()) : null;
        var base = shown != null ? shown : new ItemStack(HAND_ICONS[hand.mode().ordinal()]);
        return raw(base, Lang.tr(title), join(explain(HAND_NOTES[hand.mode().ordinal()]), v("Mode", Lang.tr(HAND_MODES[hand.mode().ordinal()])),
            v("Items in the list", String.valueOf(hand.items().size())), a("Left-click: open")));
    }

    /** One hand: the four modes in the bottom row and the box of items above. */
    private void hand(@NotNull Player player, @NotNull EmoteSettings.Target t, boolean right) {
        var s = registry.settings().of(t);
        var hand = right ? s.rightHand() : s.leftHand();
        var title = right ? "Right hand" : "Left hand";
        var page = gui.page(45, Lang.tr(title)).openBox();
        page.set(0, back(), c -> body(c.player(), t));
        page.set(4, info(Material.BUNDLE, title, "Click an item in your inventory to add it to the list. Click one here to remove it.",
            v("Items", hand.items().size() + " / " + BOX.length)));
        if (!hand.items().isEmpty()) page.set(8, btn(Material.BARRIER, "Empty the list", danger("Removes every item"), a("Double-click: empty")), c -> {
            if (!gui.confirmed(c.player(), "tray:" + t + right)) return;
            save(c.player(), t, right, new EmoteSettings.Hand(hand.mode(), List.of()));
        });
        for (int i = 0; i < hand.items().size() && i < BOX.length; i++) {
            int index = i;
            var id = hand.items().get(i);
            var item = EmoteSettings.item(id);
            page.set(BOX[i], raw(item == null ? new ItemStack(Material.BARRIER) : item, label(id),
                item == null ? danger("This item is not available") : null, a("Left-click: remove")), c -> {
                var items = new ArrayList<>(hand.items());
                items.remove(index);
                save(c.player(), t, right, new EmoteSettings.Hand(hand.mode(), items));
            });
        }
        if (hand.items().isEmpty()) page.set(CENTRE, info(Material.LIME_WOOL, "Empty list", "Click any item of your inventory below to add it."));
        int[] modeSlots = {37, 39, 41, 43};
        for (int m = 0; m < HAND_MODES.length; m++) {
            var mode = EmoteSettings.HandMode.values()[m];
            boolean chosen = hand.mode() == mode;
            page.set(modeSlots[m], glow(info(HAND_ICONS[m], HAND_MODES[m], HAND_NOTES[m], chosen ? line("✓ " + Lang.tr("Selected"), GREEN) : a("Left-click: choose")), chosen),
                chosen ? null : c -> save(c.player(), t, right, new EmoteSettings.Hand(mode, hand.items())));
        }
        page.onBottom(c -> {
            var clicked = c.event().getCurrentItem();
            if (clicked == null || clicked.getType().isAir()) return;
            var items = new ArrayList<>(hand.items());
            var id = EmoteSettings.id(clicked);
            if (items.size() >= BOX.length || items.contains(id)) return;
            items.add(id);
            var mode = hand.mode() == EmoteSettings.HandMode.NORMAL || hand.mode() == EmoteSettings.HandMode.HIDE
                ? (items.size() > 1 ? EmoteSettings.HandMode.RANDOM : EmoteSettings.HandMode.FIXED) : hand.mode();
            save(c.player(), t, right, new EmoteSettings.Hand(mode, items));
        });
        gui.open(player, page);
    }

    private static @NotNull String label(@NotNull String id) {
        return (id.contains(":") ? id.substring(id.indexOf(':') + 1) : id).replace('_', ' ');
    }

    private void save(@NotNull Player player, @NotNull EmoteSettings.Target t, boolean right, @NotNull EmoteSettings.Hand hand) {
        ui.updateSettings(t, x -> right ? x.withRightHand(hand) : x.withLeftHand(hand));
        hand(player, t, right);
    }

    // ───────────────────────────── 4.11 access ─────────────────────────────

    private static @NotNull String listText(@NotNull List<String> list) {
        return list.isEmpty() ? Lang.tr("none") : String.join(", ", list);
    }

    private static @NotNull List<String> split(@NotNull String text) {
        return Arrays.stream(text.split("[,;|]")).map(x -> x.trim().toLowerCase(Locale.ROOT)).filter(x -> !x.isEmpty()).distinct().toList();
    }

    private static final String[] ACCESS_NAMES = {"Everyone", "Redeemed", "With permission", "Mixed", "Admins only"};
    private static final String[] ACCESS_NOTES = {"Anyone can use it, with no restriction.", "Only who redeemed it with the item (or got it from an admin).",
        "Only who has the permission granted. Set it in the Permission button.", "Who redeemed it with the item, or who has the permission.",
        "Only staff with kinemote.admin."};

    /** The prefix every permission of this level starts with. */
    private static @NotNull String prefix(@NotNull EmoteSettings.Target t) {
        return t.scope() == EmoteSettings.Scope.CATEGORY ? "kinemote.category." : "kinemote.use.";
    }

    /** What the admin typed, turned into a full node: lower case, spaces to underscores, the prefix added once. */
    static @org.jetbrains.annotations.Nullable String node(@NotNull EmoteSettings.Target t, @NotNull String typed) {
        var clean = typed.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", "_");
        var prefix = prefix(t);
        if (clean.startsWith(prefix)) clean = clean.substring(prefix.length());
        clean = clean.replaceAll("[^a-z0-9_.\\-*]", "");
        return clean.isEmpty() ? null : prefix + clean;
    }

    private void access(@NotNull Player player, @NotNull EmoteSettings.Target t) {
        var pillar = EmoteSettings.Pillar.ACCESS;
        var r = registry.settings().rules(t);
        var page = frame(player, 45, t, pillar, "Access", Material.IRON_DOOR, "Who can use it, where and when.");
        Runnable again = () -> access(player, t);
        page.set(10, choose(Material.IRON_DOOR, "Who can use it", r.access().ordinal(), ACCESS_NAMES, ACCESS_NOTES),
            c -> rule(c.player(), t, pillar, x -> x.withAccess(cycle(x.access(), c.left()))));
        String now = r.permission() != null ? r.permission() : switch (t.scope()) {
            case EMOTE -> r.node(t.id());
            case CATEGORY -> {
                var cat = registry.categories().get(t.id());
                yield cat == null ? prefix(t) + t.id() : cat.node();
            }
            case GLOBAL -> prefix(t) + "<emote>";
        };
        page.set(12, btn(Material.PAPER, "Permission", join(explain("The LuckPerms node that unlocks it. Type only the last part: the prefix {0} is added for you.",
            prefix(t)), v("Now", now), r.permission() == null ? line("(" + Lang.tr("automatic") + ")", GREY) : null,
            a("Left-click: change"), a("Right-click: automatic"))), c -> {
            if (c.left()) gui.ask(c.player(), "Permission", text -> {
                var full = node(t, text);
                if (full != null) ui.updateRules(t, x -> x.withPermission(full));
            }, again);
            else rule(c.player(), t, pillar, x -> x.withPermission(null));
        });
        page.set(14, info(Material.OAK_SIGN, "Own command", "A direct shortcut that plays it, for example /wave.",
            v("Now", r.command() == null ? Lang.tr("none") : "/" + r.command()), a("Left-click: set"), a("Right-click: remove")), c -> {
            if (c.left()) gui.ask(c.player(), "Command", text -> ui.updateRules(t, x -> x.withCommand(EmoteRegistry.slug(text))), again);
            else rule(c.player(), t, pillar, x -> x.withCommand(null));
        });
        page.set(16, info(Material.CLOCK, "Cooldown", "Wait time between uses.", v("Now", r.cooldown() == 0 ? Lang.tr("none") : time(r.cooldown())),
            a("Left-click: more"), a("Right-click: less")), c -> {
            int step = r.cooldown() < 60 ? 5 : r.cooldown() < 600 ? 30 : 60;
            rule(c.player(), t, pillar, x -> x.withCooldown(x.cooldown() + (c.left() ? step : -step)));
        });
        page.set(20, choose(Material.MAP, "Zone rule", r.regionMode().ordinal(), new String[]{"Anywhere", "Only in the regions", "Not in the regions"},
                new String[]{"It can be used anywhere.", "It can only be used inside the listed regions.", "It cannot be used inside the listed regions."}),
            c -> rule(c.player(), t, pillar, x -> x.withRegionMode(cycle(x.regionMode(), c.left()))));
        page.set(22, info(Material.FILLED_MAP, "Regions", "WorldGuard regions, separated by commas.", v("Now", listText(r.regions())),
            WorldGuardHook.available() ? null : danger("WorldGuard is not installed"), a("Left-click: edit"), a("Right-click: clear")), c -> {
            if (c.left()) gui.ask(c.player(), "Regions", text -> ui.updateRules(t, x -> x.withRegions(split(text))), again);
            else rule(c.player(), t, pillar, x -> x.withRegions(List.of()));
        });
        page.set(24, info(Material.GRASS_BLOCK, "Worlds", "Worlds where it can be used. Empty means all worlds.",
            v("Now", r.worlds().isEmpty() ? Lang.tr("all worlds") : listText(r.worlds())), a("Left-click: edit"), a("Right-click: clear")), c -> {
            if (c.left()) gui.ask(c.player(), "Worlds", text -> ui.updateRules(t, x -> x.withWorlds(split(text))), again);
            else rule(c.player(), t, pillar, x -> x.withWorlds(List.of()));
        });
        page.set(28, toggle(r.blockCombat(), "Block in combat", d("Cannot start while fighting, and stops"), d("if a fight starts during the emote."), a("Left-click: switch")),
            c -> rule(c.player(), t, pillar, x -> x.withBlocks(!x.blockCombat(), x.blockAir(), x.blockWater(), x.blockMounted())));
        page.set(30, toggle(r.blockAir(), "Block in the air", d("Cannot start while jumping or falling,"), d("and stops after a fall of 2.5 blocks."), a("Left-click: switch")),
            c -> rule(c.player(), t, pillar, x -> x.withBlocks(x.blockCombat(), !x.blockAir(), x.blockWater(), x.blockMounted())));
        page.set(32, toggle(r.blockWater(), "Block in water", d("Cannot start while swimming, and stops"), d("if the player goes into the water."), a("Left-click: switch")),
            c -> rule(c.player(), t, pillar, x -> x.withBlocks(x.blockCombat(), x.blockAir(), !x.blockWater(), x.blockMounted())));
        page.set(34, toggle(r.blockMounted(), "Block when riding", d("Cannot start on a mount or vehicle,"), d("and stops if the player gets on one."), a("Left-click: switch")),
            c -> rule(c.player(), t, pillar, x -> x.withBlocks(x.blockCombat(), x.blockAir(), x.blockWater(), !x.blockMounted())));
        gui.open(player, page);
    }

    // ───────────────────────────── 4.12 visibility ─────────────────────────────

    private void visibility(@NotNull Player player, @NotNull EmoteSettings.Target t) {
        var pillar = EmoteSettings.Pillar.VISIBILITY;
        var s = registry.settings().of(t);
        var r = registry.settings().rules(t);
        var page = frame(player, 27, t, pillar, "Visibility", Material.ENDER_EYE, "Who sees it, type and trigger.");
        page.set(11, choose(Material.ENDER_EYE, "Who sees the emote", s.privateView() ? 1 : 0, new String[]{"Everyone", "Only the user"},
                new String[]{"Every nearby player sees the emote.", "Only the player doing it sees the emote."}),
            c -> setting(c.player(), t, pillar, x -> x.withPrivateView(!x.privateView())));
        if (t.scope() == EmoteSettings.Scope.EMOTE) {
            var trigger = r.trigger();
            page.set(13, info(Material.ITEM_FRAME, "Trigger item", "Using one of these items starts the emote.",
                v("Items", String.valueOf(trigger.items().size())), v("Match", Lang.tr(trigger.exact() ? "Exact" : "Any")), a("Left-click: open")),
                c -> trigger(c.player(), t));
        } else {
            page.set(13, info(Material.ITEM_FRAME, "Trigger item", "Each emote has its own trigger items. Open an emote to set them."));
        }
        page.set(15, choose(Material.BOOK, "Type", s.kind().ordinal(), new String[]{"Visual", "Utility", "Social"},
                new String[]{"Just for show: dances, poses, effects.", "Emotes with a practical use, like sitting or lying down.",
                    "Emotes to interact with others: greetings, hugs, gestures."}),
            c -> setting(c.player(), t, pillar, x -> x.withKind(cycle(x.kind(), c.left()))));
        gui.open(player, page);
    }

    /** The trigger items of one emote: a box filled from the player's inventory, how they match, their name and a copy to take. */
    private void trigger(@NotNull Player player, @NotNull EmoteSettings.Target t) {
        var trigger = registry.settings().rules(t).trigger();
        var page = gui.page(27, Lang.tr("Trigger item"));
        for (int slot = 10; slot <= 16; slot++) page.set(slot, null, null);
        Runnable again = () -> trigger(player, t);
        page.set(0, back(), c -> visibility(c.player(), t));
        page.set(4, info(Material.ITEM_FRAME, "Trigger item", "Click items in your inventory to add them. Click one here to remove it.",
            line(ui.nameOf(t), VALUE)));
        if (!trigger.items().isEmpty()) page.set(8, btn(Material.BARRIER, "Empty the list", danger("Removes every trigger item"), a("Double-click: empty")), c -> {
            if (!gui.confirmed(c.player(), "trigger:" + t)) return;
            setTrigger(t, trigger.withItems(List.of()));
            again.run();
        });
        page.set(2, choose(Material.COMPARATOR, "Match", trigger.exact() ? 1 : 0, new String[]{"Any", "Exact"},
                new String[]{"Any item of that material, or any custom item with that ID, starts it.",
                    "Only the copies given by Get item start it. Works for vanilla and custom items."}),
            c -> {
                setTrigger(t, trigger.withExact(!trigger.exact()));
                again.run();
            });
        page.set(6, info(Material.NAME_TAG, "Name", "The name of the copies given by Get item. Written in the chat, colours allowed.",
            v("Now", trigger.name() == null ? Lang.tr("default") : trigger.name()), a("Left-click: write in chat"), a("Right-click: default")), c -> {
            if (c.left()) gui.askChat(c.player(), "the name of the trigger item", text -> setTrigger(t, registry.settings().rules(t).trigger().withName(text)), again);
            else {
                setTrigger(t, trigger.withName(null));
                again.run();
            }
        });
        for (int i = 0; i < trigger.items().size() && i < 7; i++) {
            int index = i;
            var id = trigger.items().get(i);
            var item = EmoteSettings.item(id);
            page.set(10 + i, raw(item == null ? new ItemStack(Material.BARRIER) : item, label(id), item == null ? danger("This item is not available") : null,
                a("Left-click: remove")), c -> {
                var items = new ArrayList<>(trigger.items());
                items.remove(index);
                setTrigger(t, trigger.withItems(items));
                again.run();
            });
        }
        if (trigger.items().isEmpty()) page.set(13, info(Material.LIME_WOOL, "Empty list", "Click any item of your inventory below to add it."));
        else page.set(22, info(Material.EMERALD, "Get item", "Gives you the trigger items with their name and mark.", a("Left-click: receive")), c -> {
            for (var item : registry.players().triggerItems(t.id())) registry.players().redeem().give(c.player(), item);
        });
        page.onBottom(c -> {
            var clicked = c.event().getCurrentItem();
            if (clicked == null || clicked.getType().isAir()) return;
            var id = EmoteSettings.id(clicked);
            if (trigger.items().contains(id) || trigger.items().size() >= 7) return;
            var items = new ArrayList<>(trigger.items());
            items.add(id);
            setTrigger(t, trigger.withItems(items));
            again.run();
        });
        gui.open(player, page);
    }

    private void setTrigger(@NotNull EmoteSettings.Target t, @NotNull EmoteRules.Trigger trigger) {
        ui.updateRules(t, x -> x.withTrigger(trigger));
    }

    // ───────────────────────────── 4.13 redeemable ─────────────────────────────

    private static @NotNull RedeemItems.Type type(@NotNull EmoteSettings.Target t, @NotNull String sub) {
        if (t.scope() == EmoteSettings.Scope.EMOTE) return RedeemItems.Type.EMOTE;
        return sub.equals("mystery") ? RedeemItems.Type.MYSTERY : RedeemItems.Type.CATEGORY;
    }

    void openRedeem(@NotNull Player player, @NotNull EmoteSettings.Target t, @NotNull String sub) {
        var type = type(t, sub);
        var items = registry.players().redeem();
        var look = items.look(type, t.id());
        var page = gui.page(36, Lang.tr("Redeemable"));
        Runnable again = () -> openRedeem(player, t, sub);
        page.set(0, back(), c -> {
            if (t.scope() == EmoteSettings.Scope.CATEGORY) ui.openGroup(c.player(), t.id(), 0, null);
            else ui.openHub(c.player(), t);
        });
        page.set(4, items.create(type, t.id(), 1));
        page.set(8, ui.resetButton("look:" + t + sub, "The look of this item", () -> setLook(t, sub, x -> RedeemLook.DEFAULT), again));
        page.set(10, info(Material.ITEM_FRAME, "Base item", "Vanilla or custom. Click an item in your inventory to use it.",
            v("Now", look.item() == null ? Lang.tr("default") : look.item()), a("Right-click: default")), c -> {
            if (!c.left()) look(c.player(), t, sub, x -> x.withItem(null));
        });
        page.set(11, info(Material.NAME_TAG, "Name", "Title of the item. Written in the chat, colours allowed.",
            v("Now", look.name() == null ? Lang.tr("default") : look.name()), a("Left-click: write in chat"), a("Right-click: default")), c -> {
            if (c.left()) gui.askChat(c.player(), "the name of the item", text -> setLook(t, sub, x -> x.withName(text)), again);
            else look(c.player(), t, sub, x -> x.withName(null));
        });
        page.set(12, info(Material.WRITABLE_BOOK, "Description", "Lines under the name. Written in the chat; separate lines with |.",
            v("Now", look.lore().isEmpty() ? Lang.tr("default") : Lang.tr("{0} lines", look.lore().size())), a("Left-click: write in chat"), a("Right-click: default")), c -> {
            if (c.left()) gui.askChat(c.player(), "the description (separate lines with |)",
                text -> setLook(t, sub, x -> x.withLore(Arrays.stream(text.split("\\|")).map(String::trim).filter(z -> !z.isEmpty()).toList())), again);
            else look(c.player(), t, sub, x -> x.withLore(List.of()));
        });
        page.set(14, btn(Material.ENCHANTED_BOOK, "Glint", yes(look.glint()), d("Enchanted shine on the item"), a("Left-click: switch")),
            c -> look(c.player(), t, sub, x -> x.withGlint(!x.glint())));
        page.set(15, toggle(look.consumable(), "Used up on use", d("On: one use. Off: reusable"), a("Left-click: switch")),
            c -> look(c.player(), t, sub, x -> x.withConsumable(!x.consumable())));
        page.set(16, btn(Material.PAPER, "Give permission", yes(look.syncPermission()), d("Also grants the LuckPerms permission"), a("Left-click: switch")),
            c -> look(c.player(), t, sub, x -> x.withSyncPermission(!x.syncPermission())));
        page.set(20, btn(Material.EMERALD, "Get item", a("Left-click: receive 1"), a("Right-click: receive 8")),
            c -> items.give(c.player(), items.create(type, t.id(), c.left() ? 1 : 8)));
        var command = "/kinemote give " + (type == RedeemItems.Type.MYSTERY ? "mystery <player> " + t.id()
            : "item <player> " + (type == RedeemItems.Type.CATEGORY ? "category " : "emote ") + t.id()) + " [amount]";
        page.set(22, btn(Material.OAK_SIGN, "Shop command", line(command, VALUE), d("For shops, crates or other plugins"), a("Left-click: copy to chat")), c -> {
            c.player().closeInventory();
            AdminUi.copy(c.player(), command.replace("<player>", c.player().getName()).replace(" [amount]", ""));
        });
        if (type != RedeemItems.Type.CATEGORY) {
            int view = 0;
            for (int i = 0; i < RedeemLook.VIEWS.length; i++) if (RedeemLook.VIEWS[i].equals(look.view() == null ? "showcase" : look.view())) view = i;
            int current = view;
            page.set(t.scope() == EmoteSettings.Scope.CATEGORY ? 30 : 24, choose(Material.SPYGLASS, "View when redeemed", current,
                    new String[]{"Showcase", "The emote's own", "First person", "Fixed camera", "Cinematic", "Walkable F5"},
                    new String[]{"A still camera in front of the player, to watch the new emote from the front.", "Uses the view set in the emote's Camera.",
                        "The player sees it through their own eyes.", "The still shot marked in the Camera Studio.", "The camera turns around the player.",
                        "A view from behind; the player can walk."}),
                c -> look(c.player(), t, sub, x -> x.withView(RedeemLook.VIEWS[Math.floorMod(current + (c.left() ? 1 : -1), RedeemLook.VIEWS.length)])));
        }
        if (t.scope() == EmoteSettings.Scope.CATEGORY) {
            boolean mystery = sub.equals("mystery");
            page.set(24, choose(mystery ? Material.ENDER_CHEST : Material.AMETHYST_SHARD, "Item mode", mystery ? 1 : 0,
                    new String[]{"Bundle item", "Random emote"},
                    new String[]{"Unlocks every emote of the group at once.", "Unlocks one emote of the group the player does not have yet."}),
                c -> openRedeem(c.player(), t, mystery ? "" : "mystery"));
        }
        page.onBottom(c -> {
            var clicked = c.event().getCurrentItem();
            if (clicked != null && !clicked.getType().isAir()) look(c.player(), t, sub, x -> x.withItem(EmoteSettings.id(clicked)));
        });
        gui.open(player, page);
    }

    private void setLook(@NotNull EmoteSettings.Target t, @NotNull String sub, @NotNull UnaryOperator<RedeemLook> change) {
        var type = type(t, sub);
        var now = registry.players().redeem().look(type, t.id());
        var next = change.apply(now);
        if (next.equals(now)) return;
        switch (type) {
            case EMOTE -> registry.settings().setRedeem(t.id(), next);
            case CATEGORY -> {
                var c = registry.categories().get(t.id());
                if (c != null) registry.categories().update(c, x -> x.redeem = next);
            }
            case MYSTERY -> {
                var c = registry.categories().get(t.id());
                if (c != null) registry.categories().update(c, x -> x.mystery = next);
            }
        }
    }

    private void look(@NotNull Player player, @NotNull EmoteSettings.Target t, @NotNull String sub, @NotNull UnaryOperator<RedeemLook> change) {
        setLook(t, sub, change);
        openRedeem(player, t, sub);
    }
}
