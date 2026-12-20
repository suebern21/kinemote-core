package com.suebern.kinemote.emote;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/** A group of emotes: either a functional category that lends its rules to its members, or a plain pack. */
public final class Category {
    private final String id;
    String name;
    String icon = "minecraft:chest";
    int order;
    String permission;
    String command;
    boolean showLocked;
    boolean visible = true;
    boolean rulesEnabled;
    boolean autoApply = true;
    final List<String> members = new ArrayList<>();
    RedeemLook redeem = RedeemLook.DEFAULT;
    RedeemLook mystery = RedeemLook.DEFAULT;

    Category(@NotNull String id, @NotNull String name) {
        this.id = id;
        this.name = name;
    }

    public @NotNull String id() {
        return id;
    }

    public @NotNull String name() {
        return name;
    }

    public @NotNull String icon() {
        return icon;
    }

    public int order() {
        return order;
    }

    public @Nullable String permission() {
        return permission;
    }

    public @NotNull String node() {
        return permission != null && !permission.isBlank() ? permission : "kinemote.category." + id;
    }

    public @Nullable String command() {
        return command;
    }

    public boolean showLocked() {
        return showLocked;
    }

    public boolean visible() {
        return visible;
    }

    public boolean rulesEnabled() {
        return rulesEnabled;
    }

    public boolean autoApply() {
        return autoApply;
    }

    public @NotNull List<String> members() {
        return List.copyOf(members);
    }

    public @NotNull RedeemLook redeem() {
        return redeem;
    }

    public @NotNull RedeemLook mystery() {
        return mystery;
    }
}
