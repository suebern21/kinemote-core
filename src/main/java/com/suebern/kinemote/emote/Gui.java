package com.suebern.kinemote.emote;

import com.suebern.kinemote.lang.Lang;
import com.suebern.kinemote.sched.Sched;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * The menu machinery every Kinemote screen shares: black frame, empty boxes for anything that fills up, the same header in row 0
 * (Back, card, Reset) and the same paging in slots 45 and 53. Left click raises or confirms, right click lowers; destructive buttons
 * need a second click within five seconds. Shift, Q and number keys do nothing.
 */
final class Gui implements Listener {
    static final TextColor TITLE = TextColor.color(0x000000), NAME = TextColor.color(0xFFFFFF), VALUE = TextColor.color(0xD8DEE9),
        DESC = TextColor.color(0x8B949E), ACTION = TextColor.color(0xC9D1D9), GREEN = TextColor.color(0x57D163),
        GREY = TextColor.color(0x6E7681), RED = TextColor.color(0xF85149), GLOBAL = TextColor.color(0x6E7681),
        GROUP = TextColor.color(0xE5C07B), CUSTOM = TextColor.color(0x58A6FF), EXPLAIN = TextColor.color(0x79C0FF);
    private static final int WRAP = 34;
    private static final long CONFIRM_MS = 5000L;

    /** The inside of every list: three rows of seven, left empty so it reads as a box to fill. */
    static final int[] BOX = {10, 11, 12, 13, 14, 15, 16, 19, 20, 21, 22, 23, 24, 25, 28, 29, 30, 31, 32, 33, 34};
    static final int CENTRE = 22, PREV = 45, NEXT = 53, COUNTER = 49, SEARCH = 3;

    private static Gui shared;

    static synchronized @NotNull Gui shared(@NotNull Plugin plugin) {
        if (shared == null) {
            shared = new Gui(plugin);
            Bukkit.getPluginManager().registerEvents(shared, plugin);
        }
        return shared;
    }

    record Click(@NotNull Player player, boolean left, @NotNull InventoryClickEvent event) {
        @Nullable ItemStack held() {
            var cursor = event.getCursor();
            if (!cursor.getType().isAir()) return cursor;
            var hand = player.getInventory().getItemInMainHand();
            return hand.getType().isAir() ? null : hand;
        }
    }

    record Extra(@NotNull ItemStack item, @Nullable Consumer<Click> action) {
    }

    static final class Page implements InventoryHolder {
        Inventory inv;
        private final Map<Integer, Consumer<Click>> actions = new HashMap<>();
        private Consumer<Click> bottom;
        /** While set, closing the page opens it again: a choice that cannot be skipped. Cleared by the action that answers it. */
        volatile boolean locked;

        @Override
        public @NotNull Inventory getInventory() {
            return inv;
        }

        @NotNull Page set(int slot, @Nullable ItemStack item, @Nullable Consumer<Click> action) {
            inv.setItem(slot, item);
            if (action != null) actions.put(slot, action);
            else actions.remove(slot);
            return this;
        }

        @NotNull Page set(int slot, @NotNull ItemStack item) {
            return set(slot, item, null);
        }

        @NotNull Page set(int slot, @NotNull Extra extra) {
            return set(slot, extra.item(), extra.action());
        }

        /** Runs when a player clicks an item of their own inventory while this page is open. */
        @NotNull Page onBottom(@NotNull Consumer<Click> action) {
            bottom = action;
            return this;
        }

        /** Empties the box so it reads as a container. */
        @NotNull Page openBox() {
            for (int slot : BOX) set(slot, null, null);
            return this;
        }
    }

    private record Pending(@NotNull Consumer<String> accept, @NotNull Runnable back) {
    }

    private final Map<UUID, Pending> anvil = new ConcurrentHashMap<>();
    private final Map<UUID, Pending> chat = new ConcurrentHashMap<>();
    private final Map<UUID, String> confirming = new ConcurrentHashMap<>();
    private final Map<UUID, Long> confirmAt = new ConcurrentHashMap<>();

    private Gui(@NotNull Plugin plugin) {
    }

    // ───────────────────────────── building blocks ─────────────────────────────

