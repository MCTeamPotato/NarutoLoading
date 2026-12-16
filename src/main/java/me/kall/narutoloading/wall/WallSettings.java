package me.kall.narutoloading.wall;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

public final class WallSettings {
    private String media;
    private float volume;
    private boolean light;
    private @Nullable UUID owner;
    private long createdAt;
    private int version;

    public WallSettings(@NotNull String media, float volume, boolean light, @Nullable UUID owner, long createdAt, int version) {
        this.media = media;
        this.volume = volume;
        this.light = light;
        this.owner = owner;
        this.createdAt = createdAt;
        this.version = version;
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

    public boolean light() {
        return this.light;
    }

    public void light(boolean light) {
        this.light = light;
    }

    public @Nullable UUID owner() {
        return this.owner;
    }

    public void owner(@Nullable UUID owner) {
        this.owner = owner;
    }

    public long createdAt() {
        return this.createdAt;
    }

    public void createdAt(long createdAt) {
        this.createdAt = createdAt;
    }

    public int version() {
        return this.version;
    }

    public void version(int version) {
        this.version = version;
    }

    public void touch() {
        this.version++;
    }
}
