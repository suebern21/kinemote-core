package com.suebern.kinemote.emote.api;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public record EmoteResult(boolean started, @Nullable String error) {
    private static final EmoteResult STARTED = new EmoteResult(true, null);

    public static @NotNull EmoteResult of(@Nullable String error) {
        return error == null ? STARTED : new EmoteResult(false, error);
    }
}