    static @NotNull ItemStack frame() {
        var pane = new ItemStack(Material.BLACK_STAINED_GLASS_PANE);
        pane.editMeta(meta -> meta.setHideTooltip(true));
        return pane;
    }

    @NotNull Page page(int size, @NotNull String title) {
        var page = new Page();
        page.inv = Bukkit.createInventory(page, size, Component.text(title, TITLE));
        var pane = frame();
        for (int i = 0; i < size; i++) page.inv.setItem(i, pane);
        return page;
    }

    void open(@NotNull Player player, @NotNull Page page) {
        player.openInventory(page.inv);
    }

    private static @NotNull Component text(@NotNull String text, @NotNull TextColor color) {
        return Component.text(text, color).decoration(TextDecoration.ITALIC, false);
    }

    static @NotNull Component line(@NotNull String english, @NotNull TextColor color, Object... arguments) {
        return text(Lang.tr(english, arguments), color);
    }

    /** A description line: what the button is for. */
    static @NotNull Component d(@NotNull String english, Object... arguments) {
        return line(english, EXPLAIN, arguments);
    }

    /** A "name: value" line. */
    static @NotNull Component v(@NotNull String key, @NotNull String value) {
        return Component.text(Lang.tr(key) + ": ", DESC).append(Component.text(value, VALUE)).decoration(TextDecoration.ITALIC, false);
    }

    /** The action line closing a button. */
    static @NotNull Component a(@NotNull String english) {
        return text("▸ " + Lang.tr(english), ACTION);
    }

    static @NotNull Component yes(boolean on) {
        return line(on ? "On" : "Off", on ? GREEN : GREY);
    }

    static @NotNull Component danger(@NotNull String english) {
        return line(english, RED);
    }

    static @NotNull Component badge(@NotNull EmoteSettings.Origin origin) {
        return switch (origin) {
            case GLOBAL -> line("○ Global", GLOBAL);
            case CATEGORY -> line("◆ Group", GROUP);
            case CUSTOM -> line("● Custom", CUSTOM);
        };
    }

    private static @NotNull ItemStack dress(@NotNull ItemStack item, @NotNull Component name, @Nullable Component[] lore) {
        item.editMeta(meta -> {
            meta.displayName(name);
            var lines = lore == null ? List.<Component>of() : Arrays.stream(lore).filter(Objects::nonNull).toList();
            meta.lore(lines.isEmpty() ? null : lines);
            meta.addItemFlags(ItemFlag.values());
        });
        return item;
    }

    static @NotNull ItemStack btn(@NotNull Material material, @NotNull String english, @Nullable Component... lore) {
        return dress(new ItemStack(material), text(Lang.tr(english), NAME), lore);
    }

    /** A button whose name is already text (an emote, a group). */
    static @NotNull ItemStack raw(@NotNull ItemStack base, @NotNull String name, @Nullable Component... lore) {
        return dress(base.clone(), text(name, NAME), lore);
    }

    static @NotNull ItemStack glow(@NotNull ItemStack item, boolean on) {
        if (on) item.editMeta(meta -> meta.setEnchantmentGlintOverride(true));
        return item;
    }

    /** A switch: lime when on, grey when off. */
    static @NotNull ItemStack toggle(boolean on, @NotNull String english, @Nullable Component... lore) {
        var lines = new ArrayList<Component>();
        lines.add(yes(on));
        if (lore != null) lines.addAll(Arrays.stream(lore).filter(Objects::nonNull).toList());
        return btn(on ? Material.LIME_DYE : Material.GRAY_DYE, english, lines.toArray(Component[]::new));
    }

    /** The options of a dial with the current one marked. */
    static @NotNull Component[] options(int current, @NotNull String... names) {
        var lines = new Component[names.length];
        for (int i = 0; i < names.length; i++) lines[i] = i == current ? text("▸ " + Lang.tr(names[i]), GREEN) : text("  " + Lang.tr(names[i]), GREY);
        return lines;
    }

    static @NotNull Component[] join(@NotNull Component[] first, @Nullable Component... more) {
        var all = new ArrayList<>(Arrays.asList(first));
        if (more != null) all.addAll(Arrays.asList(more));
        return all.toArray(Component[]::new);
    }

