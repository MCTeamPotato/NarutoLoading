package me.kall.narutoloading.wall;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public final class WallCodec {
    public static final String CORNERS_KEY = "Corners";
    public static final String MEDIA_KEY = "Media";
    public static final String VOLUME_KEY = "Volume";

    private WallCodec() {}

    @Contract("_ -> new")
    public static @NotNull CompoundTag write(@NotNull Wall wall) {
        CompoundTag tag = new CompoundTag();
        tag.putLongArray(CORNERS_KEY, wall.toLongArray());
        tag.putString(MEDIA_KEY, wall.media());
        tag.putFloat(VOLUME_KEY, wall.volume());
        return tag;
    }

    public static @Nullable Wall read(@NotNull CompoundTag tag, @NotNull ResourceLocation dimension) {
        long[] corners = tag.getLongArray(CORNERS_KEY);
        if (corners.length != 4) return null;

        return of(corners, dimension, tag.getString(MEDIA_KEY), tag.contains(VOLUME_KEY) ? tag.getFloat(VOLUME_KEY) : 1.0F);
    }

    public static @Nullable Wall readCorners(long @NotNull [] corners, @NotNull ResourceLocation dimension) {
        return corners.length != 4 ? null : of(corners, dimension, "", 1.0F);
    }

    private static @Nullable Wall of(long @NotNull [] corners, @NotNull ResourceLocation dimension, @NotNull String media, float volume) {
        try {
            return new Wall(
                    BlockPos.of(corners[0]),
                    BlockPos.of(corners[1]),
                    BlockPos.of(corners[2]),
                    BlockPos.of(corners[3]),
                    dimension,
                    media,
                    Math.max(0.0F, Math.min(2.0F, volume))
            );
        } catch (RuntimeException exception) {
            System.err.println("[NarutoLoading] Skipping a wall with invalid corners: " + exception.getMessage());
            return null;
        }
    }
}
