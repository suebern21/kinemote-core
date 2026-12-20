package com.suebern.kinemote.emote.api;

import com.suebern.kinemote.emote.EmoteRules;
import com.suebern.kinemote.emote.EmoteSettings;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public record EmoteOptions(
    @Nullable Boolean cancelOnSneak,
    @Nullable Boolean cancelOnMove,
    @Nullable Boolean cancelOnDamage,
    @Nullable Integer maxSeconds,
    @Nullable ItemStack rightHand,
    @Nullable ItemStack leftHand,
    @Nullable Boolean drawHead,
    @Nullable Boolean drawArmor,
    @Nullable EmoteSettings.View view,
    @Nullable Boolean bends,
    @Nullable EmoteSettings.Loop loop,
    @Nullable Boolean privateView,
    @Nullable EmoteSettings.Camera camera,
    @Nullable EmoteSettings.Spot spot,
    @Nullable Boolean hideOwnHead,
    boolean standalone,
    @Nullable Boolean firstPerson,
    @Nullable EmoteRules.Control control
) {
    public static final EmoteOptions NONE = new EmoteOptions(null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, false, null, null);

    public static @NotNull Builder builder() {
        return new Builder();
    }

    public static final class Builder {
        private Boolean cancelOnSneak, cancelOnMove, cancelOnDamage, drawHead, drawArmor, bends;
        private Integer maxSeconds;
        private ItemStack rightHand, leftHand;
        private EmoteSettings.View view;
        private EmoteSettings.Loop loop;
        private Boolean privateView;
        private EmoteSettings.Camera camera;
        private EmoteSettings.Spot spot;
        private Boolean hideOwnHead;
        private boolean standalone;
        private Boolean firstPerson;
        private EmoteRules.Control control;

        private Builder() {
        }

        public @NotNull Builder cancelOnSneak(boolean value) { this.cancelOnSneak = value; return this; }
        public @NotNull Builder cancelOnMove(boolean value) { this.cancelOnMove = value; return this; }
        public @NotNull Builder cancelOnDamage(boolean value) { this.cancelOnDamage = value; return this; }
        public @NotNull Builder maxSeconds(int value) { this.maxSeconds = value; return this; }
        public @NotNull Builder rightHand(@NotNull ItemStack item) { this.rightHand = item.clone(); return this; }
        public @NotNull Builder leftHand(@NotNull ItemStack item) { this.leftHand = item.clone(); return this; }
        public @NotNull Builder drawHead(boolean value) { this.drawHead = value; return this; }
        public @NotNull Builder drawArmor(boolean value) { this.drawArmor = value; return this; }
        public @NotNull Builder view(@NotNull EmoteSettings.View value) { this.view = value; return this; }
        public @NotNull Builder bends(boolean value) { this.bends = value; return this; }

        public @NotNull Builder loop(@NotNull EmoteSettings.Loop value) { this.loop = value; return this; }

        public @NotNull Builder privateView(boolean value) { this.privateView = value; return this; }

        public @NotNull Builder camera(@NotNull EmoteSettings.Camera value) { this.camera = value; return this; }

        public @NotNull Builder spot(@NotNull EmoteSettings.Spot value) { this.spot = value; return this; }

        public @NotNull Builder hideOwnHead(boolean value) { this.hideOwnHead = value; return this; }

        public @NotNull Builder standalone() { this.standalone = true; return this; }

        /** Plays the emote seen from the model's own eyes (or, with false, never in first person), whatever the emote's settings say. */
        public @NotNull Builder firstPerson(boolean value) { this.firstPerson = value; return this; }

        /**
         * In first person, what the player keeps: look around and walk, only look, only walk, or nothing at all
         * ({@link EmoteRules.Control#LOCKED}: the player just lives the emote, e.g. when opening an anvil).
         */
        public @NotNull Builder control(@NotNull EmoteRules.Control value) { this.control = value; return this; }

        public @NotNull EmoteOptions build() {
            return new EmoteOptions(cancelOnSneak, cancelOnMove, cancelOnDamage, maxSeconds, rightHand, leftHand, drawHead, drawArmor, view, bends, loop, privateView, camera, spot, hideOwnHead, standalone, firstPerson, control);
        }
    }
}