    /** Splits a text into short lines so it fits a tooltip. */
    static @NotNull List<String> wrap(@NotNull String text) {
        var lines = new ArrayList<String>();
        var line = new StringBuilder();
        for (var word : text.split(" ")) {
            if (line.length() > 0 && line.length() + 1 + word.length() > WRAP) {
                lines.add(line.toString());
                line.setLength(0);
            }
            if (line.length() > 0) line.append(' ');
            line.append(word);
        }
        if (line.length() > 0) lines.add(line.toString());
        return lines;
    }

    /** The explanation of a button: translated, cut into short lines, in its own colour, always first. */
    static @NotNull Component[] explain(@Nullable String english, Object... arguments) {
        if (english == null) return new Component[0];
        return wrap(Lang.tr(english, arguments)).stream().map(l -> text(l, EXPLAIN)).toArray(Component[]::new);
    }

    /** A button: explanation first, then whatever else. */
    static @NotNull ItemStack info(@NotNull Material material, @NotNull String english, @Nullable String explanation, @Nullable Component... rest) {
        return btn(material, english, join(explain(explanation), rest));
    }

    /** A dial whose explanation is that of the chosen option: {@code names[i]} is described by {@code notes[i]}. */
    static @NotNull ItemStack choose(@NotNull Material material, @NotNull String english, int current, @NotNull String[] names, @NotNull String[] notes,
                                     @Nullable Component... extra) {
        var lines = new ArrayList<>(Arrays.asList(explain(notes[current])));
        lines.add(Component.empty());
        lines.addAll(Arrays.asList(options(current, names)));
        if (extra != null) for (var e : extra) if (e != null) lines.add(e);
        lines.add(a("Left-click: next"));
        lines.add(a("Right-click: previous"));
        return btn(material, english, lines.toArray(Component[]::new));
    }

    /** A dial: a short description, the options with the current one marked, and the two click actions. */
    static @NotNull ItemStack dial(@NotNull Material material, @NotNull String english, @Nullable String note, int current, @NotNull String... names) {
        var lines = new ArrayList<Component>();
        if (note != null) lines.addAll(Arrays.asList(explain(note)));
        lines.addAll(Arrays.asList(options(current, names)));
        lines.add(a("Left-click: next"));
        lines.add(a("Right-click: previous"));
        return btn(material, english, lines.toArray(Component[]::new));
    }

    static <E extends Enum<E>> @NotNull E cycle(@NotNull E current, boolean forward) {
        var values = current.getDeclaringClass().getEnumConstants();
        return values[Math.floorMod(current.ordinal() + (forward ? 1 : -1), values.length)];
    }

    static @NotNull ItemStack back() {
        return btn(Material.ARROW, "Back", a("Left-click: go back"));
    }

    // ───────────────────────────── the list box ─────────────────────────────

    /** Everything a list screen needs; the caller reopens it with another page or search through {@code reopen}. */
    static final class Box {
        String title = "";
        List<String> ids = List.of();
        Function<String, ItemStack> render;
        Function<String, String> label;
        BiConsumer<Click, String> pick;
        ItemStack header;
        Consumer<Click> back;
        Extra reset;
        Extra empty;
        Component emptyNote;
        final Map<Integer, Extra> tools = new HashMap<>();
        boolean searchable;
        boolean counter;
        String search;
        int page;
        BiConsumer<Integer, String> reopen;
        int size = 54;
    }

    static boolean matches(@NotNull String id, @NotNull String label, @Nullable String search) {
        if (search == null || search.isBlank()) return true;
        var q = search.toLowerCase(Locale.ROOT).trim();
        return id.toLowerCase(Locale.ROOT).replace('_', ' ').contains(q) || label.toLowerCase(Locale.ROOT).contains(q);
    }

