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
    private String mediaSha256;
    private long mediaSize;

    public WallSettings(@NotNull String media, float volume, boolean light, @Nullable UUID owner, long createdAt, int version) {
        this(media, volume, light, owner, createdAt, version, "", 0L);
    }

    public WallSettings(@NotNull String media, float volume, boolean light, @Nullable UUID owner, long createdAt, int version, @Nullable String mediaSha256, long mediaSize) {
        this.media = media;
        this.volume = volume;
        this.light = light;
        this.owner = owner;
        this.createdAt = createdAt;
        this.version = version;
        this.mediaSha256 = mediaSha256 == null ? "" : mediaSha256;
        this.mediaSize = Math.max(0L, mediaSize);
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

    public @NotNull String mediaSha256() {
        return this.mediaSha256;
    }

    public void mediaSha256(@Nullable String mediaSha256) {
        this.mediaSha256 = mediaSha256 == null ? "" : mediaSha256;
    }

    public long mediaSize() {
        return this.mediaSize;
    }

    public void mediaSize(long mediaSize) {
        this.mediaSize = Math.max(0L, mediaSize);
    }

    public void touch() {
        this.version++;
    }
}
