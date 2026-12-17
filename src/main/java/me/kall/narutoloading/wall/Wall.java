package me.kall.narutoloading.wall;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public final class Wall {
    private final WallIdentity identity;
    private final WallShape shape;
    private final WallSettings settings;

    public Wall(@NotNull BlockPos bottomCorner1, @NotNull BlockPos bottomCorner2, @NotNull BlockPos topCorner1, @NotNull BlockPos topCorner2, @NotNull ResourceLocation dimension, @NotNull String media) {
        this(bottomCorner1, bottomCorner2, topCorner1, topCorner2, dimension, media, 1.0F, false);
    }

    public Wall(@NotNull BlockPos bottomCorner1, @NotNull BlockPos bottomCorner2, @NotNull BlockPos topCorner1, @NotNull BlockPos topCorner2, @NotNull ResourceLocation dimension, @NotNull String media, float volume) {
        this(bottomCorner1, bottomCorner2, topCorner1, topCorner2, dimension, media, volume, false);
    }

    public Wall(@NotNull BlockPos bottomCorner1, @NotNull BlockPos bottomCorner2, @NotNull BlockPos topCorner1, @NotNull BlockPos topCorner2, @NotNull ResourceLocation dimension, @NotNull String media, float volume, boolean light) {
        this.identity = WallIdentity.of(bottomCorner1, bottomCorner2, topCorner1, topCorner2, dimension);
        this.shape = new WallShape(this.identity.leftBottom(), this.identity.leftTop(), this.identity.rightBottom(), this.identity.rightTop());
        this.settings = new WallSettings(media, volume, light);
    }

    public @NotNull WallIdentity identity() {
        return this.identity;
    }

    public @NotNull WallShape shape() {
        return this.shape;
    }

    public @NotNull WallSettings settings() {
        return this.settings;
    }

    public @NotNull String id() {
        return this.identity.id();
    }

    public @NotNull BlockPos leftBottom() {
        return this.identity.leftBottom();
    }

    public @NotNull BlockPos leftTop() {
        return this.identity.leftTop();
    }

    public @NotNull BlockPos rightBottom() {
        return this.identity.rightBottom();
    }

    public @NotNull BlockPos rightTop() {
        return this.identity.rightTop();
    }

    public @NotNull ResourceLocation dimension() {
        return this.identity.dimension();
    }

    public @NotNull String media() {
        return this.settings.media();
    }

    public float volume() {
        return this.settings.volume();
    }

    public boolean light() {
        return this.settings.light();
    }

    @Contract(" -> new")
    public long @NotNull [] toLongArray() {
        return this.identity.toLongArray();
    }

    @Contract(" -> new")
    public @NotNull CompoundTag toTag() {
        return WallCodec.write(this);
    }

    public static @Nullable Wall fromTag(@NotNull CompoundTag tag, @NotNull ResourceLocation dimension) {
        return WallCodec.read(tag, dimension);
    }

    public static @Nullable Wall fromCorners(long @NotNull [] corners, @NotNull ResourceLocation dimension) {
        return WallCodec.readCorners(corners, dimension);
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) return true;
        if (!(obj instanceof Wall other)) return false;

        return this.identity.equals(other.identity);
    }

    @Override
    public int hashCode() {
        return this.identity.hash();
    }

    @Override
    public String toString() {
        WallShape shape = this.shape;
        WallSettings settings = this.settings;

        return "Wall{" +
                "corners=[" + this.leftBottom().toShortString() + ", " + this.rightBottom().toShortString() + ", " + this.leftTop().toShortString() + ", " + this.rightTop().toShortString() + "]" +
                ", dim=" + this.dimension() +
                ", size=(" + shape.widthX() + "x" + shape.widthY() + "x" + shape.widthZ() + ")" +
                ", axis=" + shape.axisThickness() +
                ", center=[" + String.format("%.2f", shape.centerX()) + ", " + String.format("%.2f", shape.centerY()) + ", " + String.format("%.2f", shape.centerZ()) + "]" +
                ", media='" + settings.media() + '\'' +
                ", volume=" + settings.volume() +
                '}';
    }
}