    void show(@NotNull Player player, @NotNull Box box) {
        var all = new ArrayList<String>();
        for (var id : box.ids) if (matches(id, box.label == null ? EmoteMenu.pretty(id) : box.label.apply(id), box.search)) all.add(id);
        int pages = Math.max(1, (all.size() + BOX.length - 1) / BOX.length);
        int at = Math.clamp(box.page, 0, pages - 1);
        var out = page(box.size, box.title).openBox();
        if (box.back != null) out.set(0, back(), box.back);
        if (box.header != null) out.set(4, box.header);
        if (box.reset != null) out.set(8, box.reset);
        boolean searching = box.search != null && !box.search.isBlank();
        if (box.searchable && (!box.ids.isEmpty() || searching)) {
            out.set(SEARCH, btn(Material.COMPASS, "Search", searching ? v("Searching", box.search) : d("Find by name"),
                a("Left-click: search"), searching ? a("Right-click: clear") : null), c -> {
                if (c.left()) ask(c.player(), "Search", text -> box.reopen.accept(0, text), () -> box.reopen.accept(at, box.search), false);
                else box.reopen.accept(0, null);
            });
        }
        for (int i = 0; i < BOX.length; i++) {
            int index = at * BOX.length + i;
            if (index >= all.size()) break;
            var id = all.get(index);
            out.set(BOX[i], box.render.apply(id), c -> box.pick.accept(c, id));
        }
        if (all.isEmpty()) {
            if (searching) out.set(CENTRE, btn(Material.BARRIER, "No results", d("Nothing matches \"{0}\"", box.search), a("Left-click: clear the search")),
                c -> box.reopen.accept(0, null));
            else if (box.empty != null) out.set(CENTRE, box.empty);
        }
        if (box.counter) out.inv.setItem(COUNTER, raw(new ItemStack(Material.PAPER), Lang.tr("Page {0} of {1}", at + 1, pages), d("{0} in total", all.size())));
        if (at > 0) out.set(PREV, btn(Material.ARROW, "Previous page", line("Page {0} of {1}", VALUE, at, pages), a("Left-click: go back a page")),
            c -> box.reopen.accept(at - 1, box.search));
        if (at < pages - 1) out.set(NEXT, btn(Material.ARROW, "Next page", line("Page {0} of {1}", VALUE, at + 2, pages), a("Left-click: next page")),
            c -> box.reopen.accept(at + 1, box.search));
        for (var e : box.tools.entrySet()) out.set(e.getKey(), e.getValue());
        open(player, out);
    }

    // ───────────────────────────── confirmation and typing ─────────────────────────────

    /** True on the second click on the same thing within five seconds. */
    boolean confirmed(@NotNull Player player, @NotNull String key) {
        long now = System.currentTimeMillis();
        var uuid = player.getUniqueId();
        if (key.equals(confirming.get(uuid)) && now - confirmAt.getOrDefault(uuid, 0L) < CONFIRM_MS) {
            confirming.remove(uuid);
            confirmAt.remove(uuid);
            return true;
        }
        confirming.put(uuid, key);
        confirmAt.put(uuid, now);
        player.sendActionBar(Component.text(Lang.tr("Click again to confirm."), RED));
        return false;
    }

    /** Asks for a line of text; {@code accept} receives it and then the screen reopens. Closing or leaving it empty only reopens. */
    void ask(@NotNull Player player, @NotNull String title, @NotNull Consumer<String> accept, @NotNull Runnable back) {
        ask(player, title, accept, back, true);
    }

    /** With {@code reopenAfter} false, {@code accept} is in charge of opening what comes next (a search does). */
    void ask(@NotNull Player player, @NotNull String title, @NotNull Consumer<String> accept, @NotNull Runnable back, boolean reopenAfter) {
        SearchAnvil.open(player, title);
        Consumer<String> done = reopenAfter ? text -> {
            accept.accept(text);
            back.run();
        } : accept;
        anvil.put(player.getUniqueId(), new Pending(done, back));
    }

