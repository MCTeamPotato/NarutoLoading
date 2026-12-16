package me.kall.narutoloading.wall.client;

import org.jetbrains.annotations.NotNull;

import java.util.Locale;

public enum MediaStatus {
    OK,
    MISSING,
    MISMATCH,
    PROBING,
    UNPLAYABLE;

    public @NotNull String labelKey() {
        return "narutoloading.media.status." + this.name().toLowerCase(Locale.ROOT);
    }

    public @NotNull String descriptionKey() {
        return this.labelKey() + ".desc";
    }
}
