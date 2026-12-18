package me.kall.narutoloading.wall;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public final class WallSettings {
    private String media;
    private float volume;
    private @Nullable String owner;
    private long createdAt;
    private @Nullable String updatedBy;

    public WallSettings(@NotNull String media, float volume) {
        this(media, volume, null, 0L, null);
    }

    public WallSettings(@NotNull String media, float volume, @Nullable String owner, long createdAt, @Nullable String updatedBy) {
        this.media = media;
        this.volume = volume;
        this.owner = owner;
        this.createdAt = createdAt;
        this.updatedBy = updatedBy;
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

    /**
     * @return 建造者的 UUID 字符串；旧存档中的无主墙为 {@code null}
     */
    public @Nullable String owner() {
        return this.owner;
    }

    public void owner(@Nullable String owner) {
        this.owner = owner;
    }

    /**
     * @return 建造时间（毫秒时间戳）；旧存档为 {@code 0}
     */
    public long createdAt() {
        return this.createdAt;
    }

    public void createdAt(long createdAt) {
        this.createdAt = createdAt;
    }

    /**
     * @return 最后一次修改者的 UUID 字符串；从未修改过时为 {@code null}
     */
    public @Nullable String updatedBy() {
        return this.updatedBy;
    }

    public void updatedBy(@Nullable String updatedBy) {
        this.updatedBy = updatedBy;
    }

    public void applyFrom(@NotNull WallSettings other) {
        this.media = other.media;
        this.volume = other.volume;
        this.owner = other.owner;
        this.createdAt = other.createdAt;
        this.updatedBy = other.updatedBy;
    }
}