    /**
     * Asks for a line of text in the chat, which has no length limit and keeps colour codes: the menu closes, a clear message says
     * what to write and which formats work, and the menu opens again afterwards. Typing "cancel" leaves without changes.
     */
    void askChat(@NotNull Player player, @NotNull String what, @NotNull Consumer<String> accept, @NotNull Runnable back) {
        player.closeInventory();
        var bar = Component.text("━━━━━━━━━━━━━━━━━━━━━━━━━━━━", GREY);
        player.sendMessage(bar);
        player.sendMessage(text(" ✎ " + Lang.tr("Write in the chat: {0}", Lang.tr(what)), NAME));
        player.sendMessage(text(" " + Lang.tr("Accepted formats:"), DESC));
        player.sendMessage(Component.text("  &a &l &o", VALUE).append(Component.text(" → " + Lang.tr("classic colours and styles"), DESC)));
        player.sendMessage(Component.text("  &#FF8800  <#FF8800>", VALUE).append(Component.text(" → " + Lang.tr("hex colour"), DESC)));
        player.sendMessage(Component.text("  <gradient:#FF0000:#0000FF>…</gradient>", VALUE).append(Component.text(" → " + Lang.tr("gradient"), DESC)));
        player.sendMessage(Component.text(" " + Lang.tr("Example:") + " ", DESC).append(Lang.parse("<gradient:#FFB347:#FF5E62>Golden Wave</gradient>")));
        player.sendMessage(text(" " + Lang.tr("Type {0} to leave without changes.", Lang.tr("cancel")), GREY));
        player.sendMessage(bar);
        chat.put(player.getUniqueId(), new Pending(text -> {
            accept.accept(text);
            back.run();
        }, back));
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onChat(io.papermc.paper.event.player.AsyncChatEvent event) {
        var player = event.getPlayer();
        var pending = chat.remove(player.getUniqueId());
        if (pending == null) return;
        event.setCancelled(true);
        var text = net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(event.originalMessage()).trim();
        boolean cancel = text.isEmpty() || text.equalsIgnoreCase("cancel") || text.equalsIgnoreCase(Lang.tr("cancel"));
        Sched.entity(player, () -> {
            if (!player.isOnline()) return;
            if (cancel) pending.back().run();
            else pending.accept().accept(text);
        });
    }

    // ───────────────────────────── events ─────────────────────────────

    @EventHandler(priority = EventPriority.LOWEST)
    public void onClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        var top = event.getView().getTopInventory();
        if (anvil.containsKey(player.getUniqueId()) && top.getType() == InventoryType.ANVIL) {
            event.setCancelled(true);
            if (event.getRawSlot() != 2) return;
            var text = SearchAnvil.text(event.getView());
            var pending = anvil.remove(player.getUniqueId());
            top.clear();
            Sched.entity(player, () -> {
                if (!player.isOnline()) return;
                if (text != null) pending.accept().accept(text);
                else pending.back().run();
            });
            return;
        }
        if (!(top.getHolder(false) instanceof Page page)) return;
        event.setCancelled(true);
        var type = event.getClick();
        if (type != ClickType.LEFT && type != ClickType.RIGHT) return;
        var click = new Click(player, type == ClickType.LEFT, event);
        if (event.getClickedInventory() != top) {
            if (page.bottom != null && event.getCurrentItem() != null && !event.getCurrentItem().getType().isAir()) page.bottom.accept(click);
            return;
        }
        var action = page.actions.get(event.getRawSlot());
        if (action != null) action.accept(click);
    }

    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        if (event.getPlayer() instanceof Player locked && event.getView().getTopInventory().getHolder(false) instanceof Page page && page.locked) {
            Sched.entityLater(locked, () -> {
                if (locked.isOnline() && page.locked) locked.openInventory(page.getInventory());
            }, 1L);
            return;
        }
        if (!(event.getPlayer() instanceof Player player) || event.getView().getTopInventory().getType() != InventoryType.ANVIL) return;
        var pending = anvil.remove(player.getUniqueId());
        if (pending == null) return;
        event.getView().getTopInventory().clear();
        Sched.entity(player, () -> {
            if (player.isOnline()) pending.back().run();
        });
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onDrag(InventoryDragEvent event) {
        if (event.getInventory().getHolder(false) instanceof Page) event.setCancelled(true);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        var uuid = event.getPlayer().getUniqueId();
        anvil.remove(uuid);
        chat.remove(uuid);
        confirming.remove(uuid);
        confirmAt.remove(uuid);
    }
}
