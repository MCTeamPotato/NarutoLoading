package me.kall.narutoloading.wall;

import it.unimi.dsi.fastutil.longs.LongList;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.UUID;

public final class Wall {
    public static final String CORNERS_KEY = "Corners";
    public static final String MEDIA_KEY = "Media";
    public static final String VOLUME_KEY = "Volume";
    public static final String LIGHT_KEY = "Light";
    public static final String OWNER_KEY = "Owner";
    public static final String CREATED_AT_KEY = "CreatedAt";
    public static final String VERSION_KEY = "Version";
    public static final String MEDIA_SHA256_KEY = "MediaSha256";
    public static final String MEDIA_SIZE_KEY = "MediaSize";

    private final WallIdentity identity;
    private final WallShape shape;
    private final WallIndex index;
    private final WallSettings settings;

    public Wall(@NotNull BlockPos bottomCorner1, @NotNull BlockPos bottomCorner2, @NotNull BlockPos topCorner1, @NotNull BlockPos topCorner2, @NotNull ResourceLocation dimension, @NotNull String media) {
        this(bottomCorner1, bottomCorner2, topCorner1, topCorner2, dimension, media, 1.0F, false);
    }

    public Wall(@NotNull BlockPos bottomCorner1, @NotNull BlockPos bottomCorner2, @NotNull BlockPos topCorner1, @NotNull BlockPos topCorner2, @NotNull ResourceLocation dimension, @NotNull String media, float volume) {
        this(bottomCorner1, bottomCorner2, topCorner1, topCorner2, dimension, media, volume, false);
    }

    public Wall(@NotNull BlockPos bottomCorner1, @NotNull BlockPos bottomCorner2, @NotNull BlockPos topCorner1, @NotNull BlockPos topCorner2, @NotNull ResourceLocation dimension, @NotNull String media, float volume, boolean light) {
        this(bottomCorner1, bottomCorner2, topCorner1, topCorner2, dimension, media, volume, light, null, 0L, 0);
    }

    public Wall(@NotNull BlockPos bottomCorner1, @NotNull BlockPos bottomCorner2, @NotNull BlockPos topCorner1, @NotNull BlockPos topCorner2, @NotNull ResourceLocation dimension, @NotNull String media, float volume, boolean light, @Nullable UUID owner, long createdAt, int version) {
        this(bottomCorner1, bottomCorner2, topCorner1, topCorner2, dimension, media, volume, light, owner, createdAt, version, "", 0L);
    }

    public Wall(@NotNull BlockPos bottomCorner1, @NotNull BlockPos bottomCorner2, @NotNull BlockPos topCorner1, @NotNull BlockPos topCorner2, @NotNull ResourceLocation dimension, @NotNull String media, float volume, boolean light, @Nullable UUID owner, long createdAt, int version, @Nullable String mediaSha256, long mediaSize) {
        this.identity = WallIdentity.of(bottomCorner1, bottomCorner2, topCorner1, topCorner2, dimension);
        this.shape = new WallShape(this.identity);
        this.index = new WallIndex(this.identity, this.shape);
        this.settings = new WallSettings(media, volume, light, owner, createdAt, version, mediaSha256, mediaSize);
    }

    public @NotNull WallIdentity identity() {
        return this.identity;
    }

    public @NotNull WallShape shape() {
        return this.shape;
    }

    public @NotNull WallIndex index() {
        return this.index;
    }

    public @NotNull WallSettings settings() {
        return this.settings;
    }

    @Contract(" -> new")
    public long @NotNull [] toLongArray() {
        return this.identity.toLongArray();
    }

    public @NotNull LongSet areaInvolved() {
        return this.index.areaInvolved();
    }

    public @NotNull LongSet borderInvolved() {
        return this.index.borderInvolved();
    }

    public int faceWidth() {
        return this.shape.faceWidth();
    }

    public int faceHeight() {
        return this.shape.faceHeight();
    }

    public static @NotNull LongList getLine(@NotNull BlockPos from, @NotNull BlockPos to) {
        return WallIndex.getLine(from, to);
    }

    @Contract("_, _, _, _ -> new")
    public double @NotNull [] sortedCorners(double camX, double camY, double camZ, @NotNull Vector3f upVec) {
        return this.shape.sortedCorners(camX, camY, camZ, upVec);
    }

    @Contract(" -> new")
    public @NotNull CompoundTag toTag() {
        return WallCodec.toTag(this);
    }

    public static @Nullable Wall fromTag(@NotNull CompoundTag tag, @NotNull ResourceLocation dimension) {
        return WallCodec.fromTag(tag, dimension);
    }

    public static @Nullable Wall fromCorners(long @NotNull [] corners, @NotNull ResourceLocation dimension) {
        return WallCodec.fromCorners(corners, dimension);
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) return true;
        if (!(obj instanceof Wall other)) return false;
        return this.identity.equals(other.identity);
    }

    @Override
    public int hashCode() {
        return this.identity.hashCode();
    }

    @Override
    public String toString() {
        WallIdentity identity = this.identity;
        WallShape shape = this.shape;
        WallSettings settings = this.settings;

        return "Wall{" +
                "corners=[" + identity.leftBottom().toShortString() + ", " + identity.rightBottom().toShortString() + ", " + identity.leftTop().toShortString() + ", " + identity.rightTop().toShortString() + "]" +
                ", dim=" + identity.dimension() +
                ", size=(" + shape.widthX() + "x" + shape.widthY() + "x" + shape.widthZ() + ")" +
                ", axis=" + shape.axisThickness() +
                ", center=[" + String.format("%.2f", shape.centerX()) + ", " + String.format("%.2f", shape.centerY()) + ", " + String.format("%.2f", shape.centerZ()) + "]" +
                ", media='" + settings.media() + '\'' +
                ", volume=" + settings.volume() +
                '}';
    }
}
