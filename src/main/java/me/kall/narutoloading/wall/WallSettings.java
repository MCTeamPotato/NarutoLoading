package me.kall.narutoloading.wall;

import org.jetbrains.annotations.NotNull;

public final class WallSettings {
    private String media;
    private float volume;

    public WallSettings(@NotNull String media, float volume) {
        this.media = media;
        this.volume = volume;
    }

    public @NotNull String media() {
        return this.media;
    }

    public void media(@NotNull String media) {
        this.media = media;
    }

    public float volume() {
        return this.volume;
    }

    public void volume(float volume) {
        this.volume = volume;
    }
}
