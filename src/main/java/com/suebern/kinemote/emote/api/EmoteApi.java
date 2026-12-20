package com.suebern.kinemote.emote.api;

import com.suebern.kinemote.emote.EmoteRegistry;
import com.suebern.kinemote.sched.Sched;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

public final class EmoteApi {
    private EmoteApi() {
        throw new AssertionError();
    }

    public static @NotNull EmoteResult play(@NotNull Player player, @NotNull String emote, @NotNull String source) {
        return play(player, emote, EmoteOptions.NONE, source);
    }

    public static @NotNull EmoteResult play(@NotNull Player player, @NotNull String emote, @NotNull EmoteOptions options, @NotNull String source) {
        requireOwner(player);
        return EmoteResult.of(EmoteRegistry.get().play(player, emote, options, source));
    }

    public static @NotNull EmoteResult playCopy(@NotNull Player player, @NotNull Location location, @NotNull String emote) {
        return playCopy(player, location, emote, EmoteOptions.NONE, null);
    }

    public static @NotNull EmoteResult playCopy(@NotNull Player player, @NotNull Location location, @NotNull String emote,
                                                @NotNull EmoteOptions options, @Nullable Runnable onEnd) {
        requireOwner(player);
        return EmoteResult.of(EmoteRegistry.get().playCopy(player, location, emote, options, onEnd));
    }

    public static boolean stop(@NotNull Player player) {
        requireOwner(player);
        return EmoteRegistry.get().stop(player, EmoteEndReason.STOPPED);
    }

    public static boolean isPlaying(@NotNull Player player) {
        return EmoteRegistry.get().isPlaying(player);
    }

    public static @NotNull Optional<String> current(@NotNull Player player) {
        return EmoteRegistry.get().current(player);
    }

    public static boolean exists(@NotNull String emote) {
        return EmoteRegistry.get().emotes().containsKey(emote.toLowerCase(Locale.ROOT));
    }

    public static @NotNull Set<String> emotes() {
        return EmoteRegistry.get().emotes().keySet();
    }

    public static @Nullable String register(@NotNull String id, @NotNull String emotecraftJson) {
        return EmoteRegistry.get().register(id, emotecraftJson);
    }

    public static boolean canUse(@NotNull Player player, @NotNull String emote) {
        return EmoteRegistry.get().players().canUse(player, emote.toLowerCase(Locale.ROOT));
    }

    public static @NotNull CompletableFuture<Boolean> give(@NotNull UUID player, @NotNull String emote, @NotNull String origin) {
        return EmoteRegistry.get().players().store().grant(player, emote.toLowerCase(Locale.ROOT), origin);
    }

    public static @NotNull CompletableFuture<Boolean> take(@NotNull UUID player, @NotNull String emote) {
        return EmoteRegistry.get().players().store().revoke(player, emote.toLowerCase(Locale.ROOT));
    }

    public static @NotNull ItemStack redeemItem(@NotNull String emote, int amount) {
        return EmoteRegistry.get().players().redeemItem(emote.toLowerCase(Locale.ROOT), amount);
    }

    public static boolean hasAccess(@NotNull Player player, @NotNull String emote) {
        return EmoteRegistry.get().players().hasAccess(player, emote.toLowerCase(Locale.ROOT));
    }

    public static @NotNull CompletableFuture<Boolean> giveCategory(@NotNull UUID player, @NotNull String category, @NotNull String origin) {
        return EmoteRegistry.get().players().store().grantCategory(player, category.toLowerCase(Locale.ROOT), origin);
    }

    public static @NotNull CompletableFuture<Boolean> takeCategory(@NotNull UUID player, @NotNull String category) {
        return EmoteRegistry.get().players().store().revokeCategory(player, category.toLowerCase(Locale.ROOT));
    }

    public static @NotNull Set<String> categories() {
        var ids = new java.util.LinkedHashSet<String>();
        for (var category : EmoteRegistry.get().categories().all()) ids.add(category.id());
        return ids;
    }

    public static @NotNull java.util.List<String> categoriesOf(@NotNull String emote) {
        return EmoteRegistry.get().categories().of(emote.toLowerCase(Locale.ROOT)).stream().map(c -> c.id()).toList();
    }

    /** A sealed redeem item with the look configured for it; the target is an emote id or a category id. */
    public static @NotNull ItemStack createRedeemItem(@NotNull RedeemType type, @NotNull String target, int amount) {
        var mapped = switch (type) {
            case EMOTE -> com.suebern.kinemote.emote.RedeemItems.Type.EMOTE;
            case CATEGORY -> com.suebern.kinemote.emote.RedeemItems.Type.CATEGORY;
            case MYSTERY -> com.suebern.kinemote.emote.RedeemItems.Type.MYSTERY;
        };
        return EmoteRegistry.get().players().redeem().create(mapped, target.toLowerCase(Locale.ROOT), amount);
    }

    public static void run(@NotNull Player player, @NotNull Runnable task) {
        Sched.entity(player, task);
    }

    private static void requireOwner(@NotNull Player player) {
        if (!Sched.owns(player)) throw new IllegalStateException("The emote API must be called from the thread that owns the player; use EmoteApi.run");
    }
}
